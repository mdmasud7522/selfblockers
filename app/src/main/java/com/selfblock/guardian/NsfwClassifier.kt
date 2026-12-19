package com.selfblock.guardian

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class NsfwClassifier(context: Context) {

    companion object {
        private const val MODEL_FILE = "nsfw_model.tflite"
        private const val INPUT_SIZE = 224
        const val BLOCK_THRESHOLD = 0.75f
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
        } catch (e: Exception) {
            Log.i("NsfwClassifier", "No model loaded (${e.message}); image scoring disabled.")
            interpreter = null
        }
    }

    fun isReady(): Boolean = interpreter != null

    fun classify(bitmap: Bitmap): Float? {
        val model = interpreter ?: return null
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val input = bitmapToByteBuffer(resized)
        val output = Array(1) { FloatArray(1) }
        try { model.run(input, output) } finally {
            if (resized !== bitmap) resized.recycle()
        }
        return output[0][0]
    }

    private fun bitmapToByteBuffer(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3)
        buffer.order(ByteOrder.nativeOrder())
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (pixel in pixels) {
            buffer.putFloat(((pixel shr 16) and 0xFF) / 255.0f)
            buffer.putFloat(((pixel shr 8) and 0xFF) / 255.0f)
            buffer.putFloat((pixel and 0xFF) / 255.0f)
        }
        buffer.rewind()
        return buffer
    }
}