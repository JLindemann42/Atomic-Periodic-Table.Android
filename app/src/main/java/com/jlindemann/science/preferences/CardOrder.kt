package com.jlindemann.science.preferences

import android.content.Context
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import com.jlindemann.science.R

/**
 * The order of the cards on the element pages, below the overview, which always comes first.
 *
 * The ids and the standard order are the website's and the Windows app's. Kept on the device.
 */
object CardOrder {

    class Card(val id: String, @StringRes val title: Int, @IdRes val view: Int)

    val CARDS = listOf(
        Card("properties", R.string.properties, R.id.properties_inc),
        Card("temperatures", R.string.temperatures, R.id.temperatures_inc),
        Card("atomic", R.string.atomic_properties, R.id.atomic_inc),
        Card("electromagnetic", R.string.electromagnetic_properties, R.id.electromagnetic_inc),
        Card("thermodynamic", R.string.thermodynamic_properties, R.id.addition_physics),
        Card("nuclear", R.string.nuclear_properties, R.id.nuclear_inc),
        Card("hardness", R.string.hardness_properties, R.id.hardness_inc),
        Card("additional", R.string.element_more_title, R.id.more_inc),
        Card("abundance", R.string.abundance_title, R.id.abundance_inc),
        Card("uses", R.string.uses_title, R.id.uses_inc),
        Card("grid", R.string.grid_title, R.id.grid_inc),
        Card("hazard", R.string.hazard_title, R.id.hazards_inc),
        Card("others", R.string.other_title, R.id.other_inc),
    )

    private const val PREFS = "Card_Order"
    private const val ORDER = "order"

    /** The cards as the user ordered them. */
    fun cards(context: Context): List<Card> {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ORDER, null)
        val byId = CARDS.associateBy { it.id }
        return resolve(saved?.split(',').orEmpty()).map(byId::getValue)
    }

    fun save(context: Context, ids: List<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ORDER, ids.joinToString(",")).apply()
    }

    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(ORDER).apply()
    }

    /** Every card once: the saved ones first, then those the saved order does not know, such as new ones. */
    internal fun resolve(saved: List<String>): List<String> {
        val ids = CARDS.map { it.id }
        val known = saved.distinct().filter { it in ids }
        return known + ids.filter { it !in known }
    }
}
