package com.selfblock.guardian

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.nio.FloatBuffer
import kotlin.math.exp

/**
 * Marqo/nsfw-image-detection-384 (ViT-tiny, Apache-2.0 — see
 * MODEL_NOTICE.md), int8-quantized ONNX export, as a SECOND
 * opinion on GantMan block candidates only (6.2 ensemble veto).
 *
 * Why: GantMan's porn class fires on AI-art smooth skin and
 * close-up faces (user's AI-couple reel: porn 0.89 on a clothed
 * romantic frame, 18/24 frames hot). Marqo on the same frames:
 * 0/48 at >= 0.8. So a GantMan candidate blocks only when Marqo
 * also scores NSFW >= 0.8; below that Marqo vetoes the block.
 * It runs only on candidates, so normal scans pay nothing.
 *
 * Input pixel_values [1,3,384,384] float NCHW RGB, shortest
 * edge resized to 384, center crop, (x/255 - 0.5) / 0.5.
 * Output logits [1,2] = [NSFW, SFW]; softmax index 0.
 * Runs fully on-device. If it fails to load, classify returns
 * null and the caller falls back to the GantMan logic alone —
 * scanning is never disabled by a Marqo failure.
 */
class MarqoClassifier(context: Context) {

    companion object {
        private const val TAG = "MarqoClassifier"
        private const val MODEL_FILE = "marqo_nsfw.onnx"
        private const val INPUT_SIZE = 384
        /** At/above this Marqo agrees the frame is explicit. */
        const val AGREE_THRESHOLD = 0.8f
    }

    private val appContext = context.applicationContext
    private var env: OrtEnvironment? = null
    private var session: OrtSession? = null
    private var loadTried = false
    private var lastLoadFailAt = 0L

    /** Why Marqo failed to load, for a user-visible toast. */
    var loadError: String? = null
        private set

    /** 6.3: load the session ahead of the first candidate, on a
     *  background thread, so that candidate pays no load delay. */
    @Synchronized
    fun preload() { ensureLoaded() }

    @Synchronized
    private fun ensureLoaded(): OrtSession? {
        // 6.4: a failed preload must not disable Marqo forever;
        // retry at most every 30s.
        if (loadTried && (session != null ||
            System.currentTimeMillis() - lastLoadFailAt < 30_000L))
            return session
        loadTried = true
        return try {
            val bytes = appContext.assets.open(MODEL_FILE)
                .use { it.readBytes() }
            val e = OrtEnvironment.getEnvironment()
            val options = OrtSession.SessionOptions()
            options.setIntraOpNumThreads(4)
            options.setOptimizationLevel(
                OrtSession.SessionOptions.OptLevel.ALL_OPT)
            env = e
            session = try {
                e.createSession(bytes, options)
            } catch (t: Throwable) {
                // ALL_OPT can reject quantized ops on some
                // runtimes; plain session options still run.
                Log.w(TAG, "Marqo ALL_OPT failed, retrying plain: ${t.message}")
                e.createSession(bytes, OrtSession.SessionOptions())
            }
            Log.i(TAG, "Marqo model loaded (${bytes.size} bytes).")
            session
        } catch (t: Throwable) {
            loadError = "${t.javaClass.simpleName}: ${t.message}"
            lastLoadFailAt = System.currentTimeMillis()
            Log.w(TAG, "Marqo load failed: $loadError")
            session = null
            null
        }
    }

    /**
     * NSFW probability 0..1 for the whole frame, or null when
     * Marqo is unavailable (caller falls back to GantMan alone).
     * [frame] is the downscaled screen bitmap.
     */
    @Synchronized
    fun classify(frame: Bitmap): Float? {
        val s = ensureLoaded() ?: return null
        val e = env ?: return null
        var scaled: Bitmap? = null
        var cropped: Bitmap? = null
        var tensor: OnnxTensor? = null
        var result: OrtSession.Result? = null
        return try {
            // Shortest edge to 384, then center crop 384x384
            // (timm eval preprocessing for this model).
            val scale = INPUT_SIZE.toFloat() /
                minOf(frame.width, frame.height).coerceAtLeast(1)
            val sc = Bitmap.createScaledBitmap(
                frame,
                (frame.width * scale).toInt().coerceAtLeast(INPUT_SIZE),
                (frame.height * scale).toInt().coerceAtLeast(INPUT_SIZE),
                true)
            scaled = sc
            val crop = Bitmap.createBitmap(
                sc,
                (sc.width - INPUT_SIZE) / 2,
                (sc.height - INPUT_SIZE) / 2,
                INPUT_SIZE, INPUT_SIZE)
            cropped = crop
            val px = IntArray(INPUT_SIZE * INPUT_SIZE)
            crop.getPixels(px, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
            val data = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)
            val plane = INPUT_SIZE * INPUT_SIZE
            for (i in px.indices) {
                val p = px[i]
                data[i] = ((p shr 16) and 0xFF) / 127.5f - 1f
                data[plane + i] = ((p shr 8) and 0xFF) / 127.5f - 1f
                data[2 * plane + i] = (p and 0xFF) / 127.5f - 1f
            }
            val t = OnnxTensor.createTensor(
                e, FloatBuffer.wrap(data),
                longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong()))
            tensor = t
            val r = s.run(mapOf("pixel_values" to t))
            result = r
            @Suppress("UNCHECKED_CAST")
            val logits = (r[0].value as Array<FloatArray>)[0]
            // [NSFW, SFW] softmax, index 0.
            val m = maxOf(logits[0], logits[1])
            val a = exp((logits[0] - m).toDouble())
            val b = exp((logits[1] - m).toDouble())
            (a / (a + b)).toFloat()
        } catch (t: Throwable) {
            loadError = "${t.javaClass.simpleName}: ${t.message}"
            Log.w(TAG, "Marqo classify failed: $loadError")
            null
        } finally {
            try { result?.close() } catch (_: Throwable) { }
            try { tensor?.close() } catch (_: Throwable) { }
            if (cropped !== scaled) cropped?.recycle()
            if (scaled !== frame) scaled?.recycle()
        }
    }
}
