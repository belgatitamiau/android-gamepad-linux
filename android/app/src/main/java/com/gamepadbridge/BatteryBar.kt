package com.gamepadbridge

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View

/**
 * Vertical battery indicator: a battery silhouette with a lightning bolt on
 * top and a slim level bar below, everything in the current theme accent.
 */
class BatteryBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.WHITE
    }
    private val nubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val boltPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    // Quarter marks on the level bar, so a drop of a few percent is readable.
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x99FFFFFF.toInt()
    }
    private val rect = RectF()
    private val boltPath = Path()

    private var level = 1f
    private val density: Float get() = resources.displayMetrics.density

    fun setAccentColor(color: Int) {
        fillPaint.color = color
        bodyPaint.color = color
        nubPaint.color = color
        boltPaint.color = color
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

        val iconHeight = 15f * d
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

        if (level > 0f) {
            val fillHeight = (barHeight * level).coerceAtLeast(barWidth) // keep the rounded cap visible
            rect.set(barLeft, h - fillHeight, barLeft + barWidth, h)
            canvas.drawRoundRect(rect, radius, radius, fillPaint)
        }

        // Four equal divisions (25/50/75%), kept inside the bar.
        tickPaint.strokeWidth = 1f * d
        val inset = 0.5f * d
        for (i in 1..3) {
            val y = h - barHeight * (i / 4f)
            canvas.drawLine(barLeft + inset, y, barLeft + barWidth - inset, y, tickPaint)
        }
    }

    private fun drawIcon(canvas: Canvas, width: Float, d: Float, height: Float) {
        val stroke = 2.2f * d
        val nubWidth = 2.6f * d
        val nubGap = 1.4f * d
        val nubHeight = 4.6f * d
        val bodyWidth = width - nubWidth - nubGap
        val bodyHeight = 10.5f * d
        val bodyTop = (height - bodyHeight) / 2f
        val corner = 3f * d

        // lightning bolt in a 0..1 box, centred on the body and taller than it
        buildBolt(bodyWidth / 2f, height, 10f * d)

        val layer = canvas.saveLayer(0f, 0f, width, height, null)

        bodyPaint.strokeWidth = stroke
        rect.set(
            stroke / 2f,
            bodyTop + stroke / 2f,
            bodyWidth - stroke / 2f,
            bodyTop + bodyHeight - stroke / 2f
        )
        canvas.drawRoundRect(rect, corner, corner, bodyPaint)

        val nubLeft = bodyWidth + nubGap
        val nubTop = (height - nubHeight) / 2f
        rect.set(nubLeft, nubTop, nubLeft + nubWidth, nubTop + nubHeight)
        canvas.drawRoundRect(rect, 0.8f * d, 0.8f * d, nubPaint)

        // cut a gap around the bolt so it breaks the outline, like the icon
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * d
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawPath(boltPath, cut)

        canvas.restoreToCount(layer)
        canvas.drawPath(boltPath, boltPaint)
    }

    private fun buildBolt(centerX: Float, height: Float, width: Float) {
        // x in 0..1 across the bolt, y in 0..1 across the icon height
        val points = floatArrayOf(
            0.62f, 0.02f,
            0.28f, 0.56f,
            0.50f, 0.56f,
            0.38f, 0.98f,
            0.74f, 0.44f,
            0.52f, 0.44f
        )
        boltPath.reset()
        var i = 0
        while (i < points.size) {
            val x = centerX + (points[i] - 0.5f) * width
            val y = points[i + 1] * height
            if (i == 0) boltPath.moveTo(x, y) else boltPath.lineTo(x, y)
            i += 2
        }
        boltPath.close()
    }
}
