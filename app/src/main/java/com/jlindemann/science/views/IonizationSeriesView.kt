package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import com.jlindemann.science.ai.cards.ChartNumbers
import com.jlindemann.science.ai.cards.ChartScale
import com.jlindemann.science.ai.cards.ChartTicks
import com.jlindemann.science.ai.cards.IonizationSeries
import kotlin.math.abs
import kotlin.math.log10

/**
 * Successive ionization energies, with the shell closures marked.
 *
 * Contains no branch that depends on what the data *means*: whether a step is a shell closure and
 * whether the axis should be logarithmic are both decided by `IonizationSeriesReducer` and arrive
 * as fields. That rule is what makes it acceptable that this drawing has no test — if a condition
 * like `if (step.isClosure)` ever needs computing here, it belongs in the reducer instead.
 */
class IonizationSeriesView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var series: IonizationSeries? = null

    private val linePaint = stroke(palette.primary, 2f)
    private val dotPaint = fill(palette.primary)
    private val closurePaint = stroke(palette.onSurfaceVariant, 1.2f, dashed = true)
    private val gridPaint = stroke(palette.grid, .75f)
    private val labelPaint = text(align = Paint.Align.RIGHT)
    private val orderPaint = text(align = Paint.Align.CENTER)

    /** Where the steps are drawn, kept from the last draw for reading them by touch. */
    private var left = 0f

    fun setSeries(series: IonizationSeries?) {
        this.series = series
        contentChanged(series?.steps?.joinToString { "${it.order}: ${it.display}" })
    }

    override fun contentHeight(width: Float): Float =
        if (series == null) 0f else readingHeight + dp(PLOT_DP) + dp(6f) + lineHeight(orderPaint)

    private fun x(index: Int, count: Int): Float {
        val inset = dp(8f)
        return left + inset + (width - left - inset * 2) * index / (count - 1).coerceAtLeast(1)
    }

    override fun nearest(x: Float, y: Float): Int? =
        series?.steps?.let { steps -> steps.indices.minByOrNull { abs(x(it, steps.size) - x) } }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = series ?: return
        val steps = data.steps
        if (steps.isEmpty() || width == 0 || height == 0) return

        val log = data.suggestedScale == ChartScale.LOG10
        fun scaled(value: Double) = if (log) log10(value) else value
        val values = steps.map { scaled(it.electronVolts) }
        val room = ((values.max() - values.min()).takeIf { it > 0 } ?: 1.0) * .08
        val low = values.min() - room
        val high = values.max() + room
        val top = readingHeight
        val bottom = top + dp(PLOT_DP)
        fun y(value: Double): Float = (bottom - (bottom - top) * ((value - low) / (high - low))).toFloat()

        val lowest = steps.minOf { it.electronVolts }
        val highest = steps.maxOf { it.electronVolts }
        val ticks = (if (log) ChartTicks.log(lowest, highest) else ChartTicks.linear(lowest, highest))
            .map { scaled(it) to ChartNumbers.format(it) }
        left = ticks.maxOf { labelPaint.measureText(it.second) } + dp(6f)

        canvas.drawText("eV", left - dp(6f), top - dp(4f), labelPaint)
        for ((at, label) in ticks) {
            canvas.drawLine(left, y(at), width.toFloat(), y(at), gridPaint)
            canvas.drawText(label, left - dp(6f), y(at) + centred(labelPaint), labelPaint)
        }

        // A dashed rule where a closed shell is being broken into, behind the series.
        for ((index, step) in steps.withIndex()) {
            if (step.order in data.shellClosureAfter && index < steps.size - 1) {
                val middle = (x(index, steps.size) + x(index + 1, steps.size)) / 2f
                canvas.drawLine(middle, top, middle, bottom, closurePaint)
            }
        }

        for (index in 0 until steps.size - 1) {
            canvas.drawLine(
                x(index, steps.size), y(values[index]), x(index + 1, steps.size), y(values[index + 1]), linePaint
            )
        }
        val radius = dp(if (steps.size > MANY) 2f else 3.5f)
        for (index in steps.indices) {
            canvas.drawCircle(x(index, steps.size), y(values[index]), if (index == picked) dp(6f) else radius, dotPaint)
        }

        val orders = ChartTicks.whole(steps.first().order, steps.last().order, 6).toSet()
        for ((index, step) in steps.withIndex()) {
            if (step.order in orders) {
                canvas.drawText(step.order.toString(), x(index, steps.size), bottom + dp(6f) - orderPaint.ascent(), orderPaint)
            }
        }
        drawReading(canvas, picked?.let(steps::getOrNull)?.let { "${it.order}: ${it.display}" })
    }

    private companion object {
        const val PLOT_DP = 150f

        /** Beyond this many steps full-sized dots run together. */
        const val MANY = 20
    }
}
