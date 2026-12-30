package com.jlindemann.science.utils

import android.content.Context
import androidx.recyclerview.widget.GridLayoutManager

/** What tablets, unfolded foldables and phones on their side get differently, from the width of the window in dp. */
object WideScreen {

    /** From here the navigation is a rail beside the page. `layout-w600dp/main_navigation.xml` has the same limit. */
    const val RAIL_FROM = 600

    /** Text and settings are hard to follow across a tablet, so a page of them stops here and is centred. */
    const val PAGE_WIDTH = 840

    /** The least a list's column gets: about the width of a phone. */
    private const val COLUMN_WIDTH = 400
    private const val MAX_COLUMNS = 3

    /** The width of Home's table with its row numbers, `fragment_home.xml`: 18 columns of 96, 32 and a margin. */
    private const val TABLE_WIDTH = 1772

    /** Smaller than this the names of the elements can't be read, and the table scrolls sideways instead. */
    private const val MIN_TABLE_SCALE = 0.6f

    /** Windows lower than this are phones on their side. `values-h480dp` has the same limit. */
    private const val LOW_BELOW = 480

    fun isLow(heightDp: Int): Boolean = heightDp < LOW_BELOW

    fun usesRail(widthDp: Int): Boolean = widthDp >= RAIL_FROM

    /** How many columns a list has room for. */
    fun columns(widthDp: Int): Int = (widthDp / COLUMN_WIDTH).coerceIn(1, MAX_COLUMNS)

    /** What is left on each side of a page of [PAGE_WIDTH]. */
    fun pageSide(widthDp: Int): Int = ((widthDp - PAGE_WIDTH) / 2).coerceAtLeast(0)

    /** The size to draw Home's table at for all of it to fit [widthDp], or 1 where that would be too small. */
    fun tableScale(widthDp: Int): Float {
        val scale = widthDp.toFloat() / TABLE_WIDTH
        return if (scale < MIN_TABLE_SCALE) 1f else scale.coerceAtMost(1f)
    }

    /**
     * A list in as many columns as the window has room for.
     *
     * @param fullRow whether the item at a position takes the whole row, as a heading does
     */
    fun listLayout(context: Context, fullRow: (Int) -> Boolean = { false }): GridLayoutManager {
        val columns = columns(context.resources.configuration.screenWidthDp)
        return GridLayoutManager(context, columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int = if (fullRow(position)) columns else 1
            }
        }
    }
}
