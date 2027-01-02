package com.jlindemann.science.utils

import android.text.Editable
import android.text.Spannable
import android.text.TextPaint
import android.text.style.MetricAffectingSpan
import com.jlindemann.science.ai.data.FormulaText

/**
 * A lowered count in a formula that is being typed.
 *
 * Android's own SubscriptSpan keeps the digit at full size and pushes the line's bottom down by half
 * a line, so a field jumped at the first count and a row of fixed height cut it off. This one is
 * smaller, and lowered only when drawn: the line is as high with counts as without.
 */
class FormulaCountSpan : MetricAffectingSpan() {

    override fun updateMeasureState(paint: TextPaint) {
        paint.textSize *= SIZE
    }

    override fun updateDrawState(paint: TextPaint) {
        // From the full size, so before it is made smaller.
        paint.baselineShift += (paint.textSize * DROP).toInt()
        paint.textSize *= SIZE
    }

    companion object {
        private const val SIZE = 0.65f
        /** Small enough for the digit to stay above the bottom of a "g". */
        private const val DROP = 0.14f

        /** Lowers the counts in place: replacing the text would throw the cursor to the end while editing. */
        fun apply(editable: Editable) {
            editable.getSpans(0, editable.length, FormulaCountSpan::class.java).forEach(editable::removeSpan)
            FormulaText.COUNT.findAll(editable).forEach { count ->
                editable.setSpan(
                    FormulaCountSpan(), count.range.first, count.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }
    }
}
