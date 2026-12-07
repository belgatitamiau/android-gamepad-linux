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
 * Wide saturation/value area with a vertical hue slider on the right.
 * Touch to pick a colour; [onColorChanged] fires on every move.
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
    private val hueBarWidth = 20f * density
    private val gap = 10f * density

    private val svRect = RectF()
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
        val svWidth = (w - hueBarWidth - gap).coerceAtLeast(1f)
        svRect.set(0f, 0f, svWidth, h.toFloat())
        hueRect.set(w - hueBarWidth, 0f, w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        if (svRect.isEmpty) return

        // hue base, then saturation (white -> transparent), then value
        paint.shader = null
        paint.color = Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
        canvas.drawRect(svRect, paint)

        paint.shader = LinearGradient(
            svRect.left, svRect.top, svRect.right, svRect.top,
            Color.WHITE, 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        canvas.drawRect(svRect, paint)

        paint.shader = LinearGradient(
            svRect.left, svRect.top, svRect.left, svRect.bottom,
            0x00000000, 0xFF000000.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawRect(svRect, paint)
        paint.shader = null

        // vertical hue slider
        val colors = intArrayOf(
            0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FF00.toInt(),
            0xFF00FFFF.toInt(), 0xFF0000FF.toInt(), 0xFFFF00FF.toInt(), 0xFFFF0000.toInt()
        )
        paint.shader = LinearGradient(
            hueRect.left, hueRect.top, hueRect.left, hueRect.bottom,
            colors, null, Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(hueRect, hueBarWidth / 2f, hueBarWidth / 2f, paint)
        paint.shader = null

        // selection markers (kept fully inside their tracks)
        val mr = 7f * density
        val mx = (svRect.left + saturation * svRect.width())
            .coerceIn(svRect.left + mr, svRect.right - mr)
        val my = (svRect.top + (1f - value) * svRect.height())
            .coerceIn(svRect.top + mr, svRect.bottom - mr)
        canvas.drawCircle(mx, my, mr, markerShadow)
        canvas.drawCircle(mx, my, mr, markerPaint)

        val hr = hueBarWidth / 2f - 1f
        val hy = (hueRect.top + (hue / 360f) * hueRect.height())
            .coerceIn(hueRect.top + hr, hueRect.bottom - hr)
        canvas.drawCircle(hueRect.centerX(), hy, hr, markerShadow)
        canvas.drawCircle(hueRect.centerX(), hy, hr, markerPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val x = event.x.coerceIn(0f, width.toFloat())
                val y = event.y.coerceIn(0f, height.toFloat())
                if (x <= svRect.right) {
                    saturation = (x / svRect.width()).coerceIn(0f, 1f)
                    value = 1f - (y / svRect.height()).coerceIn(0f, 1f)
                } else if (x >= hueRect.left) {
                    hue = ((y - hueRect.top) / hueRect.height()).coerceIn(0f, 1f) * 360f
                }
                invalidate()
                onColorChanged?.invoke(color)
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
