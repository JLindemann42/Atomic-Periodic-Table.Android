package com.jlindemann.science.activities.tables

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.PaintDrawable
import android.graphics.drawable.ShapeDrawable
import android.os.Bundle
import android.os.Handler
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.RelativeLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.marginTop
import com.google.android.material.button.MaterialButton
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.model.*
import com.jlindemann.science.utils.UnifiedTitleBarController
import com.jlindemann.science.preferences.MostUsedPreference
import com.jlindemann.science.preferences.ThemePreference
import kotlin.collections.ArrayList


class phActivity : BaseActivity()  {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */
    override val chatScreen = com.jlindemann.science.ai.chat.Screens.PH

    private lateinit var titleBar: UnifiedTitleBarController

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
        setContentView(R.layout.activity_ph) //REMEMBER: Never move any function calls above this

        indicatorListener()
        findViewById<ConstraintLayout>(R.id.view_ph).systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        
        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(R.string.activity_ph_title)
        titleBar.hideAction()
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { onBackPressed() }

        val titleSurface = titleBar.container.findViewById<View>(R.id.unified_titlebar_surface)
        titleSurface.visibility = View.INVISIBLE
        titleBar.titleView.visibility = View.INVISIBLE
        titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)

        // Title Controller
        findViewById<ScrollView>(R.id.ph_scroll).viewTreeObserver
            .addOnScrollChangedListener {
                val scrollY = findViewById<ScrollView>(R.id.ph_scroll).scrollY
                if (scrollY > 150) {
                    titleSurface.visibility = View.VISIBLE
                    titleBar.titleView.visibility = View.VISIBLE
                    findViewById<TextView>(R.id.ph_title_downstate).visibility = View.INVISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.one_elevation)
                } else {
                    titleSurface.visibility = View.INVISIBLE
                    titleBar.titleView.visibility = View.INVISIBLE
                    findViewById<TextView>(R.id.ph_title_downstate).visibility = View.VISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)
                }
            }

        //Add value to most used:
        val mostUsedPreference = MostUsedPreference(this)
        val mostUsedPrefValue = mostUsedPreference.getValue()
        val targetLabel = "phi"
        val regex = Regex("($targetLabel)=(\\d\\.\\d)")
        val match = regex.find(mostUsedPrefValue)
        if (match != null) {
            val value = match.groups[2]!!.value.toDouble()
            val newValue = value + 1
            mostUsedPreference.setValue(mostUsedPrefValue.replace("$targetLabel=$value", "$targetLabel=$newValue"))
        }

        //Set-up for back button
    }

    private fun indicatorListener() {
        val indicatorList = ArrayList<Indicator>()
        IndicatorModel.getList(indicatorList)
        // Not in the shared list: a mixture turns gradually, so it has no pair of turning points.
        val universal = Indicator("universal", "6.0", "red", "7.0", "green", "8", "purple")

        val updateUi = { item: Indicator, info: Int ->
            findViewById<TextView>(R.id.acid_info).text = "pH 0–${item.acid}"
            findViewById<TextView>(R.id.neutral_info).text = "pH ${item.neutral.replace('-', '–')}"
            findViewById<TextView>(R.id.alkaline_info).text = "pH ${item.alkali}–14"
            findViewById<TextView>(R.id.ph_indicator_info).setText(info)
            updatePhColor(item)
        }

        // Initialize with first indicator
        updateUi(indicatorList[0], R.string.ph_info_bromothymol_blue)

        findViewById<com.google.android.material.chip.Chip>(R.id.bromothymol_blue_btn).setOnClickListener { updateUi(indicatorList[0], R.string.ph_info_bromothymol_blue) }
        findViewById<com.google.android.material.chip.Chip>(R.id.universal_btn).setOnClickListener { updateUi(universal, R.string.ph_info_universal) }
        findViewById<com.google.android.material.chip.Chip>(R.id.methyl_orange_btn).setOnClickListener { updateUi(indicatorList[1], R.string.ph_info_methyl_orange) }
        findViewById<com.google.android.material.chip.Chip>(R.id.congo_red_btn).setOnClickListener { updateUi(indicatorList[2], R.string.ph_info_congo_red) }
        findViewById<com.google.android.material.chip.Chip>(R.id.phenolphthalein_btn).setOnClickListener { updateUi(indicatorList[3], R.string.ph_info_phenolphthalein) }
    }

    /** The indicator's colours along the scale from pH 0 to 14: the same as on the website and Windows. */
    private fun updatePhColor(item: Indicator) {
        val stops = when (item.name) {
            "bromothymol_blue" -> listOf("#ffe600" to 0f, "#9eb22c" to 0.43f, "#88bd44" to 0.5f, "#0177a0" to 0.75f, "#0032e7" to 1f)
            "universal" -> listOf("#ff2100" to 0f, "#ffae00" to 0.25f, "#00a600" to 0.5f, "#2200ff" to 0.75f, "#7000a0" to 1f)
            "methyl_orange" -> listOf("#f63136" to 0f, "#ffff31" to 0.35f, "#ffff31" to 1f)
            "congo_red" -> listOf("#002ac1" to 0f, "#672fda" to 0.2f, "#ff0000" to 0.4f, "#ff0000" to 1f)
            else -> listOf("#cfcfcf" to 0f, "#cfcfcf" to 0.59f, "#f6528a" to 0.71f, "#f6528a" to 1f)
        }
        val colors = stops.map { Color.parseColor(it.first) }.toIntArray()
        val positions = stops.map { it.second }.toFloatArray()
        findViewById<View>(R.id.ph_bar).background = PaintDrawable().apply {
            setCornerRadius(8 * resources.displayMetrics.density)
            shaderFactory = object : ShapeDrawable.ShaderFactory() {
                override fun resize(width: Int, height: Int): Shader =
                    LinearGradient(0f, 0f, width.toFloat(), 0f, colors, positions, Shader.TileMode.CLAMP)
            }
        }
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        val paramsTitle = titleBar.container.layoutParams as ViewGroup.LayoutParams
        paramsTitle.height = top + resources.getDimensionPixelSize(R.dimen.title_bar)
        titleBar.container.layoutParams = paramsTitle

        val params2 = findViewById<TextView>(R.id.ph_title_downstate).layoutParams as ViewGroup.MarginLayoutParams
        params2.topMargin = top + resources.getDimensionPixelSize(R.dimen.title_bar)
        findViewById<TextView>(R.id.ph_title_downstate).layoutParams = params2
    }
}



