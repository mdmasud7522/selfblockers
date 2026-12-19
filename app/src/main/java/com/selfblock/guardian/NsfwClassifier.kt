package com.selfblock.guardian

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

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

    init {
        try {
            val afd = context.assets.openFd(MODEL_FILE)
            val inputStream = afd.createInputStream()
            val buffer = inputStream.channel.map(
                FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength
            )
            interpreter = Interpreter(buffer)
            Log.i("NsfwClassifier", "NSFW model loaded.")
        } catch (e: Exception) {
            Log.i("NsfwClassifier", "No model loaded (${e.message}); image scoring disabled.")
            interpreter = null
        }
    }

    fun isReady(): Boolean = interpreter != null

    /** Returns NSFW probability 0..1, or null if model unavailable. */
    fun classify(bitmap: Bitmap): Float? {
        val model = interpreter ?: return null
        val scaled = Bitmap.createScaledBitmap(bitmap, 256, 256, true)
        val cropped = Bitmap.createBitmap(scaled, 16, 16, INPUT_SIZE, INPUT_SIZE)
        try {
            val input = bitmapToByteBuffer(cropped)
            val output = Array(1) { FloatArray(2) }
            model.run(input, output)
            return output[0][1].coerceIn(0f, 1f)
        } catch (e: Exception) {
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
