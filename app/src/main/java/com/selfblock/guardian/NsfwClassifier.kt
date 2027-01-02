package com.selfblock.guardian

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * GantMan/nsfw_model MobileNetV2 224x224 TFLite model (release
 * 1.2.0, MIT — see MODEL_NOTICE.md), the model behind nsfwjs.
 * Input [1,224,224,3] float32 RGB scaled 0..1 (predict.py:
 * img_to_array / 255); output [1,5] =
 * [drawings, hentai, neutral, porn, sexy] (class_labels.txt).
 * Runs fully on-device.
 *
 * 7.0: this model is only the SCREENER. It confuses close-up
 * faces and skin with porn (0.99 seen on normal reels), so
 * NudityVerifier now makes the final decision.
 *
 * 4.8: replaced Yahoo open_nsfw binary SFW/NSFW. That model had
 * no "sexy but clothed" class, so a normal close-up face photo
 * scored 0.84 NSFW and blocked Facebook. This model separates
 * neutral / sexy from porn / hentai: the same screenshot scores
 * neutral 0.998, porn+hentai 0.0005. Score is porn + hentai +
 * half of sexy; sexy alone never blocks.
 */
class NsfwClassifier(context: Context) {

    companion object {
        private const val TAG = "NsfwClassifier"
        private const val MODEL_FILE = "nsfw5_model.tflite"
        private const val INPUT_SIZE = 224
        private const val MAX_FRAME_AXIS = 720
        // Kept at 4 (not the 2 in the supplied revision): the
        // user had just reported detection feeling late, and
        // v5.0's 4-thread XNNPACK inference was part of the fix.
        private const val NUM_THREADS = 4
        const val BLOCK_THRESHOLD = 0.55f
        // Screener score that sends a tile to the verifier.
        private const val SCREEN_THRESHOLD = 0.35f
        // Drawn content the body-part detector may miss.
        private const val HENTAI_ONLY_THRESHOLD = 0.90f
        // At/above this, one scan blocks immediately.
        const val HIGH_THRESHOLD = 0.80f
    }

    private var interpreter: Interpreter? = null
    private var verifier: NudityVerifier? = null
    // 7.5: one verifier runtime error must not switch scanning
    // to screener-only -- that is how normal reels blocked at
    // 0.99/1.00 (a transient failure, or the removed 7.3
    // override, let the screener decide alone). The verifier is
    // retried on later scans; only 3 consecutive failures (at
    // most one counted per scan) engage the screener fallback,
    // and any success resets the counter and clears the fallback.
    @Volatile var verifierBroken: Boolean = false
        private set
    private var verifierFailures = 0
    private var failureCountedThisScan = false
    // 7.9: a scan where verify() threw must not cache its
    // frame result; the same frame is retried next scan.
    private var verifyFailedThisScan = false

    /** 7.5 diagnostic: which rule produced a blocking score on
     *  the last scan -- "NUDENET(class, score)", "HENTAI" or
     *  "FALLBACK" -- or null when the last scan did not block.
     *  Shown in the block notification on debug builds. */
    @Volatile var lastBlockRule: String? = null
        private set

    /** Best screener tile score on the last scan (diagnostic). */
    @Volatile var lastScreenerScore: Float = 0f
        private set

    /** 7.9 scan-log diagnostic: the tile that actually
     *  triggered the last blocking decision, with THAT tile's
     *  own GantMan scores ([drawings, hentai, neutral, porn,
     *  sexy]) and its NudeNet result (null score = verifier did
     *  not run or failed on that tile). Null when the last scan
     *  did not block. A cached-frame return keeps the original
     *  decision, so a persistence-confirmed block logs the tile
     *  and scores that first fired. */
    class BlockDecisionInfo(
        val tile: String,
        val scores: FloatArray,
        val screenScore: Float,
        val nudeClass: Int,
        val nudeScore: Float?,
        // 9.5: top score of every NudeNet class on this tile
        // (empty when the verifier did not run on it).
        val nudeTopScores: FloatArray = FloatArray(0)
    )

    @Volatile var lastBlockDecision: BlockDecisionInfo? = null
        private set

