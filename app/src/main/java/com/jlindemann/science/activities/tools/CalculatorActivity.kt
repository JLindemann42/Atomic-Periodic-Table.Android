package com.jlindemann.science.activities.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.text.*
import android.text.style.SubscriptSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jlindemann.science.R
import com.jlindemann.science.ai.data.ChemistryMath
import com.jlindemann.science.ai.data.FormulaResult
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.activities.FavoriteCompound
import com.jlindemann.science.activities.FavoriteCompoundsAdapter
import com.jlindemann.science.activities.IncludedElementsAdapter
import com.jlindemann.science.utils.UnifiedTitleBarController
import com.jlindemann.science.model.Element
import com.jlindemann.science.model.ElementModel
import com.jlindemann.science.model.Statistics
import com.jlindemann.science.model.StatisticsModel
import com.jlindemann.science.preferences.MostUsedToolPreference
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.sync.FavoritesStore
import com.jlindemann.science.sync.FavoritesSyncManager
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.ToastUtil
import java.io.IOException

class CalculatorActivity : BaseActivity() {
    private companion object {
        /** A count after a symbol or a bracket; the number in front of a compound stays full size. */
        val COUNT = Regex("(?<=[A-Za-z)\\]])\\d+")
    }

    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.MOLAR_MASS


    private lateinit var titleBar: UnifiedTitleBarController
    private lateinit var includedElementsAdapter: IncludedElementsAdapter
    private lateinit var favoriteCompoundsAdapter: FavoriteCompoundsAdapter


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val themePreference = ThemePreference(this)
        val themePrefValue = themePreference.getValue()

