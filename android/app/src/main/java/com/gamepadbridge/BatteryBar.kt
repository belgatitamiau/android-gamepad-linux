package com.gamepadbridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Slim vertical battery bar: a translucent track in the theme accent colour
 * and a rounded fill that grows from the bottom.
 */
class BatteryBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val rect = RectF()
    private var level = 1f

    fun setAccentColor(color: Int) {
        fillPaint.color = color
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
        val radius = w / 2f

        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, radius, radius, trackPaint)

        if (level <= 0f) return
        val fillHeight = (h * level).coerceAtLeast(w) // keep the rounded cap visible
        rect.set(0f, h - fillHeight, w, h)
        canvas.drawRoundRect(rect, radius, radius, fillPaint)
    }
}
