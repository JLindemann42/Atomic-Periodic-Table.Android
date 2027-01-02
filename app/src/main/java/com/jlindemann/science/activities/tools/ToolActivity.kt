package com.jlindemann.science.activities.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ContextThemeWrapper
import android.view.Menu
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.model.Statistics
import com.jlindemann.science.model.StatisticsModel
import com.jlindemann.science.preferences.MostUsedToolPreference
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.sync.FavoriteKind
import com.jlindemann.science.sync.FavoritesStore
import com.jlindemann.science.sync.FavoritesSyncManager
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.ToastUtil
import com.jlindemann.science.utils.ToolText
import com.jlindemann.science.utils.UnifiedTitleBarController

/**
 * What the calculators have in common: the page, the star in the title bar and the favorites. The result stands in a
 * panel at the top, what it is made of follows, and on a wide window the two stand side by side. The website and the
 * iOS and Windows apps have the same pages.
 */
abstract class ToolActivity(
    @param:LayoutRes private val layout: Int,
    @param:StringRes private val title: Int,
    /** The tool's name in [MostUsedToolPreference]. */
    private val counter: String,
    private val kind: FavoriteKind,
) : BaseActivity() {

    private lateinit var titleBar: UnifiedTitleBarController
    private var hasPro = false
    private var savedItems: List<Pair<String, String>> = emptyList()

    protected val wide get() = resources.configuration.screenWidthDp >= TWO_COLUMNS_FROM

    /** What the star saves, as the store keeps it; null while there is no result. */
    protected abstract fun current(): Pair<String, String>?

    /** A saved item as it is shown, or null for one this version can't read. */
    protected abstract fun describe(key: String, value: String): Saved?

    protected class Saved(val title: String, val detail: String?, val copy: String, val restore: () -> Unit)

    /** Two columns use the whole window. */
    override fun pageScroll(): ViewGroup? = if (wide) null else super.pageScroll()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        when (ThemePreference(this).getValue()) {
            0 -> setTheme(R.style.AppTheme)
            1 -> setTheme(R.style.AppThemeDark)
            100 -> setTheme(if (night) R.style.AppThemeDark else R.style.AppTheme)
        }

        setContentView(R.layout.activity_tool)
        layoutInflater.inflate(layout, findViewById(R.id.tool_page), true)
        findViewById<View>(R.id.view_tool).systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (wide) standSideBySide()

        titleController()
        bumpMostUsed()

        hasPro = EntitlementManager.hasAnyPro(this)
        findViewById<TextView>(R.id.tool_saved_heading).text = label(R.string.calc_favorites)
        findViewById<View>(R.id.tool_pro_button).setOnClickListener { goToProPage() }
        if (hasPro) {
            titleBar.setAction(R.drawable.ic_star) { toggleSaved() }
            titleBar.actionButton.contentDescription = label(R.string.unit_add_favorite)
        } else {
            titleBar.hideAction()
        }

        onToolCreated()
        loadSaved()
    }

    /** Fill in the page; the favorites are read after it. */
    protected abstract fun onToolCreated()

    private fun standSideBySide() {
        findViewById<LinearLayout>(R.id.tool_columns).orientation = LinearLayout.HORIZONTAL
        for ((id, outer) in listOf(R.id.tool_main to false, R.id.tool_side to true)) {
            findViewById<View>(id).updateLayoutParams<LinearLayout.LayoutParams> {
                width = 0
                weight = 1f
                if (outer) marginStart = dp(24)
            }
        }
    }

    private fun titleController() {
        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(title)
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { onBackPressed() }

        val headline = findViewById<TextView>(R.id.tool_title_downstate)
        headline.setText(title)
        val scroll = findViewById<ScrollView>(R.id.tool_scroll)
        fun update() {
            val raised = scroll.scrollY > 150
            titleBar.setSurfaceVisible(raised)
            titleBar.titleView.visibility = if (raised) View.VISIBLE else View.INVISIBLE
            headline.visibility = if (raised) View.INVISIBLE else View.VISIBLE
        }
        update()
        scroll.viewTreeObserver.addOnScrollChangedListener { update() }
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        val bar = resources.getDimensionPixelSize(R.dimen.title_bar)
        titleBar.container.updateLayoutParams { height = top + bar }
        findViewById<View>(R.id.tool_title_downstate).updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = top + bar + resources.getDimensionPixelSize(R.dimen.header_down_margin)
        }
    }

    private fun bumpMostUsed() {
        val preference = MostUsedToolPreference(this)
        val saved = preference.getValue()
        val match = Regex("($counter)=(\\d+\\.\\d+)").find(saved)
        preference.setValue(
            if (match == null) "$saved $counter=1.0"
            else saved.replace(match.value, "$counter=${match.groupValues[2].toDouble() + 1}")
        )
    }

    /** One more calculation in the user's statistics. */
    protected fun countCalculation() {
        val statistics = ArrayList<Statistics>()
        StatisticsModel.getList(this, statistics)
        statistics.find { it.id == 2 }?.incrementProgress(this, 1)
    }

    // ---- Favorites -----------------------------------------------------------------------------

    private fun toggleSaved() {
        val (key, value) = current() ?: return
        if (savedItems.any { it.first == key }) FavoritesStore.remove(this, kind, key)
        else FavoritesStore.save(this, kind, key, value)
        loadSaved()
    }

    /** Call when the result has changed. */
    protected fun updateStar() {
        if (!hasPro) return
        val key = current()?.first
        val saved = key != null && savedItems.any { it.first == key }
        titleBar.actionButton.apply {
            isEnabled = key != null
            alpha = if (key != null) 1f else 0.38f
            setIconResource(if (saved) R.drawable.ic_star_filled else R.drawable.ic_star)
            iconTint = ColorStateList.valueOf(
                color(if (saved) androidx.appcompat.R.attr.colorPrimary else com.google.android.material.R.attr.colorOnSurface)
            )
            ViewCompat.setStateDescription(this, if (saved) label(R.string.calc_favorites) else null)
            isSelected = saved
        }
    }

    private fun loadSaved() {
        savedItems = if (hasPro) FavoritesStore.entries(this, kind).asReversed() else emptyList()
        updateStar()

        val shown = savedItems.mapNotNull { (key, value) -> describe(key, value)?.let { key to it } }
        val chips = findViewById<ChipGroup?>(R.id.tool_chips)
        val rows = findViewById<LinearLayout>(R.id.tool_saved_rows)
        chips?.removeAllViews()
        chips?.isVisible = shown.isNotEmpty()
        rows.removeAllViews()
        for ((key, item) in shown) {
            if (chips != null) {
                chips.addView(chip(item.title, item.restore).apply {
                    setOnLongClickListener { openMenu(it, key, item); true }
                })
            } else {
                val row = addRow(rows, item.title, item.detail)
                row.setOnClickListener { item.restore() }
                row.setOnLongClickListener { openMenu(it, key, item); true }
                makeTappable(row)
                row.findViewById<View>(R.id.row_menu).apply {
                    isVisible = true
                    contentDescription = "${getString(R.string.label_remove)}, ${getString(android.R.string.copy)}"
                    setOnClickListener { openMenu(it, key, item) }
                }
            }
        }

        // With chips under the result the list at the end is only there to say why it is empty.
        findViewById<View>(R.id.tool_saved).isVisible = shown.isEmpty() || chips == null
        findViewById<TextView>(R.id.tool_saved_note).apply {
            isVisible = shown.isEmpty()
            setText(if (hasPro) R.string.calc_no_favorites else R.string.calc_no_pro_text)
        }
        findViewById<View>(R.id.tool_pro_button).isVisible = !hasPro
    }

    private fun openMenu(anchor: View, key: String, item: Saved) {
        val menu = PopupMenu(ContextThemeWrapper(this, R.style.ThemeOverlay_Science_Tool_Menu), anchor)
        menu.menu.add(Menu.NONE, 0, 0, android.R.string.copy)
        menu.menu.add(Menu.NONE, 1, 1, R.string.label_remove)
        menu.setOnMenuItemClickListener {
            if (it.itemId == 0) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(item.title, item.copy))
                // From Android 13 the system shows what was copied itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) ToastUtil.showToast(this, getString(R.string.copied_text))
            } else {
                FavoritesStore.remove(this, kind, key)
                loadSaved()
            }
            true
        }
        menu.show()
    }

    /** A sync brought changes from another device; show them if this screen is open. */
    private val favoritesChanged: (FavoriteKind) -> Unit = { if (it == kind) loadSaved() }

    override fun onResume() {
        super.onResume()
        FavoritesStore.addListener(favoritesChanged)
        FavoritesSyncManager.sync(this)
    }

    override fun onPause() {
        FavoritesStore.removeListener(favoritesChanged)
        super.onPause()
    }

    // ---- Views ---------------------------------------------------------------------------------

    protected fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    protected fun color(attribute: Int): Int = MaterialColors.getColor(this, attribute, 0)

    /** "Pressure (P):" as "Pressure". */
    protected fun label(@StringRes id: Int): String = ToolText.label(getString(id))

    protected fun chip(text: String, onClick: () -> Unit): Chip =
        (layoutInflater.inflate(R.layout.item_tool_chip, null) as Chip).apply {
            this.text = text
            isCheckable = false
            setOnClickListener { onClick() }
        }

    /** A button that empties [field], there while it holds anything. */
    protected fun clearButton(field: EditText) {
        val button = findViewById<View>(R.id.tool_clear)
        button.setOnClickListener { field.setText("") }
        field.doAfterTextChanged { button.isVisible = !it.isNullOrEmpty() }
    }

    /** A large number has to fit in its field; the results size themselves. */
    protected fun fitNumber(field: EditText, largest: Float) {
        field.textSize = largest * when (field.length()) {
            in 0..7 -> 1f
            in 8..10 -> 0.75f
            else -> 0.55f
        }
    }

    protected fun makeTappable(view: View) {
        val ripple = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
        view.foreground = androidx.core.content.ContextCompat.getDrawable(this, ripple.resourceId)
    }

    /** A menu with [units] on [button], which shows the chosen one. */
    protected fun unitMenu(button: TextView, units: List<String>, onChosen: (Int) -> Unit) {
        button.setOnClickListener {
            val menu = PopupMenu(ContextThemeWrapper(this, R.style.ThemeOverlay_Science_Tool_Menu), button)
            units.forEachIndexed { i, unit -> menu.menu.add(Menu.NONE, i, i, unit) }
            menu.setOnMenuItemClickListener { onChosen(it.itemId); true }
            menu.show()
        }
    }

    /** One line of a card: what it is on the left and how much on the right. */
    protected fun addRow(into: LinearLayout, name: String, detail: String? = null, value: String? = null, valueDetail: String? = null): View {
        val row = layoutInflater.inflate(R.layout.item_tool_row, into, false)
        fun fill(id: Int, text: String?) = row.findViewById<TextView>(id).run {
            isVisible = text != null
            this.text = text
        }
        fill(R.id.row_name, name)
        fill(R.id.row_detail, detail)
        fill(R.id.row_value, value)
        fill(R.id.row_value_detail, valueDetail)
        row.findViewById<View>(R.id.row_end).isVisible = value != null
        into.addView(row)
        return row
    }

    /** The element's symbol at the start of a row, in the colour its part of the bar has. */
    protected fun addTile(row: View, symbol: String, index: Int) = row.findViewById<TextView>(R.id.row_tile).run {
        isVisible = true
        text = symbol
        paint(this, index, dp(14).toFloat())
    }

    /** Three shades of the app's blue in turn, as on the website and iOS. */
    protected fun paint(view: TextView, index: Int, radius: Float) {
        val dark = !MaterialColors.isColorLight(color(R.attr.backgroundColor))
        val (background, text) = (if (dark) SHARES_DARK else SHARES_LIGHT)[index % 3]
        view.background = GradientDrawable().apply {
            setColor(background.toInt())
            cornerRadius = radius
        }
        view.setTextColor(text.toInt())
        view.gravity = Gravity.CENTER
    }

    private companion object {
        /** The same limit as on the other platforms. */
        const val TWO_COLUMNS_FROM = 760

        val SHARES_LIGHT = listOf(0xFF0B3F8F to 0xFFFFFFFF, 0xFF8DB7F5 to 0xFF00184A, 0xFF1C73E8 to 0xFFFFFFFF)
        val SHARES_DARK = listOf(0xFFC9DCFF to 0xFF00184A, 0xFF3A66B8 to 0xFFFFFFFF, 0xFF85AEEF to 0xFF00184A)
    }
}
