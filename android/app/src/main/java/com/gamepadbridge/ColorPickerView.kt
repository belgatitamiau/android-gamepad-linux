package com.gamepadbridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

/**
 * Saturation/value square with a hue slider underneath. Touch to pick a
 * colour; [onColorChanged] fires on every move.
 */
class ColorPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    var onColorChanged: ((Int) -> Unit)? = null

    private var hue = 205f
    private var saturation = 0.8f
    private var value = 0.9f

    private val density = resources.displayMetrics.density
    private val hueBarHeight = 20f * density
    private val gap = 10f * density

    private val squareRect = RectF()
    private val hueRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.WHITE
    }
    private val markerShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f * density
        color = 0x66000000
    }

    val color: Int
        get() = Color.HSVToColor(floatArrayOf(hue, saturation, value))

    fun setColor(argb: Int) {
        val hsv = FloatArray(3)
        Color.colorToHSV(argb, hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val side = minOf(w.toFloat(), h - hueBarHeight - gap).coerceAtLeast(1f)
        squareRect.set(0f, 0f, side, side)
        hueRect.set(0f, squareRect.bottom + gap, w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        if (squareRect.isEmpty) return

        // hue base, then saturation (white -> transparent), then value
        paint.shader = null
        paint.color = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
        canvas.drawRect(squareRect, paint)

        paint.shader = LinearGradient(
            squareRect.left, squareRect.top, squareRect.right, squareRect.top,
            Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        canvas.drawRect(squareRect, paint)

        paint.shader = LinearGradient(
            squareRect.left, squareRect.top, squareRect.left, squareRect.bottom,
            0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRect(squareRect, paint)
        paint.shader = null

        // hue slider
        val colors = intArrayOf(
            0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(),
            0xFF00FFFF.toInt(), 0xFF0000FF.toInt(), 0xFFFF00FF.toInt(), 0xFFFF0000.toInt()
        )
        paint.shader = LinearGradient(
            hueRect.left, hueRect.top, hueRect.right, hueRect.top,
            colors, null, Shader.TileMode.CLAMP
        )
        val radius = hueBarHeight / 2f
        canvas.drawRoundRect(hueRect, radius, radius, paint)
        paint.shader = null

        // selection markers
        val mx = squareRect.left + saturation * squareRect.width()
        val my = squareRect.top + (1f - value) * squareRect.height()
        canvas.drawCircle(mx, my, 7f * density, markerShadow)
        canvas.drawCircle(mx, my, 7f * density, markerPaint)

        val hx = hueRect.left + (hue / 360f) * hueRect.width()
        val hy = hueRect.centerY()
        val hr = hueBarHeight / 2f - 1f
        canvas.drawCircle(hx, hy, hr, markerShadow)
        canvas.drawCircle(hx, hy, hr, markerPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val x = event.x.coerceIn(0f, width.toFloat())
                val y = event.y.coerceIn(0f, height.toFloat())
                if (y <= squareRect.bottom) {
                    saturation = ((x - squareRect.left) / squareRect.width()).coerceIn(0f, 1f)
                    value = 1f - ((y - squareRect.top) / squareRect.height()).coerceIn(0f, 1f)
                } else if (y >= hueRect.top) {
                    hue = ((x - hueRect.left) / hueRect.width()).coerceIn(0f, 1f) * 360f
                }
                invalidate()
                onColorChanged?.invoke(color)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
