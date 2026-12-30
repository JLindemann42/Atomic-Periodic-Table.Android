package com.jlindemann.science.activities.tables

import android.content.res.Configuration
import android.graphics.ColorMatrixColorFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.adapter.EquationsAdapter
import com.jlindemann.science.animations.Anim
import com.jlindemann.science.model.Equation
import com.jlindemann.science.model.EquationModel
import com.jlindemann.science.preferences.MostUsedPreference
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.utils.UnifiedTitleBarController
import com.jlindemann.science.utils.WideScreen
import java.util.*
import kotlin.collections.ArrayList

class EquationsActivity : BaseActivity(), EquationsAdapter.OnEquationClickListener  {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.EQUATIONS

    private var equationList = ArrayList<Equation>()
    var mAdapter = EquationsAdapter(equationList, this, this)

    private lateinit var titleBar: UnifiedTitleBarController

    /** The category chosen in the title bar, as the data spells it; empty for all. */
    private var category = ""

    // Back handling fields (unified pattern used across activities)
    private var backCallback: OnBackPressedCallback? = null
    private var onBackInvokedCb: android.window.OnBackInvokedCallback? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    
    private var bottomSheetBehavior: BottomSheetBehavior<View>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themePreference = ThemePreference(this)
        val themePrefValue = themePreference.getValue()

