package com.jlindemann.science.activities.settings

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.animations.TitleBarAnimator
import com.jlindemann.science.preferences.*
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.UnifiedTitleBarController

class FavoritePageActivity : BaseActivity() {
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
        setContentView(R.layout.activity_favorite_settings_page)

        findViewById<ConstraintLayout>(R.id.viewf).systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(R.string.settings_favorite_title)
        titleBar.hideAction()
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { onBackPressed() }

        // Title Controller with animated visibility
        val titleSurface = titleBar.container.findViewById<View>(R.id.unified_titlebar_surface)
        titleSurface.visibility = View.INVISIBLE
        titleBar.titleView.visibility = View.INVISIBLE
        titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)
        findViewById<ScrollView>(R.id.fav_set_scroll).viewTreeObserver
            .addOnScrollChangedListener(object : ViewTreeObserver.OnScrollChangedListener {
                private var isTitleVisible = false // Track animation state

                override fun onScrollChanged() {
                    val scrollY = findViewById<ScrollView>(R.id.fav_set_scroll).scrollY
                    val threshold = 150

                    val titleColorBackground = titleSurface
                    val titleText = titleBar.titleView
                    val titleDownstateText = findViewById<TextView>(R.id.favorite_set_title_downstate)
                    val titleBackground = titleBar.container

                    if (scrollY > threshold) {
                        if (!isTitleVisible) {
                            TitleBarAnimator.animateVisibility(titleColorBackground, true, visibleAlpha = 0.11f)
                            TitleBarAnimator.animateVisibility(titleText, true)
                            TitleBarAnimator.animateVisibility(titleDownstateText, false)
                            titleBackground.elevation = resources.getDimension(R.dimen.one_elevation)
                            isTitleVisible = true
                        }
                    } else {
                        if (isTitleVisible) {
                            TitleBarAnimator.animateVisibility(titleColorBackground, false)
                            TitleBarAnimator.animateVisibility(titleText, false)
                            TitleBarAnimator.animateVisibility(titleDownstateText, true)
                            titleBackground.elevation = resources.getDimension(R.dimen.zero_elevation)
                            isTitleVisible = false
                        }
                    }
                }
            })
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
            val params = titleBar.container.layoutParams as ViewGroup.LayoutParams
            params.height = top + resources.getDimensionPixelSize(R.dimen.title_bar)
            titleBar.container.layoutParams = params

            val params2 = findViewById<TextView>(R.id.favorite_set_title_downstate).layoutParams as ViewGroup.MarginLayoutParams
            params2.topMargin = top + resources.getDimensionPixelSize(R.dimen.title_bar)
            findViewById<TextView>(R.id.favorite_set_title_downstate).layoutParams = params2
    }

    /** Every property the bar can show, by section, ticked when it does. */
    private fun setupProperties() {
        val chosen = FavoriteBar.keys(this).toMutableSet()
        val pro = EntitlementManager.hasAnyPro(this)
        val groups = findViewById<LinearLayout>(R.id.favorite_groups)
        groups.removeAllViews()

        for ((title, keys) in FavoriteBar.GROUPS) {
            val group = layoutInflater.inflate(R.layout.item_favorite_group, groups, false)
            group.findViewById<TextView>(R.id.favorite_group_title).setText(title)
            val rows = group.findViewById<LinearLayout>(R.id.favorite_group_rows)

            for (property in keys.mapNotNull(FavoriteBar::property)) {
                val row = layoutInflater.inflate(R.layout.row_favorite_setting, rows, false)
                val label = getString(property.label).trimEnd(':', '：', ' ')
                row.findViewById<TextView>(R.id.favorite_setting_label).text = label
                val check = row.findViewById<CheckBox>(R.id.favorite_setting_check)

                if (property.pro && !pro) {
                    check.visibility = View.GONE
                    row.findViewById<View>(R.id.favorite_setting_lock).visibility = View.VISIBLE
                    row.contentDescription = label + ", " + getString(R.string.requires_pro)
                    row.setOnClickListener { startActivity(Intent(this, ProActivity::class.java)) }
                } else {
                    check.contentDescription = label
                    check.isChecked = property.key in chosen
                    check.setOnCheckedChangeListener { _, isChecked ->
                        if (isChecked) chosen += property.key else chosen -= property.key
                        FavoriteBar.choose(this, chosen)
                    }
                    row.setOnClickListener { check.toggle() }
                    // The checkbox speaks for the row
                    row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }
                rows.addView(row)
            }
            groups.addView(group)
        }
    }

    override fun onResume() {
        super.onResume()
        // PRO may have been bought, or another device's choice arrived
        setupProperties()
    }
}
