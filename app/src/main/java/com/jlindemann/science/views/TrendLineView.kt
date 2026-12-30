package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.graphics.RectF
import com.jlindemann.science.ai.cards.ChartNumbers
import com.jlindemann.science.ai.cards.ChartScale
import com.jlindemann.science.ai.cards.TrendSeries
import kotlin.math.abs
import kotlin.math.log10

/**
 * One field across a period, group or series, as a line in atomic-number order (roadmap 2.3).
 *
 * Like the other card views it decides nothing about the data: the points, their order and whether
 * the axis is logarithmic all arrive from `TrendSeriesReducer`. It draws the line, a symbol under
 * each point, and the values at the ends and the extremes; the others are read by touch.
 */
class TrendLineView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var series: TrendSeries? = null

    private val linePaint = stroke(palette.primary, 2f)
    private val dotPaint = fill(palette.primary)
    private val axisPaint = stroke(palette.grid, 1f)
    private val symbolPaint = text(align = Paint.Align.CENTER)
    private val pickedPaint = text(colour = palette.primary, align = Paint.Align.CENTER, bold = true)
    private val valuePaint = text(colour = palette.onSurface, align = Paint.Align.CENTER)

    fun setSeries(series: TrendSeries?) {
        this.series = series
        contentChanged(series?.points?.joinToString { "${it.symbol}: ${ChartNumbers.format(it.value)}" })
    }

    override fun contentHeight(width: Float): Float =
        if (series == null) 0f else readingHeight + dp(PLOT_DP) + dp(6f) + lineHeight(symbolPaint)

    private fun x(index: Int, count: Int): Float {
        val inset = dp(14f)
        return if (count == 1) width / 2f else inset + (width - inset * 2) * index / (count - 1)
    }

    override fun nearest(x: Float, y: Float): Int? =
        series?.points?.let { points -> points.indices.minByOrNull { abs(x(it, points.size) - x) } }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = series ?: return
        val points = data.points
        if (points.isEmpty() || width == 0 || height == 0) return

        val log = data.suggestedScale == ChartScale.LOG10
        val values = points.map { if (log) log10(it.value.coerceAtLeast(1e-30)) else it.value }
        val lowest = values.min()
        val highest = values.max()
        val span = (highest - lowest).takeIf { it > 0 } ?: 1.0
        val bottom = readingHeight + dp(PLOT_DP)
        // Room inside the plot for a value above the highest point and one below the lowest.
        val label = lineHeight(valuePaint) + dp(8f)
        val top = readingHeight + label
        fun y(value: Double): Float = (bottom - label - (bottom - label - top) * ((value - lowest) / span)).toFloat()

        canvas.drawLine(0f, bottom, width.toFloat(), bottom, axisPaint)
        for (index in 0 until points.size - 1) {
            canvas.drawLine(
                x(index, points.size), y(values[index]), x(index + 1, points.size), y(values[index + 1]), linePaint
            )
        }
        for (index in points.indices) {
            canvas.drawCircle(x(index, points.size), y(values[index]), dp(if (index == picked) 6f else 3.5f), dotPaint)
        }

        // A symbol under every point while they fit; past that, every other one, so a long series
        // such as the lanthanides stays legible on a phone.
        val stride = if (points.size > MAX_LABELLED) 2 else 1
        for ((index, point) in points.withIndex()) {
            if (index % stride == 0 || index == picked) {
                canvas.drawText(
                    point.symbol, x(index, points.size), bottom + dp(6f) - symbolPaint.ascent(),
                    if (index == picked) pickedPaint else symbolPaint
                )
            }
        }

        // The values worth reading off: the highest and the lowest, then the two ends where there is
        // room beside those.
        val drawn = ArrayList<RectF>()
        for (index in linkedSetOf(values.indexOf(highest), values.indexOf(lowest), 0, points.size - 1)) {
            val text = ChartNumbers.format(points[index].value)
            val half = valuePaint.measureText(text) / 2
            val middle = x(index, points.size).coerceIn(half, width - half)
            val below = values[index] == lowest && highest > lowest
            val baseline = if (below) y(values[index]) + dp(7f) - valuePaint.ascent()
            else y(values[index]) - dp(7f) - valuePaint.descent()
            val box = RectF(middle - half - dp(3f), baseline + valuePaint.ascent(), middle + half + dp(3f), baseline + valuePaint.descent())
            if (drawn.any { RectF.intersects(it, box) }) continue
            drawn += box
            canvas.drawText(text, middle, baseline, valuePaint)
        }
        drawReading(canvas, picked?.let(points::getOrNull)?.let { "${it.symbol}: ${ChartNumbers.format(it.value)}" })
    }

    private companion object {
        const val PLOT_DP = 160f

        /** Beyond this many points a symbol under each one runs together. */
        const val MAX_LABELLED = 12
    }
}
