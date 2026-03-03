package com.example.acadmate

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * A simple ring-progress view drawn entirely with Canvas.
 * Completely independent of Material theme — works with any theme.
 *
 * - Background track = light gray ring
 * - Foreground arc   = green, sweeps from −90° (12 o'clock) clockwise
 * - progress: 0..100
 */
class TimerCircleView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var progress: Int = 100
        set(value) {
            field = value.coerceIn(0, 100)
            invalidate()
        }

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 28f   // will be scaled in onDraw
        strokeCap = Paint.Cap.ROUND
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 28f
        strokeCap = Paint.Cap.ROUND
    }

    private val oval = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = w * 0.055f          // ~5.5% of view width
        val half   = stroke / 2f
        val cx     = w / 2f
        val cy     = h / 2f

        // Track ring
        trackPaint.color  = 0xFFE5E7EB.toInt()
        trackPaint.strokeWidth = stroke
        oval.set(half, half, w - half, h - half)
        canvas.drawArc(oval, -90f, 360f, false, trackPaint)

        // Progress arc
        progressPaint.color = ContextCompat.getColor(context, R.color.primary_green)
        progressPaint.strokeWidth = stroke
        val sweep = 360f * (progress / 100f)
        if (sweep > 0f) {
            canvas.drawArc(oval, -90f, sweep, false, progressPaint)
        }
    }
}
