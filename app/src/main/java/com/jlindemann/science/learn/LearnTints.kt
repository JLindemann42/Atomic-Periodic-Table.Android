package com.jlindemann.science.learn

import android.view.View
import androidx.annotation.ColorInt
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R

/**
 * The homepage's colours on the Learn pages, each mixed into the theme's surface as the website mixes them
 * (styles.css), so that they follow the app's own light and dark themes.
 */
object LearnTints {

    private const val MINT = 0xFF7FE0C0.toInt()
    private const val BLUE = 0xFF86B8F0.toInt()
    private const val RED = 0xFFEA9184.toInt()
    private const val GREEN = 0xFF74DC9C.toInt()
    private const val CYAN = 0xFF5AC8F5.toInt()
    private const val VIOLET = 0xFFA3A8EE.toInt()
    private const val PEACH = 0xFFF4A58A.toInt()

    private const val SHARE = 0.32f
    private const val NEWS_SHARE = 0.38f

    /** Behind the tiles of the subjects. */
    @ColorInt
    fun band(view: View): Int = mix(view, MINT, SHARE)

    /** Behind the newest articles, and an article's cover without an image. */
    @ColorInt
    fun news(view: View): Int = mix(view, PEACH, NEWS_SHARE)

    /** The header of a guide, in its subject's colour, or of an article. */
    @ColorInt
    fun header(view: View, entry: LearnEntry): Int = mix(
        view,
        when {
            !entry.isGuide -> VIOLET
            entry.subject == "mathematics" -> BLUE
            entry.subject == "physics" -> RED
            entry.subject == "biology" -> GREEN
            entry.subject == "water" -> CYAN
            else -> MINT
        },
        SHARE
    )

    private fun mix(view: View, @ColorInt hue: Int, share: Float): Int =
        ColorUtils.blendARGB(MaterialColors.getColor(view, R.attr.colorSurface), hue, share)
}
