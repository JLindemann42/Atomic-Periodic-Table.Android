package com.jlindemann.science.views

import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

/** One line of a chart's legend: a sign and what it stands for, or a remark without a sign. */
data class LegendItem(val text: CharSequence, val mark: ChartMark? = null, val colour: Int = 0)

/**
 * The legend under a chart. Text views rather than part of the drawing, so that it wraps, follows
 * the font size and is read out.
 */
object ChartLegend {

    fun show(container: ViewGroup, items: List<LegendItem>) {
        container.removeAllViews()
        container.visibility = if (items.isEmpty()) ViewGroup.GONE else ViewGroup.VISIBLE
        val palette = ChartPalette.from(container.context)
        val density = container.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).roundToInt()
        for (item in items) {
            container.addView(TextView(container.context).apply {
                text = item.text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(palette.onSurfaceVariant)
                compoundDrawablePadding = dp(6)
                item.mark?.let {
                    setCompoundDrawablesRelativeWithIntrinsicBounds(ChartMarkDrawable(it, item.colour, dp(12)), null, null, null)
                }
                if (container is LinearLayout) setPadding(0, dp(3), 0, dp(3))
            })
        }
    }
}
