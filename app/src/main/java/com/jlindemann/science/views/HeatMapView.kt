package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.jlindemann.science.ai.cards.ChartNumbers
import com.jlindemann.science.ai.cards.HeatCell
import com.jlindemann.science.ai.cards.HeatMap

/**
 * One field over the whole table, as a mini periodic table shaded by value (roadmap 2.3).
 *
 * Every placement and every shade arrives from `HeatMapReducer`: where an element sits, and its value
 * as a share of the field's span on whichever scale the reducer chose. An element with no value is
 * an outline, so a gap in the data never reads as the lowest value.
 */
class HeatMapView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var map: HeatMap? = null

    private val fillPaint = fill(palette.primary)
    private val emptyPaint = stroke(palette.grid, .75f)
    private val pickedPaint = stroke(palette.onSurface, 2f)
    private val scalePaint = fill(palette.primary)
    private val lowPaint = text(12f)

    fun setMap(map: HeatMap?) {
        this.map = map
        contentChanged(map?.let { "${ChartNumbers.format(it.min)} – ${ChartNumbers.format(it.max)}" })
    }

    // Eighteen columns; seven periods, a half-row gap, and the two f-block rows.
    private fun gridHeight(width: Float) = width / COLUMNS * (ROWS + GAP)

    override fun contentHeight(width: Float): Float =
        if (map == null) 0f else readingHeight + gridHeight(width) + dp(10f) + lineHeight(lowPaint)

    private fun left(cell: HeatCell) = (cell.column - 1) * width / COLUMNS
    private fun top(cell: HeatCell) = readingHeight + (cell.row - 1 + if (cell.row > 7) GAP else 0f) * width / COLUMNS

    override fun nearest(x: Float, y: Float): Int? {
        val side = width / COLUMNS
        return map?.cells?.indexOfFirst { x >= left(it) && x < left(it) + side && y >= top(it) && y < top(it) + side }
            ?.takeIf { it >= 0 }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = map ?: return
        if (width == 0 || height == 0) return

        val side = width / COLUMNS
        val inset = dp(1f)
        val corner = dp(2.5f)
        fun box(cell: HeatCell, paint: Paint) = canvas.drawRoundRect(
            left(cell) + inset, top(cell) + inset, left(cell) + side - inset, top(cell) + side - inset, corner, corner, paint
        )
        for (cell in data.cells) {
            val fraction = cell.fraction
            if (fraction == null) box(cell, emptyPaint)
            else box(cell, fillPaint.apply { color = shade(fraction) })
        }
        val at = picked?.let(data.cells::getOrNull)
        if (at != null) box(at, pickedPaint)

        // The scale: the values that the faintest and the fullest shade stand for.
        val baseline = height - lowPaint.descent()
        val low = ChartNumbers.format(data.min)
        canvas.drawText(low, 0f, baseline, lowPaint)
        val from = lowPaint.measureText(low) + dp(8f)
        val to = from + dp(96f)
        val middle = baseline - centred(lowPaint)
        scalePaint.shader = LinearGradient(from, 0f, to, 0f, shade(0.0), shade(1.0), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(from, middle - dp(4f), to, middle + dp(4f), dp(4f), dp(4f), scalePaint)
        canvas.drawText(ChartNumbers.format(data.max), to + dp(8f), baseline, lowPaint)

        drawReading(canvas, at?.let { "${it.symbol}: ${it.value?.let(ChartNumbers::format) ?: "---"}" })
    }

    /** A shade from the faint end of the primary colour to the full one. */
    private fun shade(fraction: Double): Int = ColorUtils.setAlphaComponent(
        palette.primary, (MIN_ALPHA + (255 - MIN_ALPHA) * fraction).toInt().coerceIn(0, 255)
    )

    private companion object {
        const val COLUMNS = 18f
        const val ROWS = 9
        const val GAP = 0.5f
        const val MIN_ALPHA = 40
    }
}
