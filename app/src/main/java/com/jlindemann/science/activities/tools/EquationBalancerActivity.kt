package com.jlindemann.science.activities.tools

import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.ChipGroup
import com.jlindemann.science.R
import com.jlindemann.science.ai.compose.DeepLinkNavigator
import com.jlindemann.science.ai.data.ElementTally
import com.jlindemann.science.ai.data.EquationBalancer
import com.jlindemann.science.ai.data.FormulaText
import com.jlindemann.science.ai.data.Term
import com.jlindemann.science.model.Element
import com.jlindemann.science.model.ElementModel
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.utils.FormulaCountSpan

/**
 * Balances a chemical equation as the user types it.
 *
 * Shares its solver with the assistant: both call [EquationBalancer], so the answer to
 * "balance Fe + O2 -> Fe2O3" is the same whether it is asked in the chat or typed here. That
 * sharing is the point of the screen. The app's older [ChemicalReactionsActivity] carries its own
 * solver, and that one is broken — it augments the system with a zero right-hand side and then
 * reads the solution out of that same zero column, so every input comes back as zeros or NaN.
 *
 * The failure messages are the assistant's, for the same reason. An equation that cannot balance
 * with positive integers, or that has several independent balances, is told to the user rather
 * than answered with one of the possibilities — and those sentences are already translated into
 * every language the app ships.
 */
class EquationBalancerActivity : ToolActivity(
    R.layout.activity_equation_balancer, R.string.balancer_tool_title, "bal", FavoriteKind.EQUATION
) {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.BALANCER

    private val field by lazy { findViewById<EditText>(R.id.edit_text_balancer) }

    /** What was typed and how it balances; null whenever the result line is a prompt or a failure. */
    private var balanced: Pair<String, String>? = null

    private val elements: List<Element> by lazy { ArrayList<Element>().also { ElementModel.getList(it, this) } }

    /** Every element symbol the app knows, for deciding what is a formula and what is prose. */
    private val symbols: Set<String> by lazy { elements.map { it.short }.toSet() }

    override fun onToolCreated() {
        findViewById<TextView>(R.id.balancer_tally_heading).text = label(R.string.ai_equation_check_header)
        field.contentDescription = getString(R.string.balancer_tool_card_title)
        clearButton(field)
        field.doAfterTextChanged {
            FormulaCountSpan.apply(it!!)
            render(it.toString())
        }

        val examples = findViewById<ChipGroup>(R.id.balancer_examples)
        for (equation in EXAMPLES) {
            // Typed into the box as the keyboard would write it, and lowered there.
            examples.addView(chip(printed(equation)) { type(equation) })
        }

        // An equation handed over by the assistant's "open in app" chip. Filling it in is what makes
        // the screen open already answered: the user tapped the chip from a balanced equation, and an
        // empty box would ask them to type it again.
        val given = intent.getStringExtra(DeepLinkNavigator.EXTRA_EQUATION)
        if (given.isNullOrBlank()) render("") else type(given)
    }

    private fun type(equation: String) {
        field.setText(equation)
        field.setSelection(field.length())
    }

    private fun printed(equation: String) = FormulaText.format(equation.replace("->", "→"))

    /**
     * Balance what has been typed so far and show it.
     *
     * An empty box shows the prompt rather than an error: a user who has typed nothing has not
     * made a mistake. Everything else gets a verdict, including the ones that cannot balance —
     * silence there would read as the tool having failed rather than the equation.
     */
    private fun render(input: String) {
        balanced = null
        var tally: List<ElementTally> = emptyList()

        val shown = when (val parsed = if (input.isBlank()) EquationBalancer.ParseOutcome.NoArrow else EquationBalancer.parse(input) { it in symbols }) {
            // No arrow yet is the normal state while typing, and calling that a parse failure
            // would scold the user for every keystroke up to the "->".
            EquationBalancer.ParseOutcome.NoArrow -> getString(R.string.balancer_tool_prompt)

            // An arrow was written and the formulas beside it were not readable. This used to show
            // the prompt as well, which told somebody who had typed an equation to type one.
            EquationBalancer.ParseOutcome.NotAnEquation -> getString(R.string.ai_equation_parse_failed)

            EquationBalancer.ParseOutcome.TooManySpecies -> getString(R.string.ai_equation_too_large)

            is EquationBalancer.ParseOutcome.Sides ->
                when (val result = EquationBalancer.balance(parsed.reactants, parsed.products)) {
                    is EquationBalancer.Result.Balanced -> {
                        val equation = equationOf(result.reactants, result.products)
                        balanced = input.trim() to equation
                        tally = result.tally
                        FormulaText.format(equation)
                    }
                    is EquationBalancer.Result.Failed -> messageFor(result.reason, result.detail)
                }
        }

        findViewById<TextView>(R.id.balancer_out_text).apply {
            text = shown
            textSize = if (balanced != null) 26f else 16f
            setTypeface(null, if (balanced != null) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
        showTally(tally)
        updateStar()
    }

    private fun showTally(tally: List<ElementTally>) {
        findViewById<View>(R.id.balancer_tally).isVisible = tally.isNotEmpty()
        val rows = findViewById<LinearLayout>(R.id.balancer_tally_rows).apply { removeAllViews() }
        tally.forEachIndexed { i, count ->
            val name = elements.find { it.short == count.symbol }?.element ?: count.symbol
            addTile(addRow(rows, name, value = "${count.left} = ${count.right}"), count.symbol, i)
        }
    }

    private fun equationOf(reactants: List<Term>, products: List<Term>): String {
        fun side(terms: List<Term>) = terms.joinToString(" + ") { term ->
            // A coefficient of 1 is written, not printed: "1Fe" is what a bug looks like.
            if (term.coefficient == 1) term.formula else "${term.coefficient}${term.formula}"
        }
        return "${side(reactants)} → ${side(products)}"
    }

    /**
     * @param detail the offending element symbol, when the solver identified one. Naming it turns
     *   "an element appears on only one side" into a sentence the user can act on without hunting.
     */
    private fun messageFor(reason: EquationBalancer.Reason, detail: String?): String = when (reason) {
        EquationBalancer.Reason.ONE_SIDED_ELEMENT ->
            if (detail == null) getString(R.string.ai_equation_one_sided)
            else getString(R.string.ai_equation_one_sided_named, detail)
        EquationBalancer.Reason.UNDERDETERMINED -> getString(R.string.ai_equation_underdetermined)
        EquationBalancer.Reason.TOO_LARGE -> getString(R.string.ai_equation_too_large)
        EquationBalancer.Reason.PARSE_FAILED -> getString(R.string.ai_equation_parse_failed)
        EquationBalancer.Reason.NO_SOLUTION -> getString(R.string.ai_equation_no_solution)
    }

    override fun current() = balanced

    override fun describe(key: String, value: String) =
        Saved(FormulaText.format(value), printed(key), value) { type(key) }

    private companion object {
        /** The same on every platform. */
        val EXAMPLES = listOf("Fe + O2 -> Fe2O3", "C3H8 + O2 -> CO2 + H2O", "KMnO4 + HCl -> KCl + MnCl2 + H2O + Cl2")
    }
}
