package com.jlindemann.science.activities

import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.jlindemann.science.R
import com.jlindemann.science.ai.data.FormulaText

data class FavoriteCompound(val compound: String, val molarWeight: String)

class FavoriteCompoundsAdapter(
    private val onRemove: (String) -> Unit,
    private val onCopy: (String) -> Unit,
    /** Puts a saved compound back into the calculator, as the balancer and the unit converter do. */
    private val onRestore: (String) -> Unit
) : RecyclerView.Adapter<FavoriteCompoundsAdapter.ViewHolder>() {

    private val compounds = mutableListOf<FavoriteCompound>()

    /** Where a formula too long for one line may break: after a count, so that none starts a line. */
    private val afterCount = Regex("(?<=[\u2080-\u2089])(?=[A-Za-z(\\[])")

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val compoundTextView: TextView = itemView.findViewById(R.id.compound_text)
        val molarWeightTextView: TextView = itemView.findViewById(R.id.molar_weight_text)
        val optionsButton: TextView= itemView.findViewById(R.id.options_btn)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_favorite_compound, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val compound = compounds[position]
        holder.compoundTextView.text = FormulaText.format(compound.compound).replace(afterCount, "\u200B")
        holder.molarWeightTextView.text = compound.molarWeight
        holder.itemView.setOnClickListener { onRestore(compound.compound) }

        holder.optionsButton.setOnClickListener {
            val popupMenu = PopupMenu(holder.itemView.context, holder.optionsButton)
            popupMenu.menuInflater.inflate(R.menu.favorite_compound_menu, popupMenu.menu)
            popupMenu.setOnMenuItemClickListener { item: MenuItem ->
                when (item.itemId) {
                    R.id.action_copy -> {
                        onCopy(compound.compound)
                        true
                    }
                    R.id.action_remove -> {
                        onRemove(compound.compound)
                        true
                    }
                    else -> false
                }
            }
            popupMenu.show()
        }
    }

    override fun getItemCount(): Int = compounds.size

    fun updateCompounds(newCompounds: List<FavoriteCompound>) {
        compounds.clear()
        compounds.addAll(newCompounds)
        notifyDataSetChanged()
    }
}
