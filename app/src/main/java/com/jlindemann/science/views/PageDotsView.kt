package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R
import kotlin.math.abs

/** A dot for each page of a [ViewPager2]. The current page's is stretched, and follows the finger from page to page. */
class PageDotsView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val dotSize = 8 * density
    private val currentWidth = 24 * density
    private val gap = 8 * density

    private val currentColor = MaterialColors.getColor(this, R.attr.colorPrimary)
    private val dotColor = MaterialColors.getColor(this, R.attr.colorOutlineVariant)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var count = 0
    /** The page shown, with a fraction while it is dragged. */
    private var position = 0f

    /** The pager must have its adapter, and keep the number of pages. */
    fun attachTo(pager: ViewPager2) {
        count = pager.adapter?.itemCount ?: 0
        position = pager.currentItem.toFloat()
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrolled(page: Int, offset: Float, offsetPixels: Int) {
                position = page + offset
                invalidate()
            }
        })
        requestLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // As much as one dot grows the other shrinks, so the width stays the same.
        val width = if (count == 0) 0f else currentWidth + (count - 1) * (dotSize + gap)
        setMeasuredDimension(
            resolveSize(width.toInt() + paddingLeft + paddingRight, widthMeasureSpec),
            resolveSize(dotSize.toInt() + paddingTop + paddingBottom, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val top = paddingTop.toFloat()
        var x = paddingLeft.toFloat()
        for (place in 0 until count) {
            val page = if (rtl) count - 1 - place else place
            val share = (1 - abs(page - position)).coerceIn(0f, 1f)
            val width = dotSize + (currentWidth - dotSize) * share
            paint.color = ColorUtils.blendARGB(dotColor, currentColor, share)
            canvas.drawRoundRect(x, top, x + width, top + dotSize, dotSize / 2, dotSize / 2, paint)
            x += width + gap
        }
    }
}
