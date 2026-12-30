package com.jlindemann.science.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.ceil

/**
 * What the chat's charts share: sizes in dp and sp, a height that follows the content, and a value
 * that is read off by touching the chart.
 *
 * Sizes were once raw pixels, so on a dense screen the labels came out at half the size they should
 * be. [dp] and [text] are the only way in here.
 */
abstract class ChatChartView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    protected val palette = ChartPalette.from(context)
    private val density = resources.displayMetrics.density

    /** Text follows the user's font size, up to where labels would no longer fit beside a chart. */
    private val textScale =
        density * (resources.configuration.fontScale).coerceIn(0.85f, MAX_FONT_SCALE)

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var scrubbing = false

    /** The index of the value under the finger, or null. */
    protected var picked: Int? = null
        private set

    private val readingPaint = text(12f, palette.onSurface, Paint.Align.RIGHT, bold = true)

    protected fun dp(value: Float): Float = value * density

    protected fun text(
        size: Float = 11f,
        colour: Int = palette.onSurfaceVariant,
        align: Paint.Align = Paint.Align.LEFT,
        bold: Boolean = false
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colour
        textSize = size * textScale
        textAlign = align
        isFakeBoldText = bold
        fontFeatureSettings = "tnum"
    }

    protected fun fill(colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colour }

    protected fun stroke(colour: Int, width: Float, dashed: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(width)
        strokeJoin = Paint.Join.ROUND
        strokeCap = if (dashed) Paint.Cap.BUTT else Paint.Cap.ROUND
        color = colour
        if (dashed) pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(3f)), 0f)
    }

    /** The line height of [paint], and the offset that centres its text on a given y. */
    protected fun lineHeight(paint: Paint): Float = paint.descent() - paint.ascent()
    protected fun centred(paint: Paint): Float = -(paint.descent() + paint.ascent()) / 2f

    /** The room for the value under the finger. Always kept, so the chart does not jump. */
    protected val readingHeight: Float get() = lineHeight(readingPaint) + dp(4f)

    protected fun drawReading(canvas: Canvas, reading: String?) {
        if (reading != null) canvas.drawText(reading, width.toFloat(), -readingPaint.ascent(), readingPaint)
    }

    /** The height the content needs at this width; 0 before there is any. */
    protected abstract fun contentHeight(width: Float): Float

    /** The value nearest to a point, for a chart that can be read by touch. */
    protected open fun nearest(x: Float, y: Float): Int? = null

    /** New content: drop what was picked in the old, and measure again. */
    protected fun contentChanged(description: String?) {
        picked = null
        contentDescription = description
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = getDefaultSize(suggestedMinimumWidth, widthMeasureSpec)
        val height = ceil(contentHeight(width.toFloat())).toInt().coerceAtLeast(suggestedMinimumHeight)
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    /**
     * A tap picks a value, and a sideways drag moves along the values. An upward or downward drag is
     * left to the conversation, which would otherwise not scroll from here.
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                scrubbing = false
                return nearest(event.x, event.y) != null
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = abs(event.x - downX)
                if (!scrubbing && dx > slop && dx > abs(event.y - downY)) {
                    scrubbing = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                if (scrubbing) pick(nearest(event.x, event.y))
            }
            MotionEvent.ACTION_UP -> if (!scrubbing) {
                val at = nearest(event.x, event.y)
                pick(if (at == picked) null else at)
                performClick()
            }
        }
        return true
    }

    private fun pick(index: Int?) {
        if (index == picked) return
        picked = index
        invalidate()
    }

    private companion object {
        const val MAX_FONT_SCALE = 1.4f
    }
}
