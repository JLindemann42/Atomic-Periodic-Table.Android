package com.jlindemann.science.preferences

import android.content.Context
import androidx.annotation.StringRes
import com.jlindemann.science.R
import com.jlindemann.science.sync.FavoriteBarChoice
import com.jlindemann.science.sync.FavoritesSyncManager

/**
 * The favorite bar: the properties pinned above an element's overview.
 *
 * The keys, their order and the groups are the Windows app's and the website's, since the choice is
 * one list shared by all three (`users/{uid}.favoriteBar`). Renaming a key forks it.
 */
object FavoriteBar {

    /** @param field the element data's own name for it */
    class Property(val key: String, @StringRes val label: Int, val field: String, val pro: Boolean = false)

    val PROPERTIES = listOf(
        Property("AtomicNumber", R.string.atomic_number, "element_atomic_number"),
        Property("ElementAtomicWeight", R.string.atomic_weight, "element_atomicmass"),
        Property("ElementDensity", R.string.density, "element_density"),
        Property("ElementElectronegativity", R.string.electronegativity, "element_electronegativty"),
        Property("ElementBlock", R.string.block, "element_block"),
        Property("BoilingPointCelsius", R.string.boiling_point_celsius, "element_boiling_celsius"),
        Property("BoilingPointKelvin", R.string.boiling_point_kelvin, "element_boiling_kelvin"),
        Property("BoilingPointFahrenheit", R.string.boiling_point_fahrenheit, "element_boiling_fahrenheit"),
        Property("MeltingPointCelsius", R.string.melting_point_celsius, "element_melting_celsius"),
        Property("MeltingPointKelvin", R.string.melting_point_kelvin, "element_melting_kelvin"),
        Property("MeltingPointFahrenheit", R.string.melting_point_fahrenheit, "element_melting_fahrenheit"),
        Property("Phase", R.string.phase_stp, "element_phase"),
        Property("Radioactive", R.string.radioactive, "radioactive"),
        Property("ElementGroup", R.string.ai_group, "element_group"),
        Property("ElementAppearance", R.string.appearance, "element_appearance"),
        Property("ElectronConfiguration", R.string.electron_configuration_colon, "element_electron_config"),
        Property("IonCharge", R.string.ion_charge_colon, "element_ion_charge"),
        Property("IonizationEnergies", R.string.ion, "element_ionization_energy1"),
        Property("AtomicRadiusEmpirical", R.string.atomic_radius_empirical_colon, "element_atomic_radius_e"),
        Property("AtomicRadiusCalculated", R.string.atomic_radius_calculated_colon, "element_atomic_radius"),
        Property("CovalentRadius", R.string.covalent_radius_colon, "element_covalent_radius"),
        Property("VanDerWallsRadius", R.string.van_der_waals_radius_colon, "element_van_der_waals"),
        Property("ElectricalType", R.string.electrical_type, "electrical_type"),
        Property("ElectricalResistivity", R.string.electrical_resistivity, "resistivity"),
        Property("MagneticType", R.string.magnetic_type, "magnetic_type"),
        Property("SuperconductingPoint", R.string.superconducting_point, "superconducting_point"),
        Property("FusionHeat", R.string.fusion_heat, "element_fusion_heat"),
        Property("SpecificHeatCapacity", R.string.specific_heat_capacity, "element_specific_heat_capacity"),
        Property("VaporizationHeat", R.string.vaporization_heat, "element_vaporization_heat"),
        Property("NeutronCrossSectional", R.string.neutron_cross_sectional, "neutron_cross_sectional"),
        Property("MohsHardness", R.string.mohs_hardness, "mohs_hardness", pro = true),
        Property("VickersHardness", R.string.vickers_hardness, "vickers_hardness", pro = true),
        Property("BrinellHardness", R.string.brinell_hardness, "brinell_hardness", pro = true),
        Property("CASNumber", R.string.cas_number, "cas_number"),
        Property("EGNumber", R.string.eg_number, "eg_number"),
    )

    private val byKey = PROPERTIES.associateBy { it.key }

