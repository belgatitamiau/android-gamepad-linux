package com.gamepadbridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Vertical battery indicator: a battery pictogram on top and a slim bar below
 * it, both in the current theme accent.
 */
class BatteryBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
    }
    private val rect = RectF()
    private var level = 1f

    private val density: Float get() = resources.displayMetrics.density

    fun setAccentColor(color: Int) {
        fillPaint.color = color
        iconPaint.color = color
        // same hue at ~20% alpha so the track reads as "empty capacity"
        trackPaint.color = (color and 0x00FFFFFF) or 0x33000000
        invalidate()
    }

    fun setLevel(fraction: Float) {
        level = fraction.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val d = density

        val iconHeight = 11f * d
        val gap = 5f * d
        drawIcon(canvas, w, d, iconHeight)

        val barWidth = 8f * d
        val barLeft = (w - barWidth) / 2f
        val barTop = iconHeight + gap
        val barHeight = h - barTop
        if (barHeight <= 0f) return
        val radius = barWidth / 2f

        rect.set(barLeft, barTop, barLeft + barWidth, h)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        if (level <= 0f) return
        val fillHeight = (barHeight * level).coerceAtLeast(barWidth) // keep the rounded cap visible
        rect.set(barLeft, h - fillHeight, barLeft + barWidth, h)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
    }

    private fun drawIcon(canvas: Canvas, width: Float, d: Float, height: Float) {
        val stroke = 2.2f * d
        val nubWidth = 2.2f * d
        val nubHeight = 5f * d
        val gap = 1.2f * d
        val bodyWidth = width - nubWidth - gap

        // Horizontal body outline (the battery lies on its side).
        iconPaint.style = Paint.Style.STROKE
        iconPaint.strokeWidth = stroke
        rect.set(stroke / 2f, stroke / 2f, bodyWidth - stroke / 2f, height - stroke / 2f)
        canvas.drawRoundRect(rect, 2.6f * d, 2.6f * d, iconPaint)

        // terminal nub on the right, vertically centred
        iconPaint.style = Paint.Style.FILL
        val nubLeft = bodyWidth + gap
        val nubTop = (height - nubHeight) / 2f
        rect.set(nubLeft, nubTop, nubLeft + nubWidth, nubTop + nubHeight)
        canvas.drawRoundRect(rect, 1f * d, 1f * d, iconPaint)
    }
}
