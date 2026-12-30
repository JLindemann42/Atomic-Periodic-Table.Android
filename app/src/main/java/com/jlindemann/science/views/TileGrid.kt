package com.jlindemann.science.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.view.children
import com.jlindemann.science.R
import kotlin.math.max
import kotlin.math.min

/**
 * Children in equal columns that fill the width, as many as [columns] gives that width, each row as high as
 * its highest child. The widths columns are added at are those of the website and the Windows app (their Learn
 * pages), so that all three lay out alike. A child that is gone takes no place.
 */
class TileGrid @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    /** How many columns there are at a width, in dp. In the order of `tileColumns` in attrs.xml. */
    enum class Columns(val at: (Float) -> Int) {
        /** Guides and articles as covers. */
        COVERS({ if (it >= 1440) 5 else if (it >= 1120) 4 else if (it >= 640) 3 else 2 }),

        /** The band on All: five subjects, the first of them two wide. */
        TILES({ if (it >= 960) 6 else if (it >= 640) 3 else 2 }),

        /** Two cards beside each other where there is room for both. */
        PAIR({ if (it >= 960) 2 else 1 }),

        /** The rows of a list, side by side when each gets at least 380. */
        ROWS({ max(1, ((it + 8) / 388).toInt()) }),

        /** The band with every subject and Everything, the first of them two wide. */
        EVERY_TILE({ if (it >= 640) 4 else 2 })
    }

    var columns: Columns = Columns.COVERS
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /** A shelf: only its first row, or its first two where there are two columns. The rest gets no size. */
    var shelf: Boolean = false
        set(value) {
            field = value
            requestLayout()
        }

    /** Whether every child gets the height of its row. */
    var stretch: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    /** Whether each row starts at the end, so that what comes first in one column is on the right of two. */
    private val fromEnd: Boolean

    /** Whether the first child takes the place of two, where there is more than one column. */
    private val wideFirst: Boolean
    private val columnGap: Int
    private val rowGap: Int

    /** From the last measuring: the columns, the width of one, and the height of each row. */
    private var count = 1
    private var cell = 0
    private val rowHeights = ArrayList<Int>()

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.TileGrid)
        columns = Columns.values()[a.getInt(R.styleable.TileGrid_tileColumns, 0)]
        shelf = a.getBoolean(R.styleable.TileGrid_tileShelf, false)
        fromEnd = a.getBoolean(R.styleable.TileGrid_tileFromEnd, false)
        wideFirst = a.getBoolean(R.styleable.TileGrid_tileWideFirst, false)
        columnGap = a.getDimensionPixelSize(R.styleable.TileGrid_tileColumnGap, 0)
        rowGap = a.getDimensionPixelSize(R.styleable.TileGrid_tileRowGap, 0)
        a.recycle()
    }

    private fun tiles(): List<View> = children.filter { it.visibility != GONE }.toList()

    private fun shown(tiles: List<View>): Int =
        if (shelf) min(tiles.size, if (count == 2) 4 else count) else tiles.size

    /** A child in its row: the column it starts in and how many it takes. */
    private class Slot(val tile: View, val column: Int, val span: Int)

    private fun rows(tiles: List<View>): List<List<Slot>> {
        val rows = ArrayList<MutableList<Slot>>()
        var column = count
        tiles.forEachIndexed { index, tile ->
            val span = if (wideFirst && index == 0) min(2, count) else 1
            if (column + span > count) {
                rows.add(ArrayList())
                column = 0
            }
            rows.last().add(Slot(tile, column, span))
            column += span
        }
        return rows
    }

    private fun widthOf(slot: Slot): Int = slot.span * cell + (slot.span - 1) * columnGap

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val inner = max(0, width - paddingLeft - paddingRight)
        count = max(1, columns.at(inner / resources.displayMetrics.density))
        cell = max(0, (inner - (count - 1) * columnGap) / count)

        val tiles = tiles()
        val shown = shown(tiles)
        val anyHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        rowHeights.clear()
        for (row in rows(tiles.take(shown))) {
            row.forEach { it.tile.measure(MeasureSpec.makeMeasureSpec(widthOf(it), MeasureSpec.EXACTLY), anyHeight) }
            val height = row.maxOf { it.tile.measuredHeight }
            if (stretch) {
                val rowHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
                row.filter { it.tile.measuredHeight != height }
                    .forEach { it.tile.measure(MeasureSpec.makeMeasureSpec(widthOf(it), MeasureSpec.EXACTLY), rowHeight) }
            }
            rowHeights.add(height)
        }
        // Without a size they are out of reach of the focus and of a screen reader too, and load no image.
        val nothing = MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY)
        tiles.drop(shown).forEach { it.measure(nothing, nothing) }

        val height = paddingTop + paddingBottom + rowHeights.sum() + max(0, rowHeights.size - 1) * rowGap
        setMeasuredDimension(width, resolveSize(max(height, suggestedMinimumHeight), heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rightToLeft = layoutDirection == View.LAYOUT_DIRECTION_RTL
        val tiles = tiles()
        val shown = shown(tiles)
        var top = paddingTop
        rows(tiles.take(shown)).forEachIndexed { row, inRow ->
            for (slot in inRow) {
                val offset = (if (fromEnd) count - slot.column - slot.span else slot.column) * (cell + columnGap)
                val left = if (rightToLeft) width - paddingRight - offset - widthOf(slot) else paddingLeft + offset
                slot.tile.layout(left, top, left + widthOf(slot), top + slot.tile.measuredHeight)
            }
            top += rowHeights[row] + rowGap
        }
        tiles.drop(shown).forEach { it.layout(0, 0, 0, 0) }
    }

    override fun generateDefaultLayoutParams(): LayoutParams =
        LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

    override fun shouldDelayChildPressedState(): Boolean = false
}

/** As wide as it may be and 4:3, the shape the homepage's header images have, cut to the shape of its background. */
class CoverFrame @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {

    init {
        clipToOutline = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = MeasureSpec.getSize(widthMeasureSpec) * 3 / 4
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
    }
}
