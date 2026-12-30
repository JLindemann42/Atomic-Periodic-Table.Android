package com.jlindemann.science.activities

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.jlindemann.science.R
import java.math.BigDecimal
import java.math.RoundingMode

class IncludedElementsAdapter : RecyclerView.Adapter<IncludedElementsAdapter.ElementViewHolder>() {

    /** One element of the compound: its atomic weight, how many atoms of it, and its share of the mass. */
    data class Item(val symbol: String, val name: String, val weight: Double, val count: Int, val percent: Double)

    private val elements = mutableListOf<Item>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ElementViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_included_element, parent, false)
        return ElementViewHolder(view)
    }

    override fun onBindViewHolder(holder: ElementViewHolder, position: Int) {
        val item = elements[position]
        holder.elementName.text = item.symbol
        holder.atomicWeight.text = rounded(item.weight, 3) + if (item.count != 1) " × ${item.count}" else ""
        holder.elementPercentage.text = rounded(item.percent, 2) + "%"
        holder.elementFullName.text = item.name
    }

    override fun getItemCount(): Int = elements.size

    fun updateElements(newElements: List<Item>) {
        elements.clear()
        elements.addAll(newElements)
        notifyDataSetChanged()
    }

    companion object {
        /** A number with at most [decimals] decimals and no trailing zeros, as on the website and Windows. */
        fun rounded(value: Double, decimals: Int): String =
            BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP).let { if (it.signum() == 0) "0" else it.stripTrailingZeros().toPlainString() }
    }

    class ElementViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val elementName: TextView = itemView.findViewById(R.id.ic_element)
        val atomicWeight: TextView = itemView.findViewById(R.id.element_molar_weight)
        val elementPercentage: TextView = itemView.findViewById(R.id.percent_element)
        val elementFullName: TextView = itemView.findViewById(R.id.element_name_cal)
    }
}