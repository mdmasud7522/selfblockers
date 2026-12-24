package com.selfblock.guardian

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Yahoo open_nsfw (ResNet-50 1by2) TFLite model, quantized variant
 * (devzwy/open_nsfw_android data/nsfw2.tflite, BSD-2 Yahoo — see
 * MODEL_NOTICE.md). Input [1,224,224,3] float32 BGR with VGG mean
 * subtraction; output [1,2] = [SFW, NSFW]. Runs fully on-device.
 */
class NsfwClassifier(context: Context) {

    companion object {
        private const val MODEL_FILE = "nsfw_model.tflite"
        private const val INPUT_SIZE = 224
        const val BLOCK_THRESHOLD = 0.70f
    }

    private var interpreter: Interpreter? = null

    /** Why the model failed to load, for a user-visible toast. */
    var loadError: String? = null
        private set

    init {
        try {
            // Read through a plain stream into a direct buffer.
            // assets.openFd() throws when the asset is stored
            // compressed in the APK, which silently left the
            // classifier unready and image scanning never started.
            val bytes = context.assets.open(MODEL_FILE).use { it.readBytes() }
            val buffer = ByteBuffer.allocateDirect(bytes.size)
            buffer.order(ByteOrder.nativeOrder())
            buffer.put(bytes)
            buffer.rewind()
            interpreter = Interpreter(buffer, Interpreter.Options().setNumThreads(2))
            Log.i("NsfwClassifier", "NSFW model loaded (${bytes.size} bytes).")
        } catch (e: Throwable) {
            loadError = "${e.javaClass.simpleName}: ${e.message}"
            Log.w("NsfwClassifier", "Model load failed: $loadError")
            interpreter = null
        }
    }

    fun isReady(): Boolean = interpreter != null

    /** Returns NSFW probability 0..1, or null if model unavailable. */
    fun classify(bitmap: Bitmap): Float? {
        val model = interpreter ?: return null
        // Aspect-preserving: scale so the SHORTEST side is 256 (the
        // open_nsfw preprocessing), then center-crop 224x224. The old
        // createScaledBitmap(bitmap, 256, 256) squashed tall/wide screen
        // frames into a square, distorting what the model sees.
        val scale = 256f / minOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val scaledWidth = (bitmap.width * scale).toInt().coerceAtLeast(INPUT_SIZE)
        val scaledHeight = (bitmap.height * scale).toInt().coerceAtLeast(INPUT_SIZE)
        val scaled = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)
        val cropX = ((scaled.width - INPUT_SIZE) / 2).coerceAtLeast(0)
        val cropY = ((scaled.height - INPUT_SIZE) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, cropX, cropY, INPUT_SIZE, INPUT_SIZE)
        try {
            val input = bitmapToByteBuffer(cropped)
            val output = Array(1) { FloatArray(2) }
            model.run(input, output)
            return output[0][1].coerceIn(0f, 1f)
        } catch (e: Throwable) {
            Log.w("NsfwClassifier", "classify failed: ${e.message}")
            return null
        } finally {
            if (cropped !== scaled) cropped.recycle()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun bitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3)
        buffer.order(ByteOrder.nativeOrder())
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            buffer.putFloat(b - 103.939f)
            buffer.putFloat(g - 116.779f)
            buffer.putFloat(r - 123.68f)
        }
        buffer.rewind()
        return buffer
    }
}