    /** The sections of the settings page. */
    val GROUPS: List<Pair<Int, List<String>>> = listOf(
        R.string.favorite_settings_general to listOf(
            "AtomicNumber", "ElementAtomicWeight", "Phase", "ElementElectronegativity", "ElementDensity", "ElementBlock", "ElementGroup", "ElementAppearance"
        ),
        R.string.favorite_settings_temperatures to listOf(
            "BoilingPointKelvin", "BoilingPointCelsius", "BoilingPointFahrenheit", "MeltingPointKelvin", "MeltingPointCelsius", "MeltingPointFahrenheit"
        ),
        R.string.atomic_properties to listOf(
            "ElectronConfiguration", "IonCharge", "IonizationEnergies", "AtomicRadiusEmpirical", "AtomicRadiusCalculated", "CovalentRadius", "VanDerWallsRadius"
        ),
        R.string.electromagnetic_properties to listOf(
            "ElectricalType", "ElectricalResistivity", "MagneticType", "SuperconductingPoint"
        ),
        R.string.thermodynamic_properties to listOf(
            "FusionHeat", "SpecificHeatCapacity", "VaporizationHeat"
        ),
        R.string.nuclear_properties to listOf(
            "Radioactive", "NeutronCrossSectional"
        ),
        R.string.hardness_properties to listOf(
            "MohsHardness", "VickersHardness", "BrinellHardness"
        ),
        R.string.other_title to listOf(
            "CASNumber", "EGNumber"
        ),
    )

    val DEFAULTS = listOf("ElementAtomicWeight", "ElementElectronegativity", "Phase", "ElementDensity")

    private const val PREFS = "Favorite_Bar"
    private const val KEYS = "keys"
    private const val UPDATED_AT = "updated_at"

    fun property(key: String): Property? = byKey[key]

    /** What the bar shows, in order. */
    fun keys(context: Context): List<String> = stored(context)?.keys ?: DEFAULTS

    /**
     * What the user has chosen, or null when they never have. That is not the same as choosing the
     * defaults: a device without a choice takes the account's instead of overwriting it.
     */
    fun stored(context: Context): FavoriteBarChoice? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val keys = prefs.getString(KEYS, null) ?: return legacy(context)
        return FavoriteBarChoice(keys.split(',').filter { it.isNotEmpty() }, prefs.getLong(UPDATED_AT, 0L))
    }

    /** Keep a choice made on this device, and share it. */
    fun choose(context: Context, keys: Collection<String>) {
        store(context, FavoriteBarChoice(arrange(keys), System.currentTimeMillis()))
        FavoritesSyncManager.requestSync(context)
    }

    /** Keep a choice as it is, from a sync. */
    internal fun store(context: Context, choice: FavoriteBarChoice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEYS, choice.keys.joinToString(","))
            .putLong(UPDATED_AT, choice.updatedAt)
            .apply()
    }

    /** In the order of [PROPERTIES]. Keys from a newer version are kept, at the end. */
    fun arrange(keys: Collection<String>): List<String> =
        PROPERTIES.map { it.key }.filter { it in keys } + keys.filter { it !in byKey }.distinct()

    // ---- The preferences from before the bar was one list ---------------------------------------

    /** One old preference: a file with one number in it, 1 when the property is shown. */
    private class Legacy(val name: String, val default: Int = 0, val key: (degree: Int) -> String)

    private val LEGACY = listOf(
        Legacy("Molar", 1) { "ElementAtomicWeight" },
        Legacy("Phase", 1) { "Phase" },
        Legacy("Electronegativity", 1) { "ElementElectronegativity" },
        Legacy("Density") { "ElementDensity" },
        Legacy("Boiling") { "BoilingPoint" + UNITS.getOrElse(it) { "Kelvin" } },
        Legacy("Melting") { "MeltingPoint" + UNITS.getOrElse(it) { "Kelvin" } },
        Legacy("Radius_Emp") { "AtomicRadiusEmpirical" },
        Legacy("Radius_Cal") { "AtomicRadiusCalculated" },
        Legacy("Radius_Covalent") { "CovalentRadius" },
        Legacy("Radius_Van") { "VanDerWallsRadius" },
        Legacy("Specific_Heat") { "SpecificHeatCapacity" },
        Legacy("Fusion_Heat") { "FusionHeat" },
        Legacy("Vaporization_Heat") { "VaporizationHeat" },
        Legacy("Radioactive") { "Radioactive" },
        Legacy("Resistivity") { "ElectricalResistivity" },
    )

    /** The one temperature unit the old bar had, as its preference numbered them. */
    private val UNITS = listOf("Kelvin", "Celsius", "Fahrenheit")

    private fun legacy(context: Context): FavoriteBarChoice? = fromLegacy { name ->
        val prefs = context.getSharedPreferences(name + "_Preference", Context.MODE_PRIVATE)
        val value = name + "_Value"
        if (prefs.contains(value)) prefs.getInt(value, 0) else null
    }

    /**
     * The choice the old preferences hold, undated so that a dated one from the account wins.
     *
     * @param read an old preference's number, or null when it was never set
     */
    internal fun fromLegacy(read: (String) -> Int?): FavoriteBarChoice? {
        if (LEGACY.all { read(it.name) == null }) return null
        val degree = read("Degree") ?: 0
        return FavoriteBarChoice(arrange(LEGACY.filter { (read(it.name) ?: it.default) == 1 }.map { it.key(degree) }), 0L)
    }
}
