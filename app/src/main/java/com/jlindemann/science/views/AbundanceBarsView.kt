package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.graphics.Path
import android.text.TextPaint
import android.text.TextUtils
import com.jlindemann.science.ai.cards.AbundanceProfile
import com.jlindemann.science.ai.cards.Superscripts

/**
 * An element's abundance across the reservoirs the app records, on a log axis.
 *
 * Horizontal bars, each under its own line of text, because the reservoir names are long:
 * "abundance in the solar system" does not fit beside a bar in a chat bubble, and used to be cut
 * off. Logarithmic because the values span roughly ten orders of magnitude.
 *
 * Three things a naive version gets wrong, all handled in the reducer and honoured here: a log bar
 * has **no zero**, so bars start at a floor below the lowest value; a "trace" reading is real
 * information, so it is drawn as a dashed stub instead of vanishing; and the reservoirs are **not
 * all measured in the same unit**, so they are drawn in unit groups, each headed by its unit, rather
 * than as one run of bars that invites a comparison the data does not support.
 */
class AbundanceBarsView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : ChatChartView(context, attrs, defStyleAttr) {

    private var profile: AbundanceProfile? = null

    private val barPaint = fill(palette.primary)
    private val trackPaint = fill(palette.grid).apply { alpha = 45 }
    private val tracePaint = stroke(palette.onSurfaceVariant, 1f, dashed = true)
    private val unitPaint = text(11f)
    private val labelPaint = TextPaint(text(12f, palette.onSurface))
    private val valuePaint = text(12f, align = Paint.Align.RIGHT)
    private val barShape = Path()

    fun setProfile(profile: AbundanceProfile?) {
        this.profile = profile
        contentChanged(profile?.groups?.joinToString { group ->
            group.unitLabel + ": " + group.bars.joinToString { "${it.label} ${it.display}" }
        })
    }

    private val barHeight: Float get() = dp(10f)
    private val rowHeight: Float get() = lineHeight(labelPaint) + dp(3f) + barHeight + dp(9f)
    private val headerHeight: Float get() = lineHeight(unitPaint) + dp(6f)

    override fun contentHeight(width: Float): Float = profile?.let {
        it.bars.size * rowHeight + it.groups.size * headerHeight + (it.groups.size - 1) * dp(GROUP_GAP_DP)
    } ?: 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val data = profile ?: return
        if (data.bars.isEmpty() || width == 0 || height == 0) return

        val span = (data.maxLog - data.floorLog).takeIf { it > 0 } ?: 1.0
        var y = 0f
        for ((groupIndex, group) in data.groups.withIndex()) {
            if (groupIndex > 0) y += dp(GROUP_GAP_DP)
            // The unit heads its own bars rather than being repeated on each one.
            canvas.drawText(Superscripts.raise(group.unitLabel), 0f, y - unitPaint.ascent(), unitPaint)
            y += headerHeight

            for (bar in group.bars) {
                val baseline = y - labelPaint.ascent()
                val value = Superscripts.raise(bar.display)
                canvas.drawText(value, width.toFloat(), baseline, valuePaint)
                val room = width - valuePaint.measureText(value) - dp(10f)
                canvas.drawText(
                    TextUtils.ellipsize(bar.label, labelPaint, room, TextUtils.TruncateAt.END).toString(), 0f, baseline, labelPaint
                )

                val top = y + lineHeight(labelPaint) + dp(3f)
                val log = bar.logMgPerKg
                if (log == null) {
                    // Present but unquantified. A short dashed stub, distinct from a real bar.
                    val inset = tracePaint.strokeWidth / 2
                    canvas.drawRect(inset, top + inset, dp(16f), top + barHeight - inset, tracePaint)
                } else {
                    drawBar(canvas, width.toFloat(), top, trackPaint)
                    drawBar(canvas, (width * ((log - data.floorLog) / span)).toFloat().coerceAtLeast(dp(2f)), top, barPaint)
                }
                y += rowHeight
            }
        }
    }

    /** Square where it starts, round where the value is. */
    private fun drawBar(canvas: Canvas, end: Float, top: Float, paint: Paint) {
        val r = dp(4f).coerceAtMost(end / 2)
        barShape.reset()
        barShape.addRoundRect(0f, top, end, top + barHeight, floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f), Path.Direction.CW)
        canvas.drawPath(barShape, paint)
    }

    private companion object {
        const val GROUP_GAP_DP = 6f
    }
}
