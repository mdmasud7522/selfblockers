package com.selfblock.guardian

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Second stage: NudeNet 320n body-part detector (assets/320n.onnx).
 * Confirms a block only when an EXPOSED body part is found, so
 * faces, clothed people and bare skin alone never block.
 * Runs fully on-device. Not thread safe: NsfwClassifier calls it
 * from its @Synchronized scan.
 */
class NudityVerifier(context: Context) {

    companion object {
        private const val MODEL_FILE = "320n.onnx"
        private const val SIZE = 320
        private const val CLASS_COUNT = 18
        // Tune on real frames. Lower = catches more, more mistakes.
        const val MIN_CONFIDENCE = 0.35f
        // Class 14 (MALE_GENITALIA_EXPOSED) falsely fires on normal
        // face close-ups (seen up to 0.61), so it alone needs 0.70.
        private const val MALE_GENITALIA_MIN = 0.70f
        // Class 3 (FEMALE_BREAST_EXPOSED) falsely fired at
        // 0.63-0.70 on a clothed face close-up in a non-center
        // (bottom) tile, so off-center it alone needs 0.75.
        // Center and full-frame tiles keep 0.35.
        private const val BREAST_EDGE_MIN = 0.75f
        // NudeNet label indices that count as explicit:
        // 2 buttocks, 3 female breast, 4 female genitalia,
        // 6 anus, 14 male genitalia (all EXPOSED).
        private val EXPLICIT = intArrayOf(2, 3, 4, 6, 14)

        private fun thresholdFor(cls: Int, tilePosition: String): Float =
            when {
                cls == 14 -> MALE_GENITALIA_MIN
                cls == 3 && !tilePosition.startsWith("center") &&
                    tilePosition != "full" -> BREAST_EDGE_MIN
                else -> MIN_CONFIDENCE
            }
    }

    /** Class index behind the last explicitScore() result, or
     *  -1 when no explicit class cleared its threshold (7.5
     *  block-notification diagnostic). */
    @Volatile var lastExplicitClass: Int = -1
        private set

    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val pixels = IntArray(SIZE * SIZE)
    private val floats = FloatArray(3 * SIZE * SIZE)
    private val buffer = ByteBuffer.allocateDirect(4 * 3 * SIZE * SIZE)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()

    // Throws if the model is missing; the caller handles it.
    init {
        val bytes = context.assets.open(MODEL_FILE).use { it.readBytes() }
        session = OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(4)
            env.createSession(bytes, options)
        }
    }

    /**
     * Highest confidence of any explicit class that clears its own
     * per-class threshold, 0..1; 0 when none does. Filtering here
     * (not in the caller) means a class-14 score below 0.70, or a
     * class-3 score below 0.75 on a non-center tile, can never
     * reach NsfwClassifier's MIN_CONFIDENCE checks and block --
     * and a rejected score does not stop the caller checking the
     * remaining tiles. tilePosition uses the scan-log tile names:
     * top/center/bottom, left/center/right, or full.
     */
    fun explicitScore(square: Bitmap, tilePosition: String = "full"): Float {
        // Draw into a software SIZE x SIZE canvas (tiles are square).
        val input = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        try {
            Canvas(input).apply {
                drawColor(Color.BLACK)
                drawBitmap(square, null, Rect(0, 0, SIZE, SIZE),
                    Paint(Paint.FILTER_BITMAP_FLAG))
            }
            input.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        } finally {
            input.recycle()
        }
        // NCHW, RGB, 0..1.
        val plane = SIZE * SIZE
        for (i in 0 until plane) {
            val p = pixels[i]
            floats[i] = ((p shr 16) and 0xFF) / 255f
            floats[plane + i] = ((p shr 8) and 0xFF) / 255f
            floats[2 * plane + i] = (p and 0xFF) / 255f
        }
        buffer.rewind()
        buffer.put(floats)
        buffer.rewind()

        val shape = longArrayOf(1, 3, SIZE.toLong(), SIZE.toLong())
        OnnxTensor.createTensor(env, buffer, shape).use { tensor ->
            session.run(mapOf(session.inputNames.first() to tensor)).use { result ->
                // [1, 4 box + 18 classes, anchors]
                @Suppress("UNCHECKED_CAST")
                val out = (result[0].value as Array<Array<FloatArray>>)[0]
                check(out.size == 4 + CLASS_COUNT) { "unexpected output ${out.size}" }
                var best = 0f
                var bestClass = -1
                for (c in EXPLICIT) {
                    val threshold = thresholdFor(c, tilePosition)
                    for (v in out[4 + c]) {
                        if (v >= threshold && v > best) {
                            best = v
                            bestClass = c
                        }
                    }
                }
                lastExplicitClass = bestClass
                return best
            }
        }
    }
}
