package com.selfblock.guardian

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/** Neumorphic ring: red arc = fraction of the current 24h day completed. */
class StreakRingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var fraction: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1A0F172A") }
    private val outerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4F6F9") }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EEF1F5") }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#D9DFE6")
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#EF4444")
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val outerR = minOf(width, height) / 2f - 4f * density
        canvas.drawCircle(cx, cy + 5f * density, outerR, shadowPaint)
        canvas.drawCircle(cx, cy, outerR, outerPaint)
        val stroke = 17f * density
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke
        val ringR = outerR - 22f * density
        val rect = RectF(cx - ringR, cy - ringR, cx + ringR, cy + ringR)
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        if (fraction > 0.001f) {
            canvas.drawArc(rect, -90f, fraction * 360f, false, arcPaint)
        }
        canvas.drawCircle(cx, cy, ringR - stroke / 2f - 10f * density, innerPaint)
    }
}
