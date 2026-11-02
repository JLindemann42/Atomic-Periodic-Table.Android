package com.jlindemann.science.animations

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.Transition
import android.transition.TransitionSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import android.widget.TextView
import com.google.android.material.progressindicator.BaseProgressIndicator
import com.jlindemann.science.R

/**
 * The motion of the Learn tab and the reader.
 *
 * All of it runs on the system's animator scale, so turning animations off in the system settings
 * ends each one at once, in its final state.
 */
object LearnMotion {

    private val EMPHASIZED = PathInterpolator(0.2f, 0f, 0f, 1f)
    private val POP = OvershootInterpolator(2f)

    /** For one view taking over from another, where a longer entrance would hold the user up. */
    const val QUICK_ENTER_MS = 180L

    private const val ENTER_MS = 320L
    private const val LEAVE_MS = 110L
    private const val CHANGE_MS = 260L
    private const val PRESS_MS = 120L
    private const val POP_MS = 240L
    private const val COUNT_MS = 700L
    private const val SPIN_MS = 500L
    private const val STAGGER_MS = 35L

    /** Past this many, views start together: the wait would otherwise be longer than the motion. */
    private const val MAX_STAGGERED = 8

    private const val PRESSED_SCALE = 0.97f
    private const val POPPED_OUT_SCALE = 0.6f

    /** Bring [views] in one after the other, each from [dx], [dy], as if [first] had gone before them. */
    fun cascade(views: List<View>, dx: Float = 0f, dy: Float = 0f, first: Int = 0) {
        views.forEachIndexed { index, view ->
            enter(view, dx, dy, minOf(first + index, MAX_STAGGERED) * STAGGER_MS)
        }
    }

    fun enter(view: View, dx: Float = 0f, dy: Float = 0f, delay: Long = 0L, duration: Long = ENTER_MS) {
        val alpha = restingAlpha(view)
        view.animate().cancel()
        view.alpha = 0f
        view.translationX = dx
        view.translationY = dy
        view.scaleX = 1f
        view.scaleY = 1f
        view.animate()
            .setStartDelay(delay)
            .setDuration(duration)
            .setInterpolator(EMPHASIZED)
            .alpha(alpha)
            .translationX(0f)
            .translationY(0f)
            .withLayer()
            .start()
    }

    /** Keep [view] out of sight until [enter] is called for it. */
    fun hide(view: View) {
        restingAlpha(view)
        view.alpha = 0f
    }

    /** Send [view] out towards [dx]. [onEnd] does not run if another animation of [view] replaces this one. */
    fun leave(view: View, dx: Float, onEnd: () -> Unit) {
        restingAlpha(view)
        view.animate()
            .setStartDelay(0L)
            .setDuration(LEAVE_MS)
            .setInterpolator(EMPHASIZED)
            .alpha(0f)
            .translationX(dx)
            .withEndAction(onEnd)
            .start()
    }

    /** Put [view] straight back at rest, dropping whatever [leave] was going to do afterwards. */
    fun settle(view: View) {
        view.animate().cancel()
        view.alpha = restingAlpha(view)
        view.translationX = 0f
    }

    /** Sink [view] slightly under the finger. It still gets its click, and a scroll cancels the press. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(view: View) {
        view.setOnTouchListener { pressed, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> scale(pressed, PRESSED_SCALE)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> scale(pressed, 1f)
            }
            false
        }
    }

    private fun scale(view: View, to: Float) {
        view.animate()
            .setStartDelay(0L)
            .setDuration(PRESS_MS)
            .setInterpolator(EMPHASIZED)
            .scaleX(to)
            .scaleY(to)
            .start()
    }

    /** Show or hide a small mark, such as a check or a button, if it is not that way already. */
    fun pop(view: View, show: Boolean, delay: Long = 0L) {
        val showing = view.getTag(R.id.motion_popped) as? Boolean ?: (view.visibility == View.VISIBLE)
        if (show == showing) return
        view.setTag(R.id.motion_popped, show)
        view.animate().cancel()
        if (show) {
            view.visibility = View.VISIBLE
            view.alpha = 0f
            view.scaleX = POPPED_OUT_SCALE
            view.scaleY = POPPED_OUT_SCALE
            view.animate()
                .setStartDelay(delay)
                .setDuration(POP_MS)
                .setInterpolator(POP)
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .start()
        } else {
            view.animate()
                .setStartDelay(0L)
                .setDuration(LEAVE_MS)
                .setInterpolator(EMPHASIZED)
                .alpha(0f)
                .scaleX(POPPED_OUT_SCALE)
                .scaleY(POPPED_OUT_SCALE)
                .withEndAction { view.visibility = View.GONE }
                .start()
        }
    }

    /** Pop one thing that has just changed, such as an orbital that received an electron. */
    fun bump(view: View) {
        view.animate().cancel()
        view.scaleX = POPPED_OUT_SCALE
        view.scaleY = POPPED_OUT_SCALE
        view.animate()
            .setStartDelay(0L)
            .setDuration(POP_MS)
            .setInterpolator(POP)
            .scaleX(1f)
            .scaleY(1f)
            .start()
    }

    fun spin(view: View) {
        view.animate()
            .setStartDelay(0L)
            .setDuration(SPIN_MS)
            .setInterpolator(EMPHASIZED)
            .rotationBy(360f)
            .start()
    }

    /** Fill [bar] again from empty up to the progress it already has. */
    fun sweep(bar: BaseProgressIndicator<*>) {
        val target = bar.progress
        bar.setProgressCompat(0, false)
        bar.setProgressCompat(target, true)
    }

    /** Roll the number in [view] from what it last showed, or from zero, to [value]. */
    fun countTo(view: TextView, value: Int, format: (Int) -> String) {
        val counter = view.getTag(R.id.motion_counter) as? Counter
            ?: Counter().also { view.setTag(R.id.motion_counter, it) }
        counter.animator?.cancel()
        view.text = format(counter.shown)
        counter.animator = ValueAnimator.ofInt(counter.shown, value).apply {
            duration = COUNT_MS
            interpolator = EMPHASIZED
            addUpdateListener {
                counter.shown = it.animatedValue as Int
                view.text = format(counter.shown)
            }
            start()
        }
    }

    /** For a change of layout within a group, passed to `TransitionManager.beginDelayedTransition`. */
    fun layoutChange(): Transition = TransitionSet()
        .setOrdering(TransitionSet.ORDERING_TOGETHER)
        .addTransition(Fade())
        .addTransition(ChangeBounds())
        .setDuration(CHANGE_MS)
        .setInterpolator(EMPHASIZED)

    /**
     * What [view] looks like at rest, since some are translucent by design. Read once, before the
     * first animation, as an animation that was interrupted can leave any value behind.
     */
    private fun restingAlpha(view: View): Float =
        view.getTag(R.id.motion_resting_alpha) as? Float
            ?: view.alpha.also { view.setTag(R.id.motion_resting_alpha, it) }

    private class Counter(var shown: Int = 0, var animator: ValueAnimator? = null)
}