        when {
            themePrefValue == 100 -> {
                when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                    Configuration.UI_MODE_NIGHT_NO -> setTheme(R.style.AppTheme)
                    Configuration.UI_MODE_NIGHT_YES -> setTheme(R.style.AppThemeDark)
                }
            }
            themePrefValue == 0 -> setTheme(R.style.AppTheme)
            themePrefValue == 1 -> setTheme(R.style.AppThemeDark)
        }

        setContentView(R.layout.activity_calculator)
        findViewById<ConstraintLayout>(R.id.view_cal).systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(R.string.calculator_title)
        titleBar.hideAction()
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { onBackPressed() }

        val titleSurface = titleBar.container.findViewById<View>(R.id.unified_titlebar_surface)
        titleSurface.visibility = View.INVISIBLE
        titleBar.titleView.visibility = View.INVISIBLE
        titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)

        updateStats()


        //Title Controller
        findViewById<ScrollView>(R.id.calculator_scroll).viewTreeObserver
            .addOnScrollChangedListener {
                val scrollY = findViewById<ScrollView>(R.id.calculator_scroll).scrollY
                if (scrollY > 150) {
                    titleSurface.visibility = View.VISIBLE
                    titleBar.titleView.visibility = View.VISIBLE
                    findViewById<TextView>(R.id.calculator_title_downstate).visibility = View.INVISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.one_elevation)
                } else {
                    titleSurface.visibility = View.INVISIBLE
                    titleBar.titleView.visibility = View.INVISIBLE
                    findViewById<TextView>(R.id.calculator_title_downstate).visibility = View.VISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)
                }
            }

        inputController()
        val mostUsedPreference = MostUsedToolPreference(this)
        val mostUsedPrefValue = mostUsedPreference.getValue()
        val targetLabel = "cal"
        val regex = Regex("($targetLabel)=(\\d+\\.\\d+)")
        val match = regex.find(mostUsedPrefValue)
        if (match != null) {
            val value = match.groups[2]!!.value.toDouble()
            val newValue = value + 1
            mostUsedPreference.setValue(mostUsedPrefValue.replace("$targetLabel=$value", "$targetLabel=$newValue"))
        }

        val editText = findViewById<EditText>(R.id.edit_text_cal)
        editText.filters = arrayOf(InputFilter { source, _, _, _, _, _ ->
            val blockCharacterSet = "/-%¤#!@&£$€{}^¨~<>`´="
            if (blockCharacterSet.any { it in source }) "" else null
        })

        //Show hint text at start:
        findViewById<TextView>(R.id.hint_calc_text).visibility = View.VISIBLE

        // Check if favorite list should be shown or not. Any paid tier: PRO, PRO+ or Ultimate - this
        // used to read the PRO purchase alone, which hid the list from a PRO+ owner.
        val hasProAccess = EntitlementManager.hasAnyPro(this)
        if (!hasProAccess) {
            findViewById<RecyclerView>(R.id.fav_rec_list).visibility = View.INVISIBLE
            findViewById<TextView>(R.id.no_pro_text).visibility = View.VISIBLE
            findViewById<View>(R.id.pro_button_cal).visibility = View.VISIBLE
            findViewById<View>(R.id.fav_star_btn).visibility = View.GONE
        }
        if (hasProAccess) {
            findViewById<RecyclerView>(R.id.fav_rec_list).visibility = View.VISIBLE
            findViewById<TextView>(R.id.no_pro_text).visibility = View.GONE
            findViewById<View>(R.id.pro_button_cal).visibility = View.GONE
            findViewById<View>(R.id.fav_star_btn).visibility = View.VISIBLE
        }

        findViewById<View>(R.id.pro_button_cal).setOnClickListener {
            goToProPage()
        }

        // Initialize RecyclerView for included elements
        includedElementsAdapter = IncludedElementsAdapter()
        findViewById<RecyclerView>(R.id.inc_weight_list).apply {
            layoutManager = LinearLayoutManager(this@CalculatorActivity)
            adapter = includedElementsAdapter
        }

        // Initialize RecyclerView for favorite compounds
        favoriteCompoundsAdapter = FavoriteCompoundsAdapter(
            { compound -> removeFavorite(compound) },
            { compound -> copyToClipboard(compound) },
            { compound ->
                findViewById<EditText>(R.id.edit_text_cal).apply {
                    setText(compound)
                    setSelection(text.length)
                }
            }
        )
        findViewById<RecyclerView>(R.id.fav_rec_list).apply {
            layoutManager = LinearLayoutManager(this@CalculatorActivity)
            adapter = favoriteCompoundsAdapter
        }

        // Load saved favorite compounds
        loadFavorites()

        // Set up favorite button
        findViewById<View>(R.id.fav_star_btn).setOnClickListener {
            val current = result
            if (current != null) {
                saveFavorite(current.formula, molarMassText(current))
                loadFavorites()
            } else {
                ToastUtil.showToast(this, getString(R.string.calculator_needs_compound))
            }
        }
    }

    private fun inputController() {
        findViewById<EditText>(R.id.edit_text_cal).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) {
                formatChemicalFormula(s)
                calculate(s.toString())
            }
        })
    }

    /** Lowers the counts, in place: replacing the text would throw the cursor to the end while editing. */
    private fun formatChemicalFormula(editable: Editable) {
        editable.getSpans(0, editable.length, SubscriptSpan::class.java).forEach(editable::removeSpan)
        COUNT.findAll(editable).forEach { count ->
            editable.setSpan(SubscriptSpan(), count.range.first, count.range.last + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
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

    /** What the input says now; null while it is empty or cannot be read. */
    private var result: FormulaResult? = null

    private fun molarMassText(of: FormulaResult) = IncludedElementsAdapter.rounded(of.molarMass, 5) + " (g/mol)"

    private fun calculate(input: String) {
        val current = ChemistryMath.compoundMass(input) { elements[it]?.first }
        result = current

        findViewById<TextView>(R.id.out_text).text = when {
            input.isBlank() -> getString(R.string.calculator_default_value)
            current == null -> "— (g/mol)"
            else -> molarMassText(current)
        }
        findViewById<TextView>(R.id.hint_calc_text).visibility = if (current == null) View.VISIBLE else View.GONE
        findViewById<RecyclerView>(R.id.inc_weight_list).visibility = if (current == null) View.GONE else View.VISIBLE

        includedElementsAdapter.updateElements(current?.parts.orEmpty().map { part ->
            val (weight, name) = elements.getValue(part.symbol)
            IncludedElementsAdapter.Item(part.symbol, name, weight, part.count, part.percent)
        })
    }

    // Favourites live in FavoritesStore, which keeps them where this screen always has (the
    // "favorites" StringSet in CalculatorPrefs) and syncs them for PRO users.

    private fun saveFavorite(compound: String, molarWeight: String) {
        FavoritesStore.save(this, FavoriteKind.COMPOUND, compound, molarWeight)
    }

    private fun removeFavorite(compound: String) {
        FavoritesStore.remove(this, FavoriteKind.COMPOUND, compound)
        loadFavorites()
    }

    private fun loadFavorites() {
        val favoriteCompounds = FavoritesStore.entries(this, FavoriteKind.COMPOUND)
            .map { (compound, molarWeight) -> FavoriteCompound(compound, molarWeight) }
        favoriteCompoundsAdapter.updateCompounds(favoriteCompounds)
    }

    /** A sync brought changes from another device; show them if this screen is open. */
    private val favoritesChanged: (FavoriteKind) -> Unit = { kind ->
        if (kind == FavoriteKind.COMPOUND) loadFavorites()
    }

    override fun onResume() {
        super.onResume()
        FavoritesStore.addListener(favoritesChanged)
        FavoritesSyncManager.sync(this)
    }

    override fun onPause() {
        FavoritesStore.removeListener(favoritesChanged)
        super.onPause()
    }

    private fun copyToClipboard(compound: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Compound Formula", compound)
        clipboard.setPrimaryClip(clip)
        ToastUtil.showToast(this, getString(R.string.copied_text))
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        val params = titleBar.container.layoutParams as ViewGroup.LayoutParams
        params.height = top + resources.getDimensionPixelSize(R.dimen.title_bar)
        titleBar.container.layoutParams = params

        val params2 = findViewById<TextView>(R.id.calculator_title_downstate).layoutParams as ViewGroup.MarginLayoutParams
        params2.topMargin = top + resources.getDimensionPixelSize(R.dimen.title_bar) + resources.getDimensionPixelSize(R.dimen.header_down_margin)
        findViewById<TextView>(R.id.calculator_title_downstate).layoutParams = params2
    }

    private fun updateStats() {
        val statistics = java.util.ArrayList<Statistics>()
        StatisticsModel.getList(this, statistics)
        val stat2 = statistics.find { it.id == 2 } //calculation stat
        stat2?.incrementProgress(this, 1)
    }
}