        if (themePrefValue == 100) {
            when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_NO -> { setTheme(R.style.AppTheme) }
                Configuration.UI_MODE_NIGHT_YES -> { setTheme(R.style.AppThemeDark) }
            }
        }
        if (themePrefValue == 0) { setTheme(R.style.AppTheme) }
        if (themePrefValue == 1) { setTheme(R.style.AppThemeDark) }
        setContentView(R.layout.activity_equations) //REMEMBER: Never move any function calls above this

        // Register lifecycle-aware OnBackPressedCallback (disabled by default).
        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                val consumed = handleBackPress()
                if (!consumed) {
                    // Not consumed by overlays -> fallback to default behavior.
                    isEnabled = false
                    try {
                        onBackPressedDispatcher.onBackPressed()
                    } finally {
                        // Keep disabled by default; will be enabled when overlays open.
                        isEnabled = false
                    }
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback!!)

        // Register platform OnBackInvoked callback for Android 14+ (forward gestures to dispatcher).
        // Start with interception disabled; enable when overlays appear.
        setBackInterceptionEnabled(false)

        //Add value to most used:
        val mostUsedPreference = MostUsedPreference(this)
        val mostUsedPrefValue = mostUsedPreference.getValue()
        val targetLabel = "eqe"
        val regex = Regex("($targetLabel)=(\\d\\.\\d)")
        val match = regex.find(mostUsedPrefValue)
        if (match != null) {
            val value = match.groups[2]!!.value.toDouble()
            val newValue = value + 1
            mostUsedPreference.setValue(mostUsedPrefValue.replace("$targetLabel=$value", "$targetLabel=$newValue"))
        }

        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(R.string.activity_equations_title)
        titleBar.setSearchHint(R.string.activity_formulas_search)
        titleBar.setAction(R.drawable.ic_search) {
            titleBar.showSearch()
            // Search bar shown -> enable back interception
            setBackInterceptionEnabled(true)
        }
        titleBar.searchCloseButton.setOnClickListener {
            titleBar.hideSearch()
            titleBar.searchInput.setText("")
            // closed -> update interception state
            setBackInterceptionEnabled(anyOverlayOpen())
        }
        titleBar.backButton.setOnClickListener { this.onBackPressed() }

        setupBottomSheet()
        recyclerView()

        findViewById<ConstraintLayout>(R.id.view_equ).systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    private fun setupBottomSheet() {
        val equationPanelRoot = findViewById<View>(R.id.e_inc) ?: return
        val background = findViewById<TextView>(R.id.l_background_e) ?: return
        
        bottomSheetBehavior = BottomSheetBehavior.from(equationPanelRoot)
        bottomSheetBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
        bottomSheetBehavior?.skipCollapsed = true
        
        bottomSheetBehavior?.addBottomSheetCallback(object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(bottomSheet: View, newState: Int) {
                if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                    background.visibility = View.GONE
                    background.alpha = 0f
                } else {
                    background.visibility = View.VISIBLE
                }
                setBackInterceptionEnabled(anyOverlayOpen())
            }
            override fun onSlide(bottomSheet: View, slideOffset: Float) {
                background.visibility = View.VISIBLE
                background.alpha = slideOffset.coerceAtLeast(0f) * 0.6f
            }
        })
        
        background.setOnClickListener {
            bottomSheetBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
        }

        equationPanelRoot.findViewById<View>(R.id.drag_frame_equation)?.setOnClickListener {
            bottomSheetBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
        }
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        findViewById<RecyclerView>(R.id.equ_recycler).setPadding(
            0,
            resources.getDimensionPixelSize(R.dimen.title_bar_ph) + top,
            0,
            resources.getDimensionPixelSize(R.dimen.title_bar_ph))

        val params2 = titleBar.container.layoutParams as ViewGroup.LayoutParams
        params2.height = top + resources.getDimensionPixelSize(R.dimen.title_bar_ph)
        titleBar.container.layoutParams = params2

        val searchEmptyImgPrm = findViewById<LinearLayout>(R.id.empty_search_box_equ).layoutParams as ViewGroup.MarginLayoutParams
        searchEmptyImgPrm.topMargin = top + (resources.getDimensionPixelSize(R.dimen.title_bar))
        findViewById<LinearLayout>(R.id.empty_search_box_equ).layoutParams = searchEmptyImgPrm
        
        // Handle Equation Panel insets
        findViewById<View>(R.id.scroll_equation)?.setPadding(0, 0, 0, bottom + resources.getDimensionPixelSize(R.dimen.default_padding))
    }

    private fun recyclerView() {
        val recyclerView = findViewById<RecyclerView>(R.id.equ_recycler)
        val equation = ArrayList<Equation>()

        EquationModel.getList(equation)
        recyclerView.layoutManager = WideScreen.listLayout(this)
        val adapter = EquationsAdapter(equation, this, this)
        recyclerView.adapter = adapter

        equation.sortWith(Comparator { lhs, rhs ->
            if (lhs.equationTitle < rhs.equationTitle) -1 else if (lhs.equationTitle < rhs.equationTitle) 1 else 0
        })

        adapter.notifyDataSetChanged()

        setupChips(equation, recyclerView)

        titleBar.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(
                s: CharSequence,
                start: Int,
                count: Int,
                after: Int
            ) {}
            override fun onTextChanged(
                s: CharSequence,
                start: Int,
                before: Int,
                count: Int
            ){}

            override fun afterTextChanged(s: Editable) {
                filter(s.toString(), equation, recyclerView)
            }
        })
    }

    override fun onBackPressed() {
        // Use centralized handler so gestures and hardware back behave consistently.
        if (!handleBackPress()) {
            super.onBackPressed()
        }
    }

    /** The categories of the table, as on Windows and the website. */
    private fun setupChips(list: ArrayList<Equation>, recyclerView: RecyclerView) {
        val categories = listOf(
            "General" to R.string.favorite_settings_general,
            "Mechanics" to R.string.equations_category_mechanics,
            "Thermodynamics" to R.string.favorite_settings_thermodynamics,
            "Wavelengths" to R.string.equations_category_wavelengths,
            "Electricity" to R.string.equations_category_electricity,
            "Magnetism and Induction" to R.string.equations_category_magnetism,
            "Atomic Physics" to R.string.equations_category_atomic_physics,
            "Nuclear Physics" to R.string.equations_category_nuclear_physics,
            "Theory of Relativity" to R.string.equations_category_relativity
        )
        val chips = listOf(0 to getString(R.string.geo_clear_filter)) +
            categories.mapIndexed { index, (_, title) -> index + 1 to getString(title) }

        titleBar.setCategories(chips) { id ->
            category = if (id == 0) "" else categories[id - 1].first
            filter(titleBar.searchInput.text.toString(), list, recyclerView)
        }
    }

    private fun filter(text: String, list: ArrayList<Equation>, recyclerView: RecyclerView) {
        val filteredList: ArrayList<Equation> = ArrayList()
        for (item in list) {
            if (category.isNotEmpty() && item.category.trim() != category) continue
            if (item.equationTitle.lowercase(Locale.ROOT).contains(text.lowercase(Locale.ROOT))) {
                filteredList.add(item)
            }
        }
        val handler = android.os.Handler()
        handler.postDelayed({
            if (recyclerView.adapter!!.itemCount == 0) {
                Anim.fadeIn(findViewById<LinearLayout>(R.id.empty_search_box_equ), 300)
            }
            else {
                findViewById<LinearLayout>(R.id.empty_search_box_equ).visibility = View.GONE
            }
        }, 10)
        mAdapter.filterList(filteredList)
        mAdapter.notifyDataSetChanged()
        recyclerView.adapter = EquationsAdapter(filteredList, this, this)
    }

    override fun equationClickListener(item: Equation, position: Int) {
        showInfoPanel(item.equation, item.description)
    }

    private fun showInfoPanel(title: Int, text: String) {
        findViewById<ImageView>(R.id.e_title).setImageResource(title)
        val themePreference = ThemePreference(this)
        val themePrefValue = themePreference.getValue()
        if (themePrefValue == 1) {
            findViewById<ImageView>(R.id.e_title).colorFilter = ColorMatrixColorFilter(NEGATIVE)
        }
        if (themePrefValue == 100) {
            when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> { findViewById<ImageView>(R.id.e_title).colorFilter = ColorMatrixColorFilter(NEGATIVE) }
                else -> { findViewById<ImageView>(R.id.e_title).colorFilter = null }
            }
        } else if (themePrefValue == 0) {
            findViewById<ImageView>(R.id.e_title).colorFilter = null
        }
        
        findViewById<TextView>(R.id.e_text).text = text
        
        bottomSheetBehavior?.state = BottomSheetBehavior.STATE_EXPANDED

        // Info panel shown -> enable back interception
        setBackInterceptionEnabled(true)
    }

    private fun hideInfoPanel() {
        bottomSheetBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
        // After hiding, update interception state
        setBackInterceptionEnabled(anyOverlayOpen())
    }

    private val NEGATIVE = floatArrayOf(
        -1.0f, 0f, 0f, 0f, 255f,
        0f, -1.0f, 0f, 0f, 255f,
        0f, 0f, -1.0f, 0f, 255f,
        0f, 0f, 0f, 1.0f, 0f
    )

    // Basic handler for in-activity overlays
    private fun anyOverlayOpen(): Boolean {
        val panelExpanded = bottomSheetBehavior?.state != BottomSheetBehavior.STATE_HIDDEN
        val backgroundVisible = findViewById<TextView>(R.id.l_background_e).visibility == View.VISIBLE
        val searchBarVisible = titleBar.searchRow.visibility == View.VISIBLE
        return panelExpanded || backgroundVisible || searchBarVisible
    }

    // Close overlays if visible; return true when consumed.
    private fun handleBackPress(): Boolean {
        // If info panel visible, hide it
        if (bottomSheetBehavior?.state != BottomSheetBehavior.STATE_HIDDEN) {
            bottomSheetBehavior?.state = BottomSheetBehavior.STATE_HIDDEN
            return true
        }

        // If search bar visible, close it
        if (titleBar.searchRow.visibility == View.VISIBLE) {
            titleBar.hideSearch()
            setBackInterceptionEnabled(anyOverlayOpen())
            return true
        }

        return false
    }

    /**
     * Centralized management of platform back interception for Android 14+.
     * We forward platform back invocations to the OnBackPressedDispatcher to ensure
     * gestures and hardware back buttons call the same callbacks.
     */
    private fun setBackInterceptionEnabled(enabled: Boolean) {
        // Keep OnBackPressedCallback state in sync
        backCallback?.isEnabled = enabled

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (enabled) {
                if (onBackInvokedCb == null) {
                    onBackInvokedCb = android.window.OnBackInvokedCallback {
                        uiHandler.post {
                            try {
                                onBackPressedDispatcher.onBackPressed()
                            } catch (e: Exception) {
                                val consumed = handleBackPress()
                                if (!consumed) {
                                    // fallback to finishing
                                    finish()
                                }
                            }
                        }
                    }
                    try {
                        onBackInvokedDispatcher.registerOnBackInvokedCallback(
                            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                            onBackInvokedCb!!
                        )
                    } catch (_: Exception) {
                        // ignore registration errors on some devices
                    }
                }
            } else {
                if (onBackInvokedCb != null) {
                    try {
                        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCb!!)
                    } catch (_: Exception) {
                        // ignore
                    }
                    onBackInvokedCb = null
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Cleanup back interception hooks
        backCallback?.remove()
        backCallback = null
        if (onBackInvokedCb != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCb!!)
            } catch (_: Exception) { }
            onBackInvokedCb = null
        }
    }
}