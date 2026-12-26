package com.example.humidityreader

import android.content.Context
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/** Draws the outline to line the sensor up with, and dims everything outside it. */
internal class GuideOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val scrimColor = ContextCompat.getColor(context, R.color.scrim)
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.on_background)
    }
    private val topPaint = Paint(outlinePaint).apply { color = ContextCompat.getColor(context, R.color.safe) }
    private val bottomPaint = Paint(outlinePaint).apply { color = ContextCompat.getColor(context, R.color.unsafe) }

    private val outline = Path()
    private var guide = SensorGuide.centeredIn(0, 0)
    private val cornerRadius = 8 * density

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        guide = SensorGuide.centeredIn(width, height)
        val sharp = Path().apply {
            guide.outline.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
            close()
        }
        Paint().apply { pathEffect = CornerPathEffect(cornerRadius) }.getFillPath(sharp, outline)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.clipOutPath(outline)
        canvas.drawColor(scrimColor)
        canvas.restore()

        canvas.drawPath(outline, outlinePaint)
        // The coloured ends show which way up the sensor goes.
        val left = guide.left + cornerRadius
        val right = guide.right - cornerRadius
        canvas.drawLine(left, guide.top, right, guide.top, topPaint)
        canvas.drawLine(left, guide.bottom, right, guide.bottom, bottomPaint)
    }
}
