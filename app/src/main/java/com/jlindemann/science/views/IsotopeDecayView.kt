package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import com.jlindemann.science.ai.cards.ChartTicks
import com.jlindemann.science.ai.cards.DecadeLabels
import com.jlindemann.science.ai.cards.DecayMark
import com.jlindemann.science.ai.cards.IsotopePoint
import com.jlindemann.science.ai.cards.IsotopeSeries
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Half-life against mass number, with a colour and a shape for each kind of decay.
 *
 * The valley of stability shows as a peak: the stable isotopes sit at the top and half-lives fall
 * away on both sides. `decay_type` is in the shipped JSON and read by nothing else in the app, so
 * this chart shows data the app has always carried and never displayed.
 *
 * The one thing that must not be got wrong: a stable isotope has **no** finite half-life. It is
 * drawn on a line of its own above the plot, marked ∞, rather than at the top of the axis, because
 * placing it on the axis would assert a number the data does not contain. An isotope that decays but
 * has no recorded half-life is left out for the same reason: on that line it would read as stable.
 */
class IsotopeDecayView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var series: IsotopeSeries? = null
    private var points: List<IsotopePoint> = emptyList()

    /** Where each point was drawn, for reading them by touch. */
    private var spots: List<Pair<Float, Float>> = emptyList()

    private val gridPaint = stroke(palette.grid, .75f)
    private val markPaint = fill(palette.primary)
    private val labelPaint = text(align = Paint.Align.RIGHT)
    private val massPaint = text(align = Paint.Align.CENTER)

    fun setSeries(series: IsotopeSeries?) {
        this.series = series
        points = series?.points.orEmpty().filter { it.stable || it.logSeconds != null }
        spots = emptyList()
        contentChanged(points.joinToString { "${it.name}: ${it.halfLifeDisplay}" }.ifEmpty { null })
    }

    private val hasStable: Boolean get() = points.any { it.stable }

    override fun contentHeight(width: Float): Float =
        if (series == null) 0f
        else readingHeight + (if (hasStable) dp(STABLE_DP) else 0f) + dp(PLOT_DP) + dp(6f) + lineHeight(massPaint)

    override fun nearest(x: Float, y: Float): Int? =
        spots.indices.minByOrNull { hypot(spots[it].first - x, spots[it].second - y) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = series ?: return
        if (points.isEmpty() || width == 0 || height == 0) return

        val forever = readingHeight + dp(8f)
        val top = readingHeight + if (hasStable) dp(STABLE_DP) else 0f
        val bottom = top + dp(PLOT_DP)

        val low = floor(data.minLogSeconds)
        val high = ceil(data.maxLogSeconds).coerceAtLeast(low + 1)
        val room = (high - low) * .04
        fun y(log: Double): Float =
            (bottom - (bottom - top) * ((log - low + room) / (high - low + room * 2))).toFloat()

        // Half-lives run over dozens of powers of ten, so only some are lines.
        val step = ceil((high - low) / DECADE_LINES).toInt().coerceAtLeast(1)
        val ticks = (low.toInt()..high.toInt() step step).map { y(it.toDouble()) to timeLabel(it) }
        val left = ticks.maxOf { labelPaint.measureText(it.second) } + dp(6f)
        for ((at, label) in ticks) {
            canvas.drawLine(left, at, width.toFloat(), at, gridPaint)
            canvas.drawText(label, left - dp(6f), at + centred(labelPaint), labelPaint)
        }
        if (hasStable) {
            canvas.drawLine(left, forever, width.toFloat(), forever, gridPaint)
            canvas.drawText("∞", left - dp(6f), forever + centred(labelPaint), labelPaint)
        }

        val lightest = data.points.minOf { it.massNumber }
        val heaviest = data.points.maxOf { it.massNumber }
        val inset = dp(8f)
        fun x(mass: Int): Float =
            left + inset + (width - left - inset * 2) * (mass - lightest) / (heaviest - lightest).coerceAtLeast(1)

        for (mass in ChartTicks.whole(lightest, heaviest)) {
            canvas.drawText(mass.toString(), x(mass), bottom + dp(6f) - massPaint.ascent(), massPaint)
        }

        val radius = dp(if (points.size > MANY) 3f else 4f)
        spots = points.map { x(it.massNumber) to if (it.stable) forever else y(it.logSeconds ?: low) }
        for ((index, point) in points.withIndex()) {
            val kind = DecayMark.of(point.decayGroup)
            markPaint.color = palette.forDecay(kind)
            val (markX, markY) = spots[index]
            canvas.drawMark(kind.shape, markX, markY, if (index == picked) radius * 1.7f else radius, markPaint)
        }
        drawReading(canvas, picked?.let(points::getOrNull)?.let { "${it.name}: ${it.halfLifeDisplay}" })
    }

    /** "3 y", or a power of ten where the units run out. */
    private fun timeLabel(decade: Int): String =
        if (decade < -15) "${DecadeLabels.sciLabel(decade)} s" else DecadeLabels.timeLabel(decade)

    private companion object {
        const val PLOT_DP = 160f

        /** The room above the plot for the stable isotopes' own line. */
        const val STABLE_DP = 24f
        const val DECADE_LINES = 6.0

        /** Beyond this many isotopes the marks are drawn smaller. */
        const val MANY = 24
    }
}

/** A shape for each kind of decay, so that they differ in more than colour. */
val DecayMark.shape: ChartMark
    get() = when (this) {
        DecayMark.STABLE -> ChartMark.CIRCLE
        DecayMark.ALPHA -> ChartMark.SQUARE
        DecayMark.BETA_MINUS -> ChartMark.TRIANGLE
        DecayMark.BETA_PLUS -> ChartMark.DIAMOND
        DecayMark.OTHER -> ChartMark.CROSS
    }
