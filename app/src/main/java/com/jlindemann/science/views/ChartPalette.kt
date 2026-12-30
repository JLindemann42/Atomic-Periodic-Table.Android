package com.jlindemann.science.views

import android.content.Context
import android.graphics.Color
import android.util.TypedValue
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.jlindemann.science.R
import com.jlindemann.science.ai.cards.DecayMark

/**
 * Theme colours a chart needs, resolved once.
 *
 * `ElectronShellView` reads `typedValue.data` directly, which only works because this app happens to
 * define its theme attributes as literal hex. That is fragile rather than wrong: the moment an
 * attribute points at an `@color` resource instead, the literal read yields a resource id used as a
 * colour. [color] handles both forms.
 */
data class ChartPalette(
    val primary: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outline: Int
) {
    /** Whether the theme is dark, read off its text colour: the app has themes of its own. */
    private val isDark = ColorUtils.calculateLuminance(onSurface) > 0.5

    /** Lines that should stay behind the data. */
    val grid: Int = ColorUtils.setAlphaComponent(outline, 90)

    /** What the element is compared with: a range or a limit that is not the element's own. */
    val reference: Int = ColorUtils.setAlphaComponent(onSurfaceVariant, 110)

    /**
     * The colour for a kind of decay, so a legend and its markers cannot disagree. The same four as
     * on iOS, checked for colour blindness against the card in light and in dark; the rarer kinds
     * share a grey, and every kind has a shape of its own besides.
     */
    fun forDecay(mark: DecayMark): Int = when (mark) {
        DecayMark.STABLE -> if (isDark) 0xFF00A888.toInt() else 0xFF00B894.toInt()
        DecayMark.ALPHA -> if (isDark) 0xFFE0484A.toInt() else 0xFFEC4647.toInt()
        DecayMark.BETA_MINUS -> if (isDark) 0xFF338CED.toInt() else 0xFF257DE0.toInt()
        DecayMark.BETA_PLUS -> if (isDark) 0xFFD28E05.toInt() else 0xFFF2A600.toInt()
        DecayMark.OTHER -> onSurfaceVariant
    }

    companion object {
        /** The fixed colours of an NFPA 704 diamond, which mean the same on every theme. */
        const val NFPA_FIRE = 0xFFE5473C.toInt()
        const val NFPA_HEALTH = 0xFF3F78D8.toInt()
        const val NFPA_REACTIVITY = 0xFFF2C12E.toInt()
        const val NFPA_SPECIAL = 0xFFFFFFFF.toInt()
        const val NFPA_BORDER = 0xFF3C3C3C.toInt()

        fun from(context: Context): ChartPalette = ChartPalette(
            primary = color(context, androidx.appcompat.R.attr.colorPrimary, Color.parseColor("#3F51B5")),
            onSurface = color(context, R.attr.colorOnSurface, Color.DKGRAY),
            onSurfaceVariant = color(context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY),
            outline = color(context, R.attr.colorOutline, Color.GRAY)
        )

        /** Resolves an attribute whether it holds a literal colour or points at a colour resource. */
        private fun color(context: Context, attr: Int, fallback: Int): Int {
            val value = TypedValue()
            if (!context.theme.resolveAttribute(attr, value, true)) return fallback
            return if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT &&
                value.type <= TypedValue.TYPE_LAST_COLOR_INT
            ) {
                value.data
            } else {
                runCatching { ContextCompat.getColor(context, value.resourceId) }.getOrDefault(fallback)
            }
        }
    }
}
