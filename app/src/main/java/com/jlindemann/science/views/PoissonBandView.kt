package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import com.jlindemann.science.ai.cards.ChartNumbers
import com.jlindemann.science.ai.cards.ChartTicks
import com.jlindemann.science.ai.cards.PoissonBand
import com.jlindemann.science.ai.cards.PoissonBandReducer

/**
 * An element's Poisson ratio against the materials the app already tabulates.
 *
 * "0.29" on its own tells almost nobody anything. Placed against rock and soil, with the
 * incompressible limit at 0.5 marked, it becomes a statement about how the material behaves — which
 * is the entire reason this card is a band and not a number.
 */
class PoissonBandView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var band: PoissonBand? = null

    private val elementPaint = fill(palette.primary)
    private val spanPaint = fill(palette.reference)
    private val limitPaint = stroke(palette.onSurfaceVariant, 1.2f, dashed = true)
    private val gridPaint = stroke(palette.grid, .75f)
    private val namePaint = text(12f, palette.onSurface, bold = true)
    private val labelPaint = text(12f)
    private val axisPaint = text(align = Paint.Align.CENTER)

    fun setBand(band: PoissonBand?) {
        this.band = band
        contentChanged(band?.let { b ->
            (listOf("${b.symbol} ${b.elementDisplay}") + b.references.map { "${it.label} ${it.low}–${it.high}" }).joinToString()
        })
    }

    private val rowHeight: Float get() = maxOf(dp(28f), lineHeight(labelPaint) + dp(8f))

    override fun contentHeight(width: Float): Float =
        band?.let { rowHeight * (it.references.size + 1) + dp(6f) + lineHeight(axisPaint) } ?: 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = band ?: return
        if (width == 0 || height == 0) return

        val name = "${data.symbol} ${data.elementDisplay}"
        val labels = maxOf(namePaint.measureText(name), data.references.maxOfOrNull { labelPaint.measureText(it.label) } ?: 0f)
        val left = labels.coerceAtMost(width * .45f) + dp(10f)
        val right = width - dp(8f)
        val span = (data.axisMax - data.axisMin).takeIf { it > 0 } ?: 1.0
        fun x(value: Double): Float = (left + (right - left) * ((value - data.axisMin) / span)).toFloat()

        val bottom = rowHeight * (data.references.size + 1)
        for (tick in ChartTicks.linear(data.axisMin, data.axisMax)) {
            canvas.drawLine(x(tick), 0f, x(tick), bottom, gridPaint)
            canvas.drawText(ChartNumbers.format(tick), x(tick), bottom + dp(6f) - axisPaint.ascent(), axisPaint)
        }
        // The thermodynamic ceiling for an isotropic material — the annotation is the payoff.
        val limit = x(PoissonBandReducer.INCOMPRESSIBLE_LIMIT)
        canvas.drawLine(limit, 0f, limit, bottom, limitPaint)

        val half = dp(6f)
        val corner = dp(4f)
        fun bar(low: Double, high: Double, middle: Float, paint: Paint) =
            canvas.drawRoundRect(x(low), middle - half, x(high), middle + half, corner, corner, paint)

        canvas.drawText(name, 0f, rowHeight / 2 + centred(namePaint), namePaint)
        if (data.elementHigh > data.elementLow) bar(data.elementLow, data.elementHigh, rowHeight / 2, elementPaint)
        else canvas.drawCircle(x(data.elementLow), rowHeight / 2, dp(5.5f), elementPaint)

        for ((index, reference) in data.references.withIndex()) {
            val middle = rowHeight * (index + 1.5f)
            canvas.drawText(reference.label, 0f, middle + centred(labelPaint), labelPaint)
            bar(reference.low, reference.high, middle, spanPaint)
        }
    }
}
