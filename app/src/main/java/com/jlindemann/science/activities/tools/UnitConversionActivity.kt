package com.jlindemann.science.activities.tools

import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.jlindemann.science.R
import com.jlindemann.science.model.UnitCatalog
import com.jlindemann.science.model.UnitNames
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.sync.FavoritesDocument
import com.jlindemann.science.utils.ToolText

/**
 * Converts a number from one unit to another, and shows it in every other unit of the category.
 *
 * Units are kept and saved by their identifiers in [UnitCatalog]; the screen shows their translated names.
 */
class UnitConversionActivity : ToolActivity(
    R.layout.activity_unit_converter, R.string.unit_converter_title, "uni", FavoriteKind.UNIT_CONVERSION
) {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.UNIT_CONVERTER

    private val input by lazy { findViewById<EditText>(R.id.input_value) }
    private val categories by lazy { findViewById<ChipGroup>(R.id.unit_categories) }

    private var category = UnitCatalog.categories.keys.first()
    private val units get() = UnitCatalog.units(category).map { it.name }
    private var from = units[0]
    private var to = units[1]

    private fun name(unit: String) = UnitNames.unit(this, unit)

    override fun onToolCreated() {
        for (id in UnitCatalog.categories.keys) {
            categories.addView((layoutInflater.inflate(R.layout.item_tool_chip, categories, false) as Chip).apply {
                this.id = android.view.View.generateViewId()
                tag = id
                text = UnitNames.category(this@UnitConversionActivity, id)
                setOnClickListener { UnitCatalog.units(id).let { choose(id, it[0].name, it[1].name) } }
            })
        }
        findViewById<android.view.View>(R.id.unit_swap).setOnClickListener { choose(category, to, from) }
        input.contentDescription = getString(R.string.unit_converter_title)
        // The chosen category is not restored after a rotation, so neither is the number that went with it.
        input.isSaveEnabled = false
        input.setText("1")
        input.doAfterTextChanged { convert() }
        choose(category, from, to)
    }

    private fun choose(category: String, from: String, to: String) {
        this.category = category
        this.from = from
        this.to = to
        val chip = categories.findViewWithTag<Chip>(category)
        categories.check(chip.id)
        chip.post { categories.parent.requestChildRectangleOnScreen(categories, android.graphics.Rect(chip.left, chip.top, chip.right, chip.bottom), false) }

        val names = units.map(::name)
        showUnit(R.id.from_unit, from, names) { choose(category, units[it], this.to) }
        showUnit(R.id.to_unit, to, names) { choose(category, this.from, units[it]) }
        convert()
    }

    private fun showUnit(id: Int, unit: String, names: List<String>, onChosen: (Int) -> Unit) =
        findViewById<TextView>(id).let {
            it.text = name(unit)
            unitMenu(it, names, onChosen)
        }

    private fun convert() {
        fitNumber(input, 44f)
        val value = ToolText.typed(input.text)
        fun shown(unit: String) = ToolText.shown(value?.let { UnitCatalog.convert(category, from, unit, it) })

        findViewById<TextView>(R.id.output_value).text = shown(to)
        findViewById<TextView>(R.id.formula_value).text = ToolText.unitFormula(category, from, to, ::name)

        val rows = findViewById<LinearLayout>(R.id.unit_every).apply { removeAllViews() }
        for (unit in units.filter { it != from }) {
            val row = addRow(rows, name(unit), value = shown(unit))
            row.setPaddingRelative(dp(16), row.paddingTop, dp(16), row.paddingBottom)
            row.setOnClickListener { choose(category, from, unit) }
            makeTappable(row)
            if (unit == to) {
                row.isSelected = true
                row.setBackgroundColor(color(com.google.android.material.R.attr.colorPrimaryContainer))
                for (id in listOf(R.id.row_name, R.id.row_value)) row.findViewById<TextView>(id)
                    .setTextColor(color(com.google.android.material.R.attr.colorOnPrimaryContainer))
            }
        }
        updateStar()
    }

    override fun current(): Pair<String, String>? {
        val value = ToolText.typed(input.text) ?: return null
        val converted = UnitCatalog.convert(category, from, to, value) ?: return null
        return FavoritesDocument.unitConversionKey(category, from, to, value) to converted.toString()
    }

    override fun describe(key: String, value: String): Saved? {
        val saved = FavoritesDocument.parseUnitConversionKey(key) ?: return null
        val known = UnitCatalog.units(saved.category).map { it.name }
        if (saved.fromUnit !in known || saved.toUnit !in known) return null
        val given = "${ToolText.shown(saved.inputValue)} ${name(saved.fromUnit)}"
        return Saved(
            "$given → ${name(saved.toUnit)}", null,
            "$given = ${ToolText.shown(value.toDoubleOrNull())} ${name(saved.toUnit)}"
        ) {
            input.setText(saved.inputValue.toBigDecimal().stripTrailingZeros().toPlainString())
            choose(saved.category, saved.fromUnit, saved.toUnit)
        }
    }
}
