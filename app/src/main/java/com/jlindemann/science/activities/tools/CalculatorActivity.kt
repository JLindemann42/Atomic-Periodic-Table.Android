package com.jlindemann.science.activities.tools

import android.text.InputFilter
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.text.buildSpannedString
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.jlindemann.science.R
import com.jlindemann.science.ai.data.ChemistryMath
import com.jlindemann.science.ai.data.FormulaResult
import com.jlindemann.science.ai.data.FormulaText
import com.jlindemann.science.model.Element
import com.jlindemann.science.model.ElementModel
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.FormulaCountSpan
import com.jlindemann.science.utils.ToastUtil
import com.jlindemann.science.utils.ToolText
import java.io.IOException

/** The molar mass of a formula, and how much of it each element is. */
class CalculatorActivity : ToolActivity(
    R.layout.activity_calculator, R.string.calculator_title, "cal", FavoriteKind.COMPOUND
) {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.MOLAR_MASS

    private val field by lazy { findViewById<EditText>(R.id.edit_text_cal) }

    /** What the input says now; null while it is empty or cannot be read. */
    private var result: FormulaResult? = null

    override fun onToolCreated() {
        countCalculation()
        field.filters = arrayOf(InputFilter { source, _, _, _, _, _ ->
            val blockCharacterSet = "/-%¤#!@&£$€{}^¨~<>`´="
            if (blockCharacterSet.any { it in source }) "" else null
        })
        field.contentDescription = label(R.string.calculator_formula)
        clearButton(field)
        field.doAfterTextChanged {
            FormulaCountSpan.apply(it!!)
            calculate(it.toString())
        }
        calculate("")
    }

    /** Symbol to atomic mass and name, read once: every keystroke used to read all 118 element files. */
    private val elements: Map<String, Pair<Double, String>> by lazy {
        val list = ArrayList<Element>()
        ElementModel.getList(list, this)
        val found = HashMap<String, Pair<Double, String>>()
        for (element in list) {
            try {
                val json = ElementDataLoader.loadElementData(this, element.elementKey) ?: continue
                val mass = json.optString("element_atomicmass").substringBefore(' ').toDoubleOrNull() ?: continue
                found[json.optString("short")] = mass to json.optString("element")
            } catch (e: IOException) {
                ToastUtil.showToast(this, getString(R.string.element_load_failed))
            }
        }
        found
    }

    private fun calculate(input: String) {
        val current = if (input.isBlank()) null else ChemistryMath.compoundMass(input) { elements[it]?.first }
        result = current

        findViewById<TextView>(R.id.calc_caption).text = buildSpannedString {
            append(label(R.string.calc_molar_mass))
            if (current != null) append("  ").append(FormulaText.format(current.formula))
        }
        findViewById<TextView>(R.id.out_text).text =
            if (current == null) ToolText.NONE
            else SpannableStringBuilder(ToolText.decimals(current.molarMass, 5)).append(
                " g/mol", RelativeSizeSpan(0.46f), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        showShares(current)
        updateStar()
    }

    private fun showShares(current: FormulaResult?) {
        findViewById<View>(R.id.mass_share).isVisible = current != null
        val bar = findViewById<LinearLayout>(R.id.mass_share_bar).apply {
            removeAllViews()
            clipToOutline = true
        }
        val rows = findViewById<LinearLayout>(R.id.mass_share_rows).apply { removeAllViews() }
        val parts = current?.parts.orEmpty().sortedByDescending { it.percent }
        parts.forEachIndexed { i, part ->
            val segment = TextView(this).apply {
                text = if (part.percent >= 6) part.symbol else ""
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                maxLines = 1
            }
            paint(segment, i, 0f)
            bar.addView(segment, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, part.percent.toFloat()).apply {
                if (i > 0) marginStart = dp(3)
            })

            val (mass, name) = elements.getValue(part.symbol)
            val row = addRow(
                rows, name, "${ToolText.decimals(mass, 5)} × ${part.count}",
                "${ToolText.decimals(part.percent, 2)}%", "${ToolText.decimals(mass * part.count, 5)} g/mol"
            )
            row.findViewById<TextView>(R.id.row_value).textSize = 20f
            addTile(row, part.symbol, i)
        }
    }

    // Saved with its unit, as this screen always has; FavoritesStore takes it off for the cloud.
    override fun current() = result?.let { it.formula to ToolText.decimals(it.molarMass, 5) + " (g/mol)" }

    override fun describe(key: String, value: String): Saved {
        val number = value.substringBefore(' ')
        val mass = "${number.toDoubleOrNull()?.let { ToolText.decimals(it, 5) } ?: number} g/mol"
        return Saved(FormulaText.format(key), mass, "$key = $mass") {
            field.setText(key)
            field.setSelection(field.length())
        }
    }
}