    /** 9.5 scan-log diagnostic: best near miss on the last
     *  scan -- a tile the screener nominated (>= 0.35) that
     *  did NOT block -- so thresholds can be tuned from data.
     *  The tile with the highest explicit-class top score is
     *  kept, with that tile's own scores. Null when the scan
     *  blocked or no tile reached the screener gate. */
    @Volatile var lastNearMiss: BlockDecisionInfo? = null
        private set

    /** Why the verifier failed to load, for a user-visible toast. */
    var verifierError: String? = null
        private set

    /** Why the model failed to load, for a user-visible toast. */
    var loadError: String? = null
        private set

    // Reused across tiles/scans. All access goes through the
    // @Synchronized public functions.
    private val inputBuffer: ByteBuffer =
        ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3)
            .order(ByteOrder.nativeOrder())
    private val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
    private val output = Array(1) { FloatArray(5) }
    private val inputFloats = FloatArray(INPUT_SIZE * INPUT_SIZE * 3)
    // Last scanned frame and its score, to skip unchanged screens.
    private var lastPixels = IntArray(0)
    private var currentPixels = IntArray(0)
    private var lastWidth = 0
    private var lastHeight = 0
    private var lastScore: Float? = null
    private var lastTileHentai = 0f
    // All five GantMan scores of the tile runModel last scored.
    private val lastTileScores = FloatArray(5)
    /** 5.9: false when classifyScreen returned the cached score
     *  for an unchanged frame. The service must not count the
     *  same frame twice toward the 2-consecutive rule. */
    @Volatile var lastScanWasNewFrame: Boolean = false
        private set

    /** True when this one scan is decisive enough to block at once. */
    @Volatile var lastScanInstantConfirmed: Boolean = false
        private set

    init {
        try {
            // Read through a plain stream into a direct buffer.
            // assets.openFd() throws when the asset is stored
            // compressed in the APK.
            val bytes = context.assets.open(MODEL_FILE).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size)
            buffer.order(ByteOrder.nativeOrder())
            buffer.put(bytes)
            buffer.rewind()
            interpreter = Interpreter(buffer, Interpreter.Options()
                .setNumThreads(NUM_THREADS).setUseXNNPACK(true))
            Log.i(TAG, "NSFW model loaded (${bytes.size} bytes).")
        } catch (e: Throwable) {
            loadError = "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, "Model load failed: $loadError")
            interpreter = null
        }
        try {
            val v = NudityVerifier(context)
            // One dry run, so a wrong model file fails here and
            // not silently on every scan.
            val blank = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
            try { v.explicitScore(blank) } finally { blank.recycle() }
            verifier = v
        } catch (e: Throwable) {
            verifierError = "${e.javaClass.simpleName}: ${e.message}"
            Log.w(TAG, "Verifier load failed: $verifierError")
        }
    }

    fun isReady(): Boolean = interpreter != null

    /**
     * Scores overlapping square tiles (center, start, end) along
     * the long axis and returns the highest score, or null if
     * unavailable. An identical screen returns the previous score
     * without running the model.
     */
    @Synchronized
    fun classifyScreen(bitmap: Bitmap): Float? {
        if (interpreter == null) return null
        var software: Bitmap? = null
        var frame: Bitmap? = null
        try {
            // 6.7 speed: downscale FIRST, copy second. The old
            // order copied the full-resolution hardware frame
            // (1080x2400) to software and only then shrank it;
            // scaling the hardware bitmap directly and copying
            // the small result is several times cheaper.
            val longAxis0 = maxOf(bitmap.width, bitmap.height)
            val preScaled = if (longAxis0 > MAX_FRAME_AXIS) {
                val sc = MAX_FRAME_AXIS.toFloat() / longAxis0
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * sc).toInt().coerceAtLeast(1),
                    (bitmap.height * sc).toInt().coerceAtLeast(1), true)
            } else bitmap
            val source = toSoftware(preScaled) ?: return null
            software = source
            if (preScaled !== bitmap && preScaled !== source) preScaled.recycle()
            val scaledFrame = source
            frame = scaledFrame
            if (isMostlyBlack(scaledFrame)) {
                lastScanWasNewFrame = true
                lastScanInstantConfirmed = false
                lastBlockRule = null
                lastBlockDecision = null
                lastNearMiss = null
                lastScreenerScore = 0f
                return 0f
            }

            val w = scaledFrame.width
            val h = scaledFrame.height

            // Exact pixel comparison: any visible change in the
            // downscaled frame triggers a new scan.
            if (currentPixels.size != w * h) currentPixels = IntArray(w * h)
            scaledFrame.getPixels(currentPixels, 0, w, 0, 0, w, h)
            val cached = lastScore
            if (cached != null && w == lastWidth && h == lastHeight &&
                currentPixels.contentEquals(lastPixels)) {
                lastScanWasNewFrame = false
                lastScanInstantConfirmed = false
                return cached
            }
            lastScanWasNewFrame = true
            lastScanInstantConfirmed = false
            failureCountedThisScan = false
            verifyFailedThisScan = false

            var best: Float? = null
            var failed = false
            var maxHentai = 0f
            var explicit = 0f
            var explicitClass = -1
            // 7.9 scan log: remember which tile produced each
            // candidate value, with that tile's own scores, so a
            // block logs the triggering tile -- never another
            // tile's numbers.
            var bestTile: BlockDecisionInfo? = null
            var hentaiTile: BlockDecisionInfo? = null
            var explicitTile: BlockDecisionInfo? = null
            var nearTile: BlockDecisionInfo? = null
            var nearTop = -1f
            val side = minOf(w, h)
            if (side < 64) {
                best = classify(scaledFrame)
                if (best != null) {
                    maxHentai = lastTileHentai
                    var nudeScore: Float? = null
                    var nudeClass = -1
                    var nudeTops = FloatArray(0)
                    if (best >= SCREEN_THRESHOLD) {
                        nudeScore = verify(scaledFrame, "full")
                        if (nudeScore != null) {
                            explicit = nudeScore
                            nudeClass = verifier?.lastExplicitClass ?: -1
                            explicitClass = nudeClass
                            nudeTops = verifier?.lastTopScores?.copyOf()
                                ?: FloatArray(0)
                        }
                    }
                    val record = BlockDecisionInfo(
                        "full", lastTileScores.copyOf(), best,
                        nudeClass, nudeScore, nudeTops)
                    if (nudeScore != null) nearTile = record
                    bestTile = record
                    hentaiTile = record
                    if (explicit > 0f) explicitTile = record
                }
            } else {
                val long = maxOf(w, h)
                val starts = listOf((long - side) / 2, 0, long - side).distinct()
                for (start in starts) {
                    val x = if (w >= h) start else 0
                    val y = if (w >= h) 0 else start
                    // Position by offset, not by which start value
                    // matched first: a square frame's only tile is
                    // the full frame, and the center tile stays
                    // center even when its offset is 0. The
                    // scan log relies on this naming.
                    val tileName = when {
                        long == side -> "full"
                        start == (long - side) / 2 ->
                            if (w >= h) "center(x=$start)"
                            else "center(y=$start)"
                        w >= h && start == 0 -> "left(x=0)"
                        w >= h -> "right(x=$start)"
                        start == 0 -> "top(y=0)"
                        else -> "bottom(y=$start)"
                    }
                    var tile: Bitmap? = null
                    try {
                        val t = Bitmap.createBitmap(scaledFrame, x, y, side, side)
                        tile = t
                        val t0 = System.nanoTime()
                        val score = classify(t)
                        if (score == null) {
                            failed = true
                        } else {
                            val tileScores = lastTileScores.copyOf()
                            var nudeScore: Float? = null
                            var nudeClass = -1
                            var nudeTops = FloatArray(0)
                            if (score >= SCREEN_THRESHOLD) {
                                nudeScore = verify(t, tileName)
                                if (nudeScore != null) {
                                    nudeClass =
                                        verifier?.lastExplicitClass ?: -1
                                    nudeTops = verifier?.lastTopScores
                                        ?.copyOf() ?: FloatArray(0)
                                }
                                if (BuildConfig.DEBUG) Log.d(TAG, "tile $tileName screen=$score nude=$nudeScore ms=${(System.nanoTime()-t0)/1000000}")
                            }
                            val record = BlockDecisionInfo(
                                tileName, tileScores, score,
                                nudeClass, nudeScore, nudeTops)
                            if (nudeScore != null) {
                                // Near-miss candidate: highest
                                // explicit-class top on any tile.
                                var top = 0f
                                for (c in intArrayOf(2, 3, 4, 6, 14))
                                    if (c < nudeTops.size &&
                                        nudeTops[c] > top) top = nudeTops[c]
                                if (top > nearTop) {
                                    nearTop = top
                                    nearTile = record
                                }
                            }
                            if (best == null || score > best) {
                                best = score
                                bestTile = record
                            }
                            if (lastTileHentai > maxHentai) {
                                maxHentai = lastTileHentai
                                hentaiTile = record
                            }
                            if (nudeScore != null && nudeScore > explicit) {
                                explicit = nudeScore
                                explicitClass = nudeClass
                                explicitTile = record
                            }
                        }
                    } catch (e: Throwable) {
                        Log.w(TAG, "tile failed: ${e.message}")
                        failed = true
                    } finally {
                        if (tile !== scaledFrame) tile?.recycle()
                    }
                    // Confirmed: the other tiles cannot change it.
                    if (explicit >= NudityVerifier.MIN_CONFIDENCE) break
                }
            }

            // 7.0 decision, tightened in 7.5: the verifier decides.
            // The screener alone blocks ONLY strongly drawn
            // content (hentai rule) or when the verifier is
            // unavailable (never loaded, or 3 consecutive runtime
            // failures). The 7.3 two-hot-tile screener override
            // is removed: it blocked normal Instagram reels at
            // 0.99/1.00 with no exposed part found.
            var effective = best
            lastScreenerScore = best ?: 0f
            lastBlockRule = null
            lastBlockDecision = null
            lastNearMiss = null
            if (effective != null) {
                if (verifier == null || verifierBroken) {
                    lastScanInstantConfirmed = effective >= HIGH_THRESHOLD
                    if (effective >= BLOCK_THRESHOLD) {
                        lastBlockRule = "FALLBACK"
                        lastBlockDecision = bestTile
                    }
                } else if (explicit >= NudityVerifier.MIN_CONFIDENCE) {
                    effective = maxOf(explicit, BLOCK_THRESHOLD)
                    lastScanInstantConfirmed = explicit >= 0.60f
                    lastBlockRule = "NUDENET($explicitClass, " +
                        String.format("%.2f", explicit) + ")"
                    lastBlockDecision = explicitTile
                } else if (maxHentai >= HENTAI_ONLY_THRESHOLD) {
                    effective = maxOf(maxHentai, BLOCK_THRESHOLD)
                    lastBlockRule = "HENTAI"
                    lastBlockDecision = hentaiTile
                } else {
                    effective = minOf(effective, BLOCK_THRESHOLD - 0.01f)
                    // Screener nominated a tile but nothing
                    // blocked: keep it as a near miss for the
                    // debug scan log (threshold tuning data).
                    lastNearMiss = nearTile
                }
            }

            // Cache only complete results, or decisive ones.
            // 7.9: never cache a frame whose verify() threw --
            // not even a decisive one. The unchanged frame must
            // be scanned again so the verifier is retried,
            // instead of one transient failure silently becoming
            // a cached pass (or a cached screener-only block).
            val result = effective
            if (result != null && !verifyFailedThisScan &&
                (!failed || result >= HIGH_THRESHOLD)) {
                val swap = lastPixels
                lastPixels = currentPixels
                currentPixels = swap
                lastWidth = w
                lastHeight = h
                lastScore = result
            } else {
                lastScore = null
            }
            return result
        } catch (e: Throwable) {
            Log.w(TAG, "classifyScreen failed: ${e.message}")
            return null
        } finally {
            if (frame !== software) frame?.recycle()
            if (software !== bitmap) software?.recycle()
        }
    }

    /** Returns weighted explicit probability 0..1, or null if unavailable. */
    @Synchronized
    fun classify(bitmap: Bitmap): Float? {
        if (interpreter == null) return null
        var software: Bitmap? = null
        var scaled: Bitmap? = null
        var cropped: Bitmap? = null
        try {
            val source = toSoftware(bitmap) ?: return null
            software = source

            val input = if (source.width == source.height) {
                // Already model-sized: run it directly instead of
                // paying for a same-size scaled copy.
                val s = if (source.width == INPUT_SIZE) source else
                    Bitmap.createScaledBitmap(source, INPUT_SIZE, INPUT_SIZE, true)
                scaled = s
                s
            } else {
                // Keep the aspect ratio: shortest side to 256, then
                // center-crop 224x224.
                val scale = 256f / minOf(source.width, source.height).coerceAtLeast(1)
                val s = Bitmap.createScaledBitmap(
                    source,
                    (source.width * scale).toInt().coerceAtLeast(INPUT_SIZE),
                    (source.height * scale).toInt().coerceAtLeast(INPUT_SIZE), true)
                scaled = s
                val c = Bitmap.createBitmap(
                    s,
                    (s.width - INPUT_SIZE) / 2,
                    (s.height - INPUT_SIZE) / 2,
                    INPUT_SIZE, INPUT_SIZE)
                cropped = c
                c
            }
            return runModel(input)
        } catch (e: Throwable) {
            Log.w(TAG, "classify failed: ${e.message}")
            return null
        } finally {
            if (cropped !== scaled) cropped?.recycle()
            if (scaled !== software) scaled?.recycle()
            if (software !== bitmap) software?.recycle()
        }
    }


    /**
     * Verifier score for a square image; null when the verifier
     * is unavailable or its run failed (7.9: callers and the
     * scan log must tell "ran, found nothing" (0) apart from
     * "did not run"). 7.5: a failure is retried on later scans
     * and only 3 consecutive failures (one counted per scan)
     * mark the verifier broken and engage the screener
     * fallback. Any success resets the counter and clears the
     * fallback.
     */
    private fun verify(square: Bitmap, tilePosition: String): Float? = try {
        val v = verifier?.explicitScore(square, tilePosition)
        if (v != null) {
            verifierFailures = 0
            verifierBroken = false
        }
        v
    } catch (e: Throwable) {
        Log.w(TAG, "verify failed: ${e.message}")
        verifyFailedThisScan = true
        verifierError = "run: ${e.javaClass.simpleName}: ${e.message}"
        if (!failureCountedThisScan) {
            failureCountedThisScan = true
            verifierFailures++
            if (verifierFailures >= 3) verifierBroken = true
        }
        null
    }

    private fun isMostlyBlack(bitmap: Bitmap): Boolean {
        var sum = 0L; var count = 0
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (bitmap.height / 16).coerceAtLeast(1)
        var y = stepY / 2
        while (y < bitmap.height) {
            var x = stepX / 2
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                sum += ((px shr 16) and 0xFF) + ((px shr 8) and 0xFF) +
                    (px and 0xFF)
                count++
                x += stepX
            }
            y += stepY
        }
        return count == 0 || sum / count < 6
    }

    /** Hardware bitmaps cannot be read with getPixels, so copy them. */
    private fun toSoftware(bitmap: Bitmap): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else bitmap

    /** [bitmap] must already be INPUT_SIZE x INPUT_SIZE. */
    private fun runModel(bitmap: Bitmap): Float? {
        val model = interpreter ?: return null
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        var i = 0
        for (pixel in pixels) {
            inputFloats[i++] = ((pixel shr 16) and 0xFF) / 255f
            inputFloats[i++] = ((pixel shr 8) and 0xFF) / 255f
            inputFloats[i++] = (pixel and 0xFF) / 255f
        }
        inputBuffer.rewind()
        inputBuffer.asFloatBuffer().put(inputFloats)
        inputBuffer.rewind()
        model.run(inputBuffer, output)
        // [drawings, hentai, neutral, porn, sexy]; drawings ignored.
        output[0].copyInto(lastTileScores)
        lastTileHentai = output[0][1]
        return (output[0][1] + output[0][3] + 0.25f * output[0][4])
            .coerceIn(0f, 1f)
    }
}
