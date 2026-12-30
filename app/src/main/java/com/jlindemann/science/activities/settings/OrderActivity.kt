package com.jlindemann.science.activities.settings

import android.content.res.Configuration
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import com.ernestoyaquello.dragdropswiperecyclerview.DragDropSwipeRecyclerView
import com.ernestoyaquello.dragdropswiperecyclerview.listener.OnItemDragListener
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.adapter.OrderAdapter
import com.jlindemann.science.preferences.CardOrder
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.utils.UnifiedTitleBarController

/** The order of the cards on the element pages. */
class OrderActivity : BaseActivity()  {
    private lateinit var adapter: OrderAdapter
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
        setContentView(R.layout.activity_order_settings_page) //REMEMBER: Never move any function calls above this
        adapter = OrderAdapter(CardOrder.cards(this)) { from, to ->
            show(adapter.dataSet.toMutableList().apply { add(to, removeAt(from)) })
            save()
        }
        val list = findViewById<DragDropSwipeRecyclerView>(R.id.ord_recycler)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        list.orientation = DragDropSwipeRecyclerView.ListOrientation.VERTICAL_LIST_WITH_VERTICAL_DRAGGING
        // Every card stays in the list, so none can be swiped away
        list.disableSwipeDirection(DragDropSwipeRecyclerView.ListOrientation.DirectionFlag.LEFT)
        list.disableSwipeDirection(DragDropSwipeRecyclerView.ListOrientation.DirectionFlag.RIGHT)
        list.dragListener = onItemDragListener
        findViewById<View>(R.id.order_reset).setOnClickListener {
            CardOrder.reset(this)
            show(CardOrder.cards(this))
        }

        findViewById<ConstraintLayout>(R.id.view_ord).systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(R.string.settings_order_title)
        titleBar.hideAction()
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { onBackPressed() }
    }

    private fun show(cards: List<CardOrder.Card>) {
        adapter.dataSet = cards
    }

    private fun save() = CardOrder.save(this, adapter.dataSet.map { it.id })

    private val onItemDragListener = object : OnItemDragListener<CardOrder.Card> {
        override fun onItemDragged(previousPosition: Int, newPosition: Int, item: CardOrder.Card) {}

        override fun onItemDropped(initialPosition: Int, finalPosition: Int, item: CardOrder.Card) = save()
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        findViewById<DragDropSwipeRecyclerView>(R.id.ord_recycler).setPadding(
            0,
            resources.getDimensionPixelSize(R.dimen.title_bar) + resources.getDimensionPixelSize(R.dimen.margin_space) + top,
            0,
            0)
        findViewById<View>(R.id.order_reset).updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = resources.getDimensionPixelSize(R.dimen.margin_space) + bottom
        }

        val params2 = titleBar.container.layoutParams as ViewGroup.LayoutParams
        params2.height = top + resources.getDimensionPixelSize(R.dimen.title_bar)
        titleBar.container.layoutParams = params2
    }
}
