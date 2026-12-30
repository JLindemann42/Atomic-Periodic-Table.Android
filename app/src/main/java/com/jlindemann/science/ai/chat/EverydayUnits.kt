package com.jlindemann.science.ai.chat

import com.jlindemann.science.R
import com.jlindemann.science.ai.compose.Workings
import com.jlindemann.science.ai.core.StringProvider
import com.jlindemann.science.ai.data.UnitConverter
import java.text.Normalizer

/**
 * Everyday units, for "100 km to miles". The engine converts the units its data is in; lengths, masses and volumes
 * from daily life would only confuse it ("in" and "m" are words and symbols), so they are read here, and only when the
 * whole message is a conversion. Two units the engine knows are left to it.
 *
 * The same table and patterns as the website's `ai/units.js` and Windows' `EverydayUnits`.
 */
object EverydayUnits {

    private class Everyday(val symbol: String, val kind: String, val size: Double, val words: String)

    /** Symbol, kind, size in the kind's base unit, and the words for it, folded. */
    private val UNITS = listOf(
        Everyday("km", "length", 1000.0, "km kilometer kilometers kilometre kilometres kilometern kilometro kilometros quilometro quilometros chilometro chilometri"),
        Everyday("m", "length", 1.0, "m meter meters metre metres metern metro metros metri"),
        Everyday("dm", "length", 0.1, "dm decimeter decimeters decimetre decimetres"),
        Everyday("cm", "length", 0.01, "cm centimeter centimeters centimetre centimetres centimetro centimetros centimetri"),
        Everyday("mm", "length", 0.001, "mm millimeter millimeters millimetre millimetres milimetro milimetros millimetri"),
        Everyday("mi", "length", 1609.344, "mi mile miles meile meilen milla millas milha milhas miglio miglia"),
        Everyday("yd", "length", 0.9144, "yd yard yards"),
        Everyday("ft", "length", 0.3048, "ft foot feet fuss pie pies pied pieds piede piedi"),
        Everyday("in", "length", 0.0254, "in inch inches tum zoll pulgada pulgadas pouce pouces polegada polegadas pollice pollici"),
        Everyday("kg", "mass", 1000.0, "kg kilo kilos kilogram kilograms kilogramme kilogrammes kilogramm kilogramo kilogramos quilograma quilogramas chilogrammo chilogrammi"),
        Everyday("g", "mass", 1.0, "g gram grams gramme grammes gramm gramo gramos grama gramas grammo grammi"),
        Everyday("mg", "mass", 0.001, "mg milligram milligrams milligramme milligrammes milligramm miligramo miligramos"),
        Everyday("lb", "mass", 453.59237, "lb lbs pound pounds pund pfund libra libras livre livres libbra libbre"),
        Everyday("oz", "mass", 28.349523125, "oz ounce ounces unze unzen onza onzas once onces oncia once"),
        Everyday("L", "volume", 1.0, "l liter liters litre litres litro litros litri"),
        Everyday("dL", "volume", 0.1, "dl deciliter deciliters decilitre decilitres"),
        Everyday("mL", "volume", 0.001, "ml milliliter milliliters millilitre millilitres mililitro mililitros millilitri"),
        Everyday("gal", "volume", 3.785411784, "gal gallon gallons gallonen galon galones galao galoes gallone galloni"),
        Everyday("J", "energy", 1.0, "j joule joules"),
        Everyday("kJ", "energy", 1000.0, "kj kilojoule kilojoules"),
        Everyday("cal", "energy", 4.184, "cal calorie calories kalori kalorien caloria calorias calorie"),
        Everyday("kcal", "energy", 4184.0, "kcal kilocalorie kilocalories kilokalori kilokalorien kilocaloria kilocalorias")
    )

    private val BY_WORD: Map<String, Everyday> = UNITS.flatMap { unit -> unit.words.split(' ').map { it to unit } }.toMap()

    private const val LINK = "to|in|into|as|till|i|nach|zu|en|a|em|para|vers|na|sa"
    private const val NUMBER = "(-?\\d+(?:[.,]\\d+)?)"
    private val FORWARD = Regex("^(?:\\S+ ){0,3}?$NUMBER ?(\\p{L}+) (?:$LINK) (\\p{L}+)$")
    private val HOW_MANY = Regex("^how (?:many|much) (\\p{L}+) (?:is|are|in|are in|is in|are there in) $NUMBER ?(\\p{L}+)$")

    /** The answer to [message], when all of it is one everyday conversion; null for anything else. */
    fun answer(message: String, strings: StringProvider): String? {
        val query = Normalizer.normalize(message.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[?!=]"), " ").replace(Regex("\\.\\s*$"), "").replace(Regex("\\s+"), " ").trim()
        val (amount, fromWord, toWord) = FORWARD.find(query)?.destructured?.let { (n, a, b) -> Triple(n, a, b) }
            ?: HOW_MANY.find(query)?.destructured?.let { (b, n, a) -> Triple(n, a, b) }
            ?: return null
        val from = BY_WORD[fromWord] ?: return null
        val to = BY_WORD[toWord] ?: return null
        if (from === to || from.kind != to.kind) return null
        if (UnitConverter.convertible(from.symbol, to.symbol)) return null
        val value = amount.replace(',', '.').toDoubleOrNull() ?: return null
        return strings.get(
            R.string.ai_unit_converted, Workings.number(value), from.symbol,
            Workings.number(value * from.size / to.size), to.symbol
        )
    }
}
