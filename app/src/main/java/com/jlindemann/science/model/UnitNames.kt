package com.jlindemann.science.model

import android.content.Context
import com.jlindemann.science.R

/**
 * What the unit converter calls its categories and units in the user's language.
 *
 * The names in [UnitCatalog] are identifiers: a saved conversion is stored and synced by them, and
 * the assistant looks units up by them, so they stay English. These are only for showing.
 */
object UnitNames {

    /** The shown name of a category, or the identifier itself for one this version does not know. */
    fun category(context: Context, id: String): String = CATEGORIES[id]?.let(context::getString) ?: id

    /** The shown name of a unit, or the identifier itself for one this version does not know. */
    fun unit(context: Context, id: String): String = UNITS[id]?.let(context::getString) ?: id

    val CATEGORIES: Map<String, Int> = mapOf(
        "Length" to R.string.unit_category_length,
        "Mass" to R.string.unit_category_mass,
        "Volume" to R.string.unit_category_volume,
        "Area" to R.string.unit_category_area,
        "Velocity" to R.string.unit_category_velocity,
        "Energy" to R.string.unit_category_energy,
        "Frequency" to R.string.unit_category_frequency,
        "Temperature" to R.string.unit_category_temperature,
        "Time" to R.string.unit_category_time,
        "Force" to R.string.unit_category_force,
        "Power" to R.string.unit_category_power,
        "Voltage" to R.string.unit_category_voltage,
        "Resistance" to R.string.unit_category_resistance,
        "Pressure" to R.string.unit_category_pressure,
    )

    val UNITS: Map<String, Int> = mapOf(
        "Meter" to R.string.unit_name_meter,
        "Kilometer" to R.string.unit_name_kilometer,
        "Centimeter" to R.string.unit_name_centimeter,
        "Millimeter" to R.string.unit_name_millimeter,
        "Inch" to R.string.unit_name_inch,
        "Foot" to R.string.unit_name_foot,
        "Yard" to R.string.unit_name_yard,
        "Mile" to R.string.unit_name_mile,
        "Kilogram" to R.string.unit_name_kilogram,
        "Gram" to R.string.unit_name_gram,
        "Milligram" to R.string.unit_name_milligram,
        "Pound" to R.string.unit_name_pound,
        "Ounce" to R.string.unit_name_ounce,
        "Liter" to R.string.unit_name_liter,
        "Milliliter" to R.string.unit_name_milliliter,
        "Cubic meter" to R.string.unit_name_cubic_meter,
        "Gallon" to R.string.unit_name_gallon,
        "Pint" to R.string.unit_name_pint,
        "Square meter" to R.string.unit_name_square_meter,
        "Square kilometer" to R.string.unit_name_square_kilometer,
        "Square centimeter" to R.string.unit_name_square_centimeter,
        "Square mile" to R.string.unit_name_square_mile,
        "Acre" to R.string.unit_name_acre,
        "Meter/second" to R.string.unit_name_meter_second,
        "Kilometer/hour" to R.string.unit_name_kilometer_hour,
        "Mile/hour" to R.string.unit_name_mile_hour,
        "Foot/second" to R.string.unit_name_foot_second,
        "Joule" to R.string.unit_name_joule,
        "Kilojoule" to R.string.unit_name_kilojoule,
        "Calorie" to R.string.unit_name_calorie,
        "Kilocalorie" to R.string.unit_name_kilocalorie,
        "Watt hour" to R.string.unit_name_watt_hour,
        "Hertz" to R.string.unit_name_hertz,
        "Kilohertz" to R.string.unit_name_kilohertz,
        "Megahertz" to R.string.unit_name_megahertz,
        "Gigahertz" to R.string.unit_name_gigahertz,
        "Celsius" to R.string.unit_name_celsius,
        "Fahrenheit" to R.string.unit_name_fahrenheit,
        "Kelvin" to R.string.unit_name_kelvin,
        "Second" to R.string.unit_name_second,
        "Millisecond" to R.string.unit_name_millisecond,
        "Minute" to R.string.unit_name_minute,
        "Hour" to R.string.unit_name_hour,
        "Day" to R.string.unit_name_day,
        "Newton" to R.string.unit_name_newton,
        "Kilonewton" to R.string.unit_name_kilonewton,
        "Dyne" to R.string.unit_name_dyne,
        "Pound-force" to R.string.unit_name_pound_force,
        "Kilogram-force" to R.string.unit_name_kilogram_force,
        "Watt" to R.string.unit_name_watt,
        "Kilowatt" to R.string.unit_name_kilowatt,
        "Megawatt" to R.string.unit_name_megawatt,
        "Horsepower" to R.string.unit_name_horsepower,
        "Volt" to R.string.unit_name_volt,
        "Millivolt" to R.string.unit_name_millivolt,
        "Kilovolt" to R.string.unit_name_kilovolt,
        "Ohm" to R.string.unit_name_ohm,
        "Milliohm" to R.string.unit_name_milliohm,
        "Kiloohm" to R.string.unit_name_kiloohm,
        "Megaohm" to R.string.unit_name_megaohm,
        "Pascal" to R.string.unit_name_pascal,
        "Kilopascal" to R.string.unit_name_kilopascal,
        "Bar" to R.string.unit_name_bar,
        "Atmosphere" to R.string.unit_name_atmosphere,
        "PSI" to R.string.unit_name_psi,
    )
}
