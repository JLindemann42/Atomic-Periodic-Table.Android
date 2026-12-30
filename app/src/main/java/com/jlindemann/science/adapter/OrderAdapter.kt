package com.jlindemann.science.adapter

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import com.ernestoyaquello.dragdropswiperecyclerview.DragDropSwipeAdapter
import com.jlindemann.science.R
import com.jlindemann.science.preferences.CardOrder

/**
 * The element cards in their order, dragged by the handle.
 *
 * @param onMove moves a card for TalkBack, which has "move up" and "move down" instead of dragging
 */
class OrderAdapter(
    cards: List<CardOrder.Card>,
    private val onMove: (from: Int, to: Int) -> Unit,
) : DragDropSwipeAdapter<CardOrder.Card, OrderAdapter.ViewHolder>(cards) {

    class ViewHolder(itemView: View) : DragDropSwipeAdapter.ViewHolder(itemView) {
        val title: TextView = itemView.findViewById(R.id.title_order)
        val handle: ImageView = itemView.findViewById(R.id.handle_order)
        val actions = mutableListOf<Int>()
    }

    override fun getViewHolder(itemLayout: View) = ViewHolder(itemLayout)

    override fun onBindViewHolder(item: CardOrder.Card, viewHolder: ViewHolder, position: Int) {
        val title = viewHolder.title
        val name = title.context.getString(item.title)
        title.text = name

        viewHolder.actions.forEach { ViewCompat.removeAccessibilityAction(title, it) }
        viewHolder.actions.clear()
        fun action(label: Int, step: Int) {
            viewHolder.actions += ViewCompat.addAccessibilityAction(title, title.context.getString(label, name)) { _, _ ->
                val from = dataSet.indexOf(item)
                val to = from + step
                if (from >= 0 && to in dataSet.indices) onMove(from, to)
                true
            }
        }
        action(R.string.move_name_up, -1)
        action(R.string.move_name_down, 1)
    }

    override fun getViewToTouchToStartDraggingItem(item: CardOrder.Card, viewHolder: ViewHolder, position: Int): View =
        viewHolder.handle
}
