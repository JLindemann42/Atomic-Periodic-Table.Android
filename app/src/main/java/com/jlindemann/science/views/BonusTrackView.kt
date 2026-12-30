package com.jlindemann.science.views

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R
import com.jlindemann.science.utils.BonusTrack

/** Level stops joined by a bar that fills towards a gift, the next XP bonus. Drawn on colorPrimary. */
class BonusTrackView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val stopSize = 26 * density
    private val barHeight = 6 * density
    private val giftSize = 16 * density

    private val onPrimary = MaterialColors.getColor(this, R.attr.colorOnPrimary)
    private val primary = MaterialColors.getColor(this, R.attr.colorPrimary)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = onPrimary }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.learn_hero_tile)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
        // Capped, as the number has to stay inside its circle at large font sizes.
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 12f, resources.displayMetrics)
            .coerceAtMost(15 * density)
    }
    private val gift = ContextCompat.getDrawable(context, R.drawable.ic_gift)?.mutate()?.apply {
        setTint(onPrimary)
    }

    private var track: BonusTrack? = null
    private var shownPosition = 0f
    private var animator: ValueAnimator? = null

    fun setTrack(new: BonusTrack) {
        val old = track
        if (new == old) return
        track = new
        animator?.cancel()
        // On other stops the old position means nothing, so the fill starts over.
        if (new.stops != old?.stops) shownPosition = 0f
        animator = ValueAnimator.ofFloat(shownPosition, new.position).apply {
            duration = 500
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shownPosition = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.end()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val height = stopSize.toInt() + paddingTop + paddingBottom
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(height, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stops = track?.stops ?: return
        val radius = stopSize / 2
        val centerY = paddingTop + radius
        val first = paddingLeft + radius
        val step = (width - paddingLeft - paddingRight - stopSize) / (stops.size - 1)
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        fun x(index: Int) = first + step * if (rtl) stops.lastIndex - index else index

        // The bars run between the circles, not under them: the track colour is see-through.
        val direction = if (rtl) -1 else 1
        for (i in 0 until stops.lastIndex) {
            val start = x(i) + radius * direction
            val end = x(i + 1) - radius * direction
            val filled = start + (end - start) * (shownPosition - i).coerceIn(0f, 1f)
            drawBar(canvas, start, end, centerY, trackPaint)
            drawBar(canvas, start, filled, centerY, fillPaint)
        }

        stops.forEachIndexed { i, level ->
            val reached = shownPosition >= i
            canvas.drawCircle(x(i), centerY, radius, if (reached) fillPaint else trackPaint)
            if (i == stops.lastIndex) {
                val left = (x(i) - giftSize / 2).toInt()
                val top = (centerY - giftSize / 2).toInt()
                gift?.setBounds(left, top, left + giftSize.toInt(), top + giftSize.toInt())
                gift?.draw(canvas)
            } else {
                textPaint.color = if (reached) primary else onPrimary
                val baseline = centerY - (textPaint.ascent() + textPaint.descent()) / 2
                canvas.drawText(level.toString(), x(i), baseline, textPaint)
            }
        }
    }

    private fun drawBar(canvas: Canvas, from: Float, to: Float, centerY: Float, paint: Paint) {
        canvas.drawRect(
            minOf(from, to), centerY - barHeight / 2, maxOf(from, to), centerY + barHeight / 2, paint
        )
    }
}
