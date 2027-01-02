package com.jlindemann.science.utils

import android.text.SpannableStringBuilder
import android.view.View
import android.view.View.MeasureSpec
import android.widget.EditText
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.jlindemann.science.ai.data.FormulaText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** On a device, because its text layout and its regular expressions are not those of the unit tests. */
class FormulaCountSpanTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun lowered(text: String) = SpannableStringBuilder(text).also(FormulaCountSpan::apply)

    private fun <T : TextView> T.laidOut(content: CharSequence): T = apply {
        textSize = 20f
        text = content
        measure(MeasureSpec.makeMeasureSpec(2000, MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun aLineIsAsHighWithCountsAsWithout() = instrumentation.runOnMainSync {
        val context = instrumentation.targetContext
        for (make in listOf({ TextView(context) }, { EditText(context) })) {
            val plain = make().laidOut("HSO")
            val counts = make().laidOut(lowered("H2SO4"))
            assertEquals(plain.measuredHeight, counts.measuredHeight)
            assertEquals(plain.layout.getLineBaseline(0), counts.layout.getLineBaseline(0))
            assertTrue("The counts are not smaller", counts.layout.getLineWidth(0) < make().laidOut("H2SO4").layout.getLineWidth(0))
        }
    }

    @Test
    fun onlyCountsAreLowered() {
        val text = lowered("2Fe2(SO4)3")
        val spans = text.getSpans(0, text.length, FormulaCountSpan::class.java).map { text.getSpanStart(it) }.sorted()
        assertEquals(listOf(3, 7, 9), spans)
    }

    @Test
    fun formulasAreFoundOnTheDevice() {
        assertEquals("M(Ca(OH)₂), SO₄²⁻, 3O₂", FormulaText.inText("M(Ca(OH)2), SO4^2-, 3O2"))
        assertEquals("K2 L8 M18 N2, U235, SO42-", FormulaText.inText("K2 L8 M18 N2, U235, SO42-"))
    }
}
