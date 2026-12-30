package com.jlindemann.science

import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.jlindemann.science.ai.AIPersonality
import com.jlindemann.science.utils.ElementDataLoader
import com.jlindemann.science.widgets.DailyWidget
import com.jlindemann.science.widgets.WidgetLayout
import com.jlindemann.science.widgets.WidgetSize
import java.util.Calendar

/**
 * Element of the Day widget.
 * A different element each day: its symbol, name and number, and its description where there is room for it.
 */
class ElementOfTheDayWidget : DailyWidget<ElementOfTheDayWidget.DayElement>() {

    /** In the app's language, which need not be the launcher's. */
    class DayElement(
        val key: String, val title: String, val symbol: String, val name: String, val number: String,
        val group: String, val description: String, val more: String
    )

    override val defaultSize = WidgetSize(170, 170)

    override fun today(context: Context): DayElement? {
        val key = getElementOfTheDay()
        val language = ElementDataLoader.getAppLanguage(context)
        val element = ElementDataLoader.loadElementData(context, key, language) ?: return null
        val texts = AIPersonality.getLocalizedContext(context, language)
        return DayElement(
            key,
            texts.getString(R.string.element_of_the_day),
            element.optString("short"),
            element.optString("element").replaceFirstChar { it.uppercase() },
            element.optString("element_atomic_number"),
            element.optString("element_group"),
            // Where the element stands out in the data leads, when it does (roadmap 2.7).
            listOfNotNull(AIPersonality.getElementFact(context, language, key), element.optString("description"))
                .filter { it.isNotBlank() }.joinToString("\n"),
            texts.getString(R.string.read_more_widget)
        )
    }

    override fun draw(context: Context, content: DayElement, size: WidgetSize): RemoteViews {
        val fontScale = context.resources.configuration.fontScale
        val shape = Shape.of(size, fontScale)
        // A layout has only some of these views, and the launcher passes over the others.
        return RemoteViews(context.packageName, shape.layout).apply {
            setTextViewText(R.id.widget_title, content.title)
            setTextViewText(R.id.widget_element_symbol, content.symbol)
            setTextViewText(R.id.widget_element_name, content.name)
            setTextViewText(R.id.widget_atomic_number, if (shape == Shape.LARGE) "${content.number} · ${content.group}" else content.number)
            setTextViewText(R.id.widget_element_group, content.group)
            setTextViewText(R.id.widget_element_description, content.description)
            setTextViewText(R.id.widget_read_more, content.more)
            when (shape) {
                Shape.WIDE -> setInt(R.id.widget_element_description, "setMaxLines", size.linesOf(12f, WIDE_CHROME, 34, fontScale))
                Shape.LARGE -> setInt(R.id.widget_element_description, "setMaxLines", size.linesOf(13f, LARGE_CHROME, 29, fontScale))
                Shape.COMPACT -> {
                    // Two cells wide there is only room for the symbol and the name.
                    val isNarrow = size.width < 200 * fontScale
                    if (isNarrow) {
                        setViewVisibility(R.id.widget_atomic_number, View.GONE)
                        setTextViewTextSize(R.id.widget_element_name, TypedValue.COMPLEX_UNIT_SP, 13f)
                    }
                    if (isNarrow || size.height < COMPACT_CHROME + COMPACT_LINES * fontScale) setViewVisibility(R.id.widget_title, View.GONE)
                }
                Shape.SQUARE -> Unit
            }
            setOnClickPendingIntent(R.id.widget_container, WidgetLayout.open(context, "element", Intent.ACTION_VIEW) {
                putExtra("widget_element_key", content.key)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            })
        }
    }

    internal enum class Shape(val layout: Int) {
        COMPACT(R.layout.element_of_the_day_widget_compact),
        SQUARE(R.layout.element_of_the_day_widget),
        WIDE(R.layout.element_of_the_day_widget_wide),
        LARGE(R.layout.element_of_the_day_widget_large);

        companion object {
            fun of(size: WidgetSize, fontScale: Float = 1f) = when {
                size.height < 100 -> COMPACT
                size.height >= 200 && size.width >= 210 -> LARGE
                size.width >= 230 -> WIDE
                // Its three lines of text would leave nothing for the symbol.
                size.height < 100 * fontScale -> COMPACT
                else -> SQUARE
            }
        }
    }

    companion object {
        /** What the layouts take beside the description and the lines of other text, in dp. */
        private const val WIDE_CHROME = 2 * 14 + 2 + 4
        private const val COMPACT_CHROME = 2 * 4 + 2
        private const val COMPACT_LINES = 32
        private const val LARGE_CHROME = 2 * 14 + 8 + 56 + 8 + 6

        // List of all element keys in order
        private val ELEMENT_KEYS = listOf(
            "hydrogen", "helium", "lithium", "beryllium", "boron", "carbon", "nitrogen", "oxygen",
            "fluorine", "neon", "sodium", "magnesium", "aluminium", "silicon", "phosphorus", "sulfur",
            "chlorine", "argon", "potassium", "calcium", "scandium", "titanium", "vanadium", "chromium",
            "manganese", "iron", "cobalt", "nickel", "copper", "zinc", "gallium", "germanium",
            "arsenic", "selenium", "bromine", "krypton", "rubidium", "strontium", "yttrium", "zirconium",
            "niobium", "molybdenum", "technetium", "ruthenium", "rhodium", "palladium", "silver", "cadmium",
            "indium", "tin", "antimony", "tellurium", "iodine", "xenon", "caesium", "barium",
            "lanthanum", "cerium", "praseodymium", "neodymium", "promethium", "samarium", "europium", "gadolinium",
            "terbium", "dysprosium", "holmium", "erbium", "thulium", "ytterbium", "lutetium", "hafnium",
            "tantalum", "tungsten", "rhenium", "osmium", "iridium", "platinum", "gold", "mercury",
            "thallium", "lead", "bismuth", "polonium", "astatine", "radon", "francium", "radium",
            "actinium", "thorium", "protactinium", "uranium", "neptunium", "plutonium", "americium", "curium",
            "berkelium", "californium", "einsteinium", "fermium", "mendelevium", "nobelium", "lawrencium", "rutherfordium",
            "dubnium", "seaborgium", "bohrium", "hassium", "meitnerium", "darmstadtium", "roentgenium", "copernicium",
            "nihonium", "flerovium", "moscovium", "livermorium", "tennessine", "oganesson"
        )

        /**
         * Get the element of the day based on current date
         */
        fun getElementOfTheDay(): String {
            val dayOfYear = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            // Use modulo to cycle through all 118 elements
            return ELEMENT_KEYS[(dayOfYear - 1) % ELEMENT_KEYS.size]
        }
    }
}
