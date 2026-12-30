package com.jlindemann.science.views

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable

/** The signs the chat's charts use. A chart and its legend both draw them here, so they match. */
enum class ChartMark { CIRCLE, SQUARE, TRIANGLE, DIAMOND, CROSS, BAR, OUTLINE, DASHES, SWATCH }

private val path = Path()

/** Draw [mark] around a point. [paint]'s colour is used; its style is set by the mark. */
fun Canvas.drawMark(mark: ChartMark, x: Float, y: Float, radius: Float, paint: Paint) {
    val width = paint.strokeWidth
    paint.style = Paint.Style.FILL
    when (mark) {
        ChartMark.CIRCLE -> drawCircle(x, y, radius, paint)
        ChartMark.SQUARE -> drawRect(x - radius * .88f, y - radius * .88f, x + radius * .88f, y + radius * .88f, paint)
        ChartMark.TRIANGLE -> {
            path.reset()
            path.moveTo(x, y - radius * 1.1f)
            path.lineTo(x + radius * 1.1f, y + radius * .85f)
            path.lineTo(x - radius * 1.1f, y + radius * .85f)
            path.close()
            drawPath(path, paint)
        }
        ChartMark.DIAMOND -> {
            path.reset()
            path.moveTo(x, y - radius * 1.2f)
            path.lineTo(x + radius * 1.2f, y)
            path.lineTo(x, y + radius * 1.2f)
            path.lineTo(x - radius * 1.2f, y)
            path.close()
            drawPath(path, paint)
        }
        ChartMark.CROSS -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = radius * .6f
            drawLine(x - radius * .8f, y - radius * .8f, x + radius * .8f, y + radius * .8f, paint)
            drawLine(x - radius * .8f, y + radius * .8f, x + radius * .8f, y - radius * .8f, paint)
        }
        ChartMark.BAR -> drawRoundRect(x - radius * 1.3f, y - radius * .7f, x + radius * 1.3f, y + radius * .7f, radius * .4f, radius * .4f, paint)
        ChartMark.OUTLINE -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = radius * .22f
            drawRoundRect(x - radius * .9f, y - radius * .9f, x + radius * .9f, y + radius * .9f, radius * .35f, radius * .35f, paint)
        }
        ChartMark.DASHES -> {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = radius * .4f
            paint.pathEffect = DashPathEffect(floatArrayOf(radius * .65f, radius * .4f), 0f)
            drawLine(x, y - radius * 1.375f, x, y + radius * 1.375f, paint)
            paint.pathEffect = null
        }
        ChartMark.SWATCH -> {
            val colour = paint.color
            drawRect(x - radius, y - radius, x + radius, y + radius, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = radius * .18f
            paint.color = ChartPalette.NFPA_BORDER
            drawRect(x - radius, y - radius, x + radius, y + radius, paint)
            paint.color = colour
        }
    }
    paint.style = Paint.Style.FILL
    paint.strokeWidth = width
}

/** A mark as a drawable, for the legend under a chart. */
class ChartMarkDrawable(private val mark: ChartMark, colour: Int, private val sizePx: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }

    override fun getIntrinsicWidth() = sizePx
    override fun getIntrinsicHeight() = sizePx
    override fun draw(canvas: Canvas) =
        canvas.drawMark(mark, bounds.exactCenterX(), bounds.exactCenterY(), bounds.width() * .38f, paint)

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}
