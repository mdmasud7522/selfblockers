package com.selfblock.guardian

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

/**
 * Neumorphic IRON WILL ring: red arc = fraction of the current calendar
 * day completed (empty at local midnight, full at the next midnight).
 *
 * 1.6 fix for "ring is stuck": the view now animates ITSELF. While it
 * is attached and visible it recomputes the day fraction from the
 * clock on every draw and schedules the next redraw 1 second later,
 * so the arc moves continuously even if the activity's own timer is
 * paused, delayed, or the fraction was only set once. A white-ringed
 * tip dot marks the arc's leading edge and hour ticks ring the track,
 * so the (slow: 0.25 deg/min) movement is actually visible against a
 * fixed reference over a few minutes instead of looking frozen.
 */
class StreakRingView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Optional externally-set fraction; the clock value wins on draw. */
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

    /** Fraction of the current calendar day elapsed, from the clock. */
    private fun dayFractionNow(): Float {
        val nowMs = System.currentTimeMillis()
        val midnight = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMs = midnight.timeInMillis
        midnight.add(Calendar.DAY_OF_YEAR, 1)
        val dayLengthMs = (midnight.timeInMillis - dayStartMs).coerceAtLeast(1L)
        return ((nowMs - dayStartMs).toFloat() / dayLengthMs.toFloat()).coerceIn(0f, 1f)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Always derive from the clock: never a stale set-once value.
        val f = dayFractionNow()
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
        // Leading-edge tip dot (white ring + red centre).
        val tipAng = Math.toRadians(-90.0 + f * 360.0)
        val tipX = cx + (ringR * cos(tipAng)).toFloat()
        val tipY = cy + (ringR * sin(tipAng)).toFloat()
        canvas.drawCircle(tipX, tipY, 10f * density, tipRingPaint)
        canvas.drawCircle(tipX, tipY, 7f * density, tipPaint)
        canvas.drawCircle(cx, cy, ringR - stroke / 2f - 10f * density, innerPaint)

        // Self-animation: redraw every second while on screen, so the
        // arc/tip advance continuously with time.
        if (isAttachedToWindow && visibility == VISIBLE && windowVisibility == VISIBLE) {
            postInvalidateDelayed(1000L)
        }
    }
}
