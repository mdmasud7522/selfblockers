package com.selfblock.guardian

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * GantMan/nsfw_model MobileNetV2 224x224 TFLite model (release
 * 1.2.0, MIT — see MODEL_NOTICE.md), the model behind nsfwjs.
 * Input [1,224,224,3] float32 RGB scaled 0..1 (predict.py:
 * img_to_array / 255); output [1,5] =
 * [drawings, hentai, neutral, porn, sexy] (class_labels.txt).
 * Runs fully on-device.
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
        // 5.6 false positives proven on the user's video with
        // this exact model: a beanie man's neck/face tile scored
        // porn 0.69 and a sleeping woman's face close-up porn
        // 0.77 + hentai 0.23 (score 0.999) -- the porn class
        // itself fires on close-up skin, sexy weight was not the
        // cause. score = porn + hentai + 0.25 * sexy, and a
        // block now needs tile agreement (see classifyScreen)
        // plus a close-up face guard. Sexy alone cannot block.
        const val BLOCK_THRESHOLD = 0.55f
        // At/above this, one scan blocks immediately.
        const val HIGH_THRESHOLD = 0.80f
    }

    private var interpreter: Interpreter? = null
    private var faceInterpreter: Interpreter? = null
    private var faceLoadTried = false
    private val appContext = context.applicationContext

    // 6.2: Marqo second opinion, run only on block candidates.
    private val marqo = MarqoClassifier(context)

    /** Marqo load/run error, if any; scanning falls back to
     *  GantMan alone and the service toasts this once. */
    val marqoError: String? get() = marqo.loadError

    /** 6.3: preload Marqo in the background when scanning starts. */
    private val marqoPreloadStarted = AtomicBoolean(false)
    fun preloadMarqoAsync() {
        if (!marqoPreloadStarted.compareAndSet(false, true)) return
        Thread({ marqo.preload() }, "marqo-preload").start()
    }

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

    // Last scanned frame and its score, to skip unchanged screens.
    private var lastPixels = IntArray(0)
    private var currentPixels = IntArray(0)
    private var lastWidth = 0
    private var lastHeight = 0
    private var lastScore: Float? = null
    private var lastTileHentai = 0f

    /** 5.9: false when classifyScreen returned the cached score
     *  for an unchanged frame. The service must not count the
     *  same frame twice toward the 2-consecutive rule. */
    @Volatile var lastScanWasNewFrame: Boolean = false
        private set

    /** 5.9: true when tile score AND whole-frame score agree at
     *  block level in this one scan, so it may block instantly.
     *  A high tile score alone now waits for a second, distinct
     *  frame (close-up skin tiles score 0.69-0.77 on normal
     *  faces). */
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
            val source = toSoftware(bitmap) ?: return null
            software = source

            val longAxis = maxOf(source.width, source.height)
            val scaledFrame = if (longAxis > MAX_FRAME_AXIS) {
                val s = MAX_FRAME_AXIS.toFloat() / longAxis
                Bitmap.createScaledBitmap(
                    source,
                    (source.width * s).toInt().coerceAtLeast(1),
                    (source.height * s).toInt().coerceAtLeast(1), true)
            } else source
            frame = scaledFrame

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

            var best: Float? = null
            var failed = false
            val tileScores = mutableListOf<Float>()
            var maxHentai = 0f
            val side = minOf(w, h)
            if (side < 64) {
                best = classify(scaledFrame)
                if (best != null) tileScores.add(best)
            } else {
                val long = maxOf(w, h)
                val starts = listOf((long - side) / 2, 0, long - side).distinct()
                for (start in starts) {
                    val x = if (w >= h) start else 0
                    val y = if (w >= h) 0 else start
                    var tile: Bitmap? = null
                    val score = try {
                        val t = Bitmap.createBitmap(scaledFrame, x, y, side, side)
                        tile = t
                        classify(t)
                    } catch (e: Throwable) {
                        Log.w(TAG, "tile failed: ${e.message}")
                        null
                    } finally {
                        if (tile !== scaledFrame) tile?.recycle()
                    }
                    if (score == null) {
                        failed = true
                        continue
                    }
                    if (best == null || score > best) best = score
                    tileScores.add(score)
                    if (lastTileHentai > maxHentai) maxHentai = lastTileHentai
                    // 5.6: no early exit at HIGH -- agreement
                    // between tiles is part of the decision, so
                    // all tiles are always scored (still 3 tiles).
                }
            }

            // Agreement rule (5.6, fixed 6.2): one hot tile is
            // not enough (beanie frame: top tile 0.71, center
            // 0.33, bottom 0.02 -- passes). A real explicit image
            // filling much of the screen lights up the overlapping
            // tiles and the whole frame together. Then the
            // close-up face guard: a large detected face
            // (sleeping-face frame scored 0.999 in every tile)
            // caps the score below BLOCK, unless hentai dominates
            // (drawn explicit content has no real face to
            // protect). Finally the Marqo ensemble veto (6.2).
            var effective = best
            if (effective != null && effective >= BLOCK_THRESHOLD) {
                // 5.9 whole-frame context vote: classify the full
                // frame squashed to 224x224. A tile cropped from a
                // normal screen (beanie man's face/neck tile 0.43-
                // 0.71) sits in a frame the model calls strongly
                // neutral (full 0.14 on the user's video); a real
                // explicit image filling the screen scores high
                // whole-frame too. Validated on the user's 75
                // video frames: 0 block candidates.
                val fullScore = classifySquashed(scaledFrame) ?: 0f
                // 6.2 agreement fix: the old rule "one tile >=0.85
                // with center >=0.40" let the center tile agree
                // with ITSELF when it was the hot one (AI-couple
                // reel: center porn 0.889, full 0.30-0.43 on the
                // other frames, all blocked). Now agreement needs
                // 2 DISTINCT hot tiles, or tile + whole frame both
                // at block level. Full-frame veto raised 0.20 ->
                // 0.35: a hot tile inside a frame the model calls
                // mostly neutral is a crop artifact, not a block.
                val hot = tileScores.count { it >= BLOCK_THRESHOLD }
                val agreed = hot >= 2 ||
                    (effective >= BLOCK_THRESHOLD &&
                        fullScore >= BLOCK_THRESHOLD)
                if (!agreed) {
                    effective = BLOCK_THRESHOLD - 0.01f
                } else if (fullScore < 0.35f) {
                    effective = BLOCK_THRESHOLD - 0.01f
                } else if (maxHentai < 0.6f * effective &&
                    hasCloseUpFace(scaledFrame)) {
                    effective = BLOCK_THRESHOLD - 0.01f
                } else if (!marqoAgrees(scaledFrame)) {
                    // 6.2 Marqo ensemble veto: GantMan alone fires
                    // on AI-art skin / close-up faces (18/24 frames
                    // hot on the user's AI-couple reel); Marqo
                    // scored 0/48 of those frames >= 0.8. Both hot
                    // blocks, Marqo cool vetoes.
                    effective = BLOCK_THRESHOLD - 0.01f
                } else {
                    // Instant block only when tile and whole frame
                    // agree; otherwise the service waits for a
                    // second distinct frame.
                    lastScanInstantConfirmed =
                        effective >= HIGH_THRESHOLD &&
                        fullScore >= BLOCK_THRESHOLD
                }
            }

            // Cache only complete results, or decisive ones.
            val result = effective
            if (result != null && (!failed || result >= HIGH_THRESHOLD)) {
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
     * 6.2: Marqo second opinion on a GantMan block candidate.
     * True when Marqo also scores NSFW >= 0.8, or when Marqo is
     * unavailable (load/run failure falls back to GantMan alone;
     * scanning must never silently stop). False vetoes the block.
     */
    private fun marqoAgrees(frame: Bitmap): Boolean {
        val score = marqo.classify(frame) ?: return true
        Log.i(TAG, "Marqo second opinion: $score")
        return score >= MarqoClassifier.AGREE_THRESHOLD
    }

    /** Whole frame squashed to model size, for the context vote. */
    private fun classifySquashed(frame: Bitmap): Float? {
        var scaled: Bitmap? = null
        return try {
            val s = Bitmap.createScaledBitmap(frame, INPUT_SIZE, INPUT_SIZE, true)
            scaled = s
            runModel(s)
        } catch (e: Throwable) {
            Log.w(TAG, "full-frame classify failed: ${e.message}")
            null
        } finally {
            if (scaled !== frame) scaled?.recycle()
        }
    }

    /**
     * True when a large face dominates a tile (BlazeFace box at
     * least 40% of the tile width, confidence >= 0.5 (5.9:
     * widened from 55%/0.6, every anchor checked, not only the
     * best one -- a turned or smaller face escaped before)). Only run
     * on block candidates, so normal scans pay nothing. Proven
     * on the user's video frames with this exact model: the
     * sleeping-face frame gives p=0.79, box 77% of tile; every
     * other frame box <=35% or p<0.6. MediaPipe BlazeFace
     * short-range (Apache-2.0, see MODEL_NOTICE.md), 230 KB,
     * runs on the same TFLite runtime.
     */
    private fun hasCloseUpFace(frame: Bitmap): Boolean {
        return try {
            if (!faceLoadTried) {
                faceLoadTried = true
                val bytes = appContext.assets.open("blazeface.tflite")
                    .use { it.readBytes() }
                val buffer = ByteBuffer.allocateDirect(bytes.size)
                buffer.order(ByteOrder.nativeOrder())
                buffer.put(bytes); buffer.rewind()
                faceInterpreter = Interpreter(buffer,
                    Interpreter.Options().setNumThreads(2))
            }
            val model = faceInterpreter ?: return false
            val side = minOf(frame.width, frame.height)
            if (side < 64) return false
            val long = maxOf(frame.width, frame.height)
            val starts = listOf((long - side) / 2, 0, long - side).distinct()
            val input = ByteBuffer.allocateDirect(4 * 128 * 128 * 3)
                .order(ByteOrder.nativeOrder())
            val px = IntArray(128 * 128)
            for (start in starts) {
                val x = if (frame.width >= frame.height) start else 0
                val y = if (frame.width >= frame.height) 0 else start
                var tile: Bitmap? = null
                var small: Bitmap? = null
                try {
                    val t = Bitmap.createBitmap(frame, x, y, side, side)
                    tile = t
                    val sm = Bitmap.createScaledBitmap(t, 128, 128, true)
                    small = sm
                    sm.getPixels(px, 0, 128, 0, 0, 128, 128)
                    input.rewind()
                    for (pixel in px) {
                        input.putFloat(((pixel shr 16) and 0xFF) / 127.5f - 1f)
                        input.putFloat(((pixel shr 8) and 0xFF) / 127.5f - 1f)
                        input.putFloat((pixel and 0xFF) / 127.5f - 1f)
                    }
                    input.rewind()
                    val regressors = Array(1) { Array(896) { FloatArray(16) } }
                    val classificators = Array(1) { Array(896) { FloatArray(1) } }
                    val outputs = HashMap<Int, Any>()
                    // Output order is not guaranteed; identify by shape.
                    for (i in 0 until model.outputTensorCount) {
                        val shape = model.getOutputTensor(i).shape()
                        outputs[i] = if (shape.size == 3 && shape[2] == 16)
                            regressors else classificators
                    }
                    model.runForMultipleInputsOutputs(arrayOf<Any>(input), outputs)
                    for (i in 0 until 896) {
                        val logit = classificators[0][i][0]
                        if (logit < 0f) continue // prob < 0.5
                        if (regressors[0][i][2] >= 0.40f * 128f) return true
                    }
                } finally {
                    if (small !== tile) small?.recycle()
                    if (tile !== frame) tile?.recycle()
                }
            }
            false
        } catch (e: Throwable) {
            Log.w(TAG, "face guard failed: ${e.message}")
            false
        }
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
        inputBuffer.rewind()
        for (pixel in pixels) {
            inputBuffer.putFloat(((pixel shr 16) and 0xFF) / 255f)
            inputBuffer.putFloat(((pixel shr 8) and 0xFF) / 255f)
            inputBuffer.putFloat((pixel and 0xFF) / 255f)
        }
        inputBuffer.rewind()
        model.run(inputBuffer, output)
        // [drawings, hentai, neutral, porn, sexy]; drawings ignored.
        lastTileHentai = output[0][1]
        return (output[0][1] + output[0][3] + 0.25f * output[0][4])
            .coerceIn(0f, 1f)
    }
}
