package com.selfblock.guardian

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * Neumorphic IRON WILL ring: red arc = fraction of the current
 * 24-hour cycle elapsed since the streak start moment, set by
 * StreakActivity every second ((elapsed mod 24h) / 24h, quantised
 * to whole minutes). At fraction 0 nothing red is drawn at all —
 * no arc and no tip dot — so a freshly started timer shows an
 * empty wheel that then grows minute by minute and restarts
 * empty after each 24 hours.
 */
class StreakRingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Fraction of the current 24h cycle, set by StreakActivity. */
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
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#B8C2CE")
    }
    private val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#EF4444") }
    private val tipRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val f = fraction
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
        // Hour ticks on the track: fixed reference so slow movement shows.
        tickPaint.strokeWidth = 2f * density
        for (h in 0 until 24) {
            val ang = Math.toRadians(-90.0 + h * 15.0)
            val r1 = ringR - stroke / 2f + 2f * density
            val r2 = ringR + stroke / 2f - 2f * density
            canvas.drawLine(
                cx + (r1 * cos(ang)).toFloat(), cy + (r1 * sin(ang)).toFloat(),
                cx + (r2 * cos(ang)).toFloat(), cy + (r2 * sin(ang)).toFloat(),
                tickPaint
            )
        }
        if (f > 0.0005f) {
            canvas.drawArc(rect, -90f, f * 360f, false, arcPaint)
        }
        // Leading-edge tip dot (white ring + red centre). Hidden at
        // zero progress so the wheel starts completely empty.
        if (f > 0.0005f) {
        val tipAng = Math.toRadians(-90.0 + f * 360.0)
        val tipX = cx + (ringR * cos(tipAng)).toFloat()
        val tipY = cy + (ringR * sin(tipAng)).toFloat()
        canvas.drawCircle(tipX, tipY, 10f * density, tipRingPaint)
        canvas.drawCircle(tipX, tipY, 7f * density, tipPaint)
        }
        canvas.drawCircle(cx, cy, ringR - stroke / 2f - 10f * density, innerPaint)

    }
}
