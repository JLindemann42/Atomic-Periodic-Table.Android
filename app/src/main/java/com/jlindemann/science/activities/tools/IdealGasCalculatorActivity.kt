package com.jlindemann.science.activities.tools

import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.button.MaterialButton
import com.jlindemann.science.R
import com.jlindemann.science.ai.data.GasLaw
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.utils.ToolText

/** Solves PV = nRT for whichever quantity is chosen, from the other three. The law is [GasLaw], which the assistant uses too. */
class IdealGasCalculatorActivity : ToolActivity(
    R.layout.activity_ideal_gas_calculator, R.string.ideal_gas_calculator_title, "gas", FavoriteKind.IDEAL_GAS
) {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.IDEAL_GAS

    /** A unit as what [scale] of it make one atm, litre, mole or kelvin, after [offset] has been added to them. */
    private class GasUnit(val name: String, val scale: Double = 1.0, val offset: Double = 0.0) {
        fun toBase(value: Double) = (value + offset) / scale
        fun fromBase(value: Double) = value * scale - offset
    }

    /** One of P, V, n and T: its choice, its field and its units. */
    private inner class Quantity(val symbol: Char, val name: String, val units: List<GasUnit>) {
        var unit = units.first()
            set(value) {
                field = value
                unitButton.text = value.name
            }

        val choice: View = layoutInflater.inflate(R.layout.item_tool_quantity, choices, false).apply {
            findViewById<TextView>(R.id.quantity_symbol).text = symbol.toString()
            findViewById<TextView>(R.id.quantity_name).text = name
            contentDescription = "$name, $symbol"
            setOnClickListener { solveFor(this@Quantity) }
        }
        val row: View = layoutInflater.inflate(R.layout.item_tool_field, fields, false)
        val box: EditText = row.findViewById(R.id.field_value)
        private val unitButton: MaterialButton = row.findViewById(R.id.field_unit)

        init {
            choices.addView(choice)
            fields.addView(row)
            row.findViewById<TextView>(R.id.field_name).text = name
            box.contentDescription = name
            // The same field four times: without ids of their own they would all be restored with one text.
            box.isSaveEnabled = false
            box.doAfterTextChanged {
                fitNumber(box, 26f)
                recalculate()
            }
            unit = unit
            offerUnits(unitButton)
        }

        fun offerUnits(button: MaterialButton) {
            button.text = unit.name
            button.contentDescription = "$name, ${unit.name}"
            if (units.size == 1) {
                button.icon = null
                button.isClickable = false
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(0)
            } else {
                button.setIconResource(R.drawable.ic_unfold)
                button.backgroundTintList = android.content.res.ColorStateList.valueOf(color(com.google.android.material.R.attr.colorSurface))
                button.isClickable = true
                unitMenu(button, units.map { it.name }) {
                    unit = units[it]
                    offerUnits(button)
                    recalculate()
                }
            }
        }
    }

    private val choices by lazy { findViewById<ViewGroup>(R.id.gas_quantities) }
    private val fields by lazy { findViewById<LinearLayout>(R.id.gas_fields) }
    private lateinit var quantities: List<Quantity>
    private lateinit var target: Quantity
    private var solved: Double? = null

    /** While a saved calculation is put back, so it is solved once and not once a field. */
    private var updating = true

    override fun onToolCreated() {
        countCalculation()
        findViewById<TextView>(R.id.gas_solve_for).text = label(R.string.ideal_gas_calculate_field)
        quantities = listOf(
            Quantity('P', label(R.string.ideal_gas_pressure), listOf(
                GasUnit("atm"), GasUnit("Pa", 101325.0), GasUnit("kPa", 101.325), GasUnit("bar", 1.01325), GasUnit("mmHg", 760.0))),
            Quantity('V', label(R.string.ideal_gas_volume), listOf(
                GasUnit("L"), GasUnit("mL", 1000.0), GasUnit("m³", 0.001), GasUnit("cm³", 1000.0))),
            Quantity('n', label(R.string.ideal_gas_moles), listOf(GasUnit("mol"))),
            Quantity('T', label(R.string.ideal_gas_temperature), listOf(
                GasUnit("K"), GasUnit("°C", 1.0, 273.15), GasUnit("°F", 1.8, 459.67))),
        )
        solveFor(quantities.first())
    }

    private fun solveFor(quantity: Quantity) {
        updating = true
        target = quantity
        for (each in quantities) {
            each.choice.isSelected = each == quantity
            each.row.isVisible = each != quantity
            each.offerUnits(each.row.findViewById(R.id.field_unit))
        }
        findViewById<TextView>(R.id.gas_result_name).text = quantity.name
        quantity.offerUnits(findViewById(R.id.gas_result_unit))
        updating = false
        recalculate()
    }

    private fun recalculate() {
        if (updating) return
        val (p, v, n, t) = quantities.map { if (it == target) null else ToolText.typed(it.box.text)?.let(it.unit::toBase) }
        solved = GasLaw.solve(p, v, n, t)?.let { target.unit.fromBase(it.solved) }
        findViewById<TextView>(R.id.out_text_ideal_gas).text = ToolText.shown(solved)
        updateStar()
    }

    /**
     * "P=1 atm, V=22.4 L, T=273 K", exactly as the other platforms write it, because this is what identifies a saved
     * calculation when it syncs. With a point: in "22,4" the comma would be read as the end.
     */
    override fun current(): Pair<String, String>? = if (solved == null) null else
        quantities.filter { it != target }
            .joinToString(", ") { "${it.symbol}=${it.box.text.trim().toString().replace(',', '.')} ${it.unit.name}" } to
            "${ToolText.shown(solved)} ${target.unit.name}"

    override fun describe(key: String, value: String) = Saved(value, key, "$value ($key)") { restore(key, value) }

    private fun restore(summary: String, result: String) {
        val saved = ToolText.parseGasSummary(summary) ?: return
        updating = true
        for (quantity in quantities) {
            val (value, unit) = saved.given[quantity.symbol] ?: ("" to result.substringAfterLast(' '))
            quantity.box.setText(value)
            quantity.units.find { it.name == unit }?.let { quantity.unit = it }
        }
        solveFor(quantities.first { it.symbol == saved.target })
    }
}
