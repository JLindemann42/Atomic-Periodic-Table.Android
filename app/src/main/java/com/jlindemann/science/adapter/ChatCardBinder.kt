package com.jlindemann.science.adapter

import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.jlindemann.science.R
import com.jlindemann.science.ai.cards.AbundanceReducer
import com.jlindemann.science.ai.cards.ChartScale
import com.jlindemann.science.ai.cards.ChatCard
import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.cards.DecayMark
import com.jlindemann.science.ai.cards.EmissionSpectrumUrl
import com.jlindemann.science.ai.cards.HeatMapReducer
import com.jlindemann.science.ai.cards.IonizationSeriesReducer
import com.jlindemann.science.ai.cards.IsotopeSeriesReducer
import com.jlindemann.science.ai.cards.NfpaLabeller
import com.jlindemann.science.ai.cards.PoissonBandReducer
import com.jlindemann.science.ai.cards.Superscripts
import com.jlindemann.science.ai.cards.TrendSeriesReducer
import com.jlindemann.science.ai.core.StringProvider
import com.jlindemann.science.ai.data.ElementRecord
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.extensions.CrystalStructureView
import com.jlindemann.science.views.AbundanceBarsView
import com.jlindemann.science.views.ChartLegend
import com.jlindemann.science.views.ChartMark
import com.jlindemann.science.views.ChartPalette
import com.jlindemann.science.views.ElectronShellView
import com.jlindemann.science.views.HazardDiamondView
import com.jlindemann.science.views.HeatMapView
import com.jlindemann.science.views.IonizationSeriesView
import com.jlindemann.science.views.IsotopeDecayView
import com.jlindemann.science.views.LegendItem
import com.jlindemann.science.views.PoissonBandView
import com.jlindemann.science.views.TrendLineView
import com.jlindemann.science.views.shape
import com.squareup.picasso.Picasso

/**
 * Puts a [ChatCard]'s data into an already-inflated card view.
 *
 * Stateless, and every id is resolved against the card view rather than an Activity, so several
 * card rows can be on screen at once without colliding. The card carries only a reference, so the
 * numbers are read back out of the [KnowledgeStore] here — which is where they already live.
 *
 * @param resolveElement supplies the typed record; returns null before the agent has loaded, in
 *   which case the host simply hides the card rather than showing an empty frame.
 * @param strings resolved per bind, like everything else here. It used to be passed by value, and
 *   the only host builds the binder before `initialize()` has run — so it was always null, and the
 *   two kinds that need it, the abundance profile and the hazard diamond, could never bind at all.
 *   Reading it per bind also means a card labels itself in the language the conversation switched
 *   to, rather than the one the panel was opened in.
 */
class ChatCardBinder(
    private val resolveElement: (String) -> ElementRecord?,
    private val strings: () -> StringProvider?,
    private val store: () -> KnowledgeStore?
) {

    /** @return false when the card cannot be filled, so the caller hides its host. */
    fun bind(cardView: View, card: ChatCard): Boolean {
        val element = resolveElement(card.elementKey) ?: return false
        return when (card.kind) {
            ChatCardKind.ELECTRON_SHELL -> {
                val shells = (element.value("electron_shells")
                        as? com.jlindemann.science.ai.data.FieldValue.Text)?.raw ?: return false
                val view = cardView.findViewById<ElectronShellView>(R.id.ai_card_shell) ?: return false
                view.setShellData(shells, element.symbol)
                val counts = Regex("\\d+").findAll(shells).map { it.value }.filter { it != "0" }.joinToString(" · ")
                view.contentDescription = counts
                caption(cardView, counts + (strings()?.let { "\n" + it.get(R.string.ai_legend_electrons) } ?: ""))
                true
            }
            ChatCardKind.CRYSTAL_STRUCTURE -> {
                val raw = when (val value = element.value("crystal_structure")) {
                    is com.jlindemann.science.ai.data.FieldValue.Enum -> value.localized
                    is com.jlindemann.science.ai.data.FieldValue.Text -> value.raw
                    else -> null
                } ?: return false
                val view = cardView.findViewById<CrystalStructureView>(R.id.ai_card_crystal)
                    ?: return false
                view.autoRotate = false
                view.interactive = false
                view.crystalSystem = raw
                view.contentDescription = raw
                caption(cardView, strings()?.get(R.string.ai_legend_unit_cell, raw) ?: raw)
                true
            }
            ChatCardKind.POISSON_BAND -> {
                val knowledge = store() ?: return false
                val band = PoissonBandReducer.of(element, knowledge) ?: return false
                val view = cardView.findViewById<PoissonBandView>(R.id.ai_card_poisson) ?: return false
                view.setBand(band)
                val palette = ChartPalette.from(cardView.context)
                strings()?.let {
                    legend(
                        cardView,
                        LegendItem(card.title, ChartMark.CIRCLE, palette.primary),
                        LegendItem(it.get(R.string.ai_legend_materials), ChartMark.BAR, palette.reference),
                        LegendItem(it.get(R.string.ai_legend_poisson_limit), ChartMark.DASHES, palette.onSurfaceVariant)
                    )
                }
                true
            }
            ChatCardKind.IONIZATION_SERIES -> {
                val series = IonizationSeriesReducer.of(element) ?: return false
                val view = cardView.findViewById<IonizationSeriesView>(R.id.ai_card_ionization) ?: return false
                view.setSeries(series)
                val palette = ChartPalette.from(cardView.context)
                strings()?.let {
                    legend(
                        cardView,
                        LegendItem(it.get(R.string.ai_legend_ionization), ChartMark.CIRCLE, palette.primary),
                        LegendItem(it.get(R.string.ai_legend_shell_emptied), ChartMark.DASHES, palette.onSurfaceVariant)
                            .takeIf { series.shellClosureAfter.isNotEmpty() },
                        logScale(series.suggestedScale, it)
                    )
                }
                true
            }
            ChatCardKind.ISOTOPE_DECAY -> {
                val series = IsotopeSeriesReducer.of(element) ?: return false
                val view = cardView.findViewById<IsotopeDecayView>(R.id.ai_card_isotope) ?: return false
                view.setSeries(series)
                val palette = ChartPalette.from(cardView.context)
                strings()?.let { provider ->
                    caption(cardView, provider.get(R.string.ai_legend_half_life))
                    legend(cardView, *DecayMark.present(series).map {
                        LegendItem(provider.get(it.label), it.shape, palette.forDecay(it))
                    }.toTypedArray())
                }
                true
            }
            ChatCardKind.ABUNDANCE -> {
                val provider = strings() ?: return false
                val profile = AbundanceReducer.of(element, provider) ?: return false
                val drawn = cardView.findViewById<AbundanceBarsView>(R.id.ai_card_abundance)
                    ?.setProfile(profile) != null
                // The chart's group headings say which unit each run of bars is in; the caption
                // says the thing a heading cannot — that the axis is logarithmic and that the
                // units do not convert into one another, so bar lengths across groups are not a
                // comparison.
                if (drawn) legend(cardView, LegendItem(provider.get(R.string.ai_abundance_caption)))
                drawn
            }
            ChatCardKind.NFPA_DIAMOND -> {
                val provider = strings() ?: return false
                val nfpa = element.nfpa?.takeIf { NfpaLabeller.hasAnyRating(it) } ?: return false
                val labels = NfpaLabeller.labels(nfpa, provider)
                val view = cardView.findViewById<HazardDiamondView>(R.id.ai_card_diamond) ?: return false
                view.setLabels(labels)
                fun field(name: Int, text: String, colour: Int): LegendItem {
                    val title = plain(provider.get(name))
                    val line = SpannableString("$title\n$text")
                    line.setSpan(StyleSpan(Typeface.BOLD), 0, title.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    return LegendItem(line, ChartMark.SWATCH, colour)
                }
                legend(
                    cardView,
                    field(R.string.fire_hazard, labels.fireText, ChartPalette.NFPA_FIRE),
                    field(R.string.health_hazard, labels.healthText, ChartPalette.NFPA_HEALTH),
                    field(R.string.reactivity_hazard, labels.reactivityText, ChartPalette.NFPA_REACTIVITY),
                    field(R.string.specific_hazard, labels.specialText, ChartPalette.NFPA_SPECIAL)
                )
                true
            }
            // The two cards about many elements (roadmap 2.3). The card's element is only its first
            // point; what it draws is in its arguments, read back out of the store.
            ChatCardKind.TREND_LINE -> {
                val knowledge = store() ?: return false
                val series = TrendSeriesReducer.of(card, knowledge) ?: return false
                val view = cardView.findViewById<TrendLineView>(R.id.ai_card_trend) ?: return false
                view.setSeries(series)
                strings()?.let { legend(cardView, logScale(series.suggestedScale, it)) }
                true
            }
            ChatCardKind.HEAT_MAP -> {
                val knowledge = store() ?: return false
                val map = HeatMapReducer.of(card, knowledge) ?: return false
                val view = cardView.findViewById<HeatMapView>(R.id.ai_card_heat_map) ?: return false
                view.setMap(map)
                val palette = ChartPalette.from(cardView.context)
                strings()?.let {
                    legend(
                        cardView,
                        LegendItem(it.get(R.string.ai_legend_no_value), ChartMark.OUTLINE, palette.onSurfaceVariant)
                            .takeIf { map.cells.any { cell -> cell.fraction == null } },
                        logScale(map.scale, it)
                    )
                }
                true
            }
            ChatCardKind.EMISSION_SPECTRUM -> {
                val image = cardView.findViewById<ImageView>(R.id.ai_card_emission) ?: return false
                Picasso.get().load(EmissionSpectrumUrl.of(element.symbol)).into(image)
                true
            }
        }
    }

    /**
     * What the card shows, for the line under its title, which only names the element. A trend and a
     * map of the table name their property in the title, so theirs is the unit it is measured in.
     */
    fun subtitle(card: ChatCard): String? {
        val label = when (card.kind) {
            ChatCardKind.ELECTRON_SHELL -> R.string.electron_shell_colon
            ChatCardKind.CRYSTAL_STRUCTURE -> R.string.crystal_structure
            ChatCardKind.EMISSION_SPECTRUM -> R.string.emission_spectrum_colon
            ChatCardKind.POISSON_BAND -> R.string.poissons_ratio
            ChatCardKind.NFPA_DIAMOND -> R.string.hazard_diamond
            ChatCardKind.IONIZATION_SERIES -> R.string.table_ionization
            ChatCardKind.ISOTOPE_DECAY -> R.string.isotopes_title
            ChatCardKind.ABUNDANCE -> R.string.abundance_title
            ChatCardKind.TREND_LINE, ChatCardKind.HEAT_MAP -> return unit(card)
        }
        return strings()?.get(label)?.let(::plain)?.takeIf { it.isNotEmpty() }
    }

    private fun unit(card: ChatCard): String? {
        val field = card.args[TrendSeriesReducer.FIELD_ARG] ?: return null
        val element = resolveElement(card.elementKey) ?: return null
        return store()?.quantityIn(element, field, null)?.unit?.takeIf { it.isNotBlank() }?.let(Superscripts::raise)
    }

    /** A label authored for a "Label: value" row, without its colon; Chinese writes a full-width one. */
    private fun plain(label: String): String = label.trimEnd(':', '：', ' ', '\u00A0', '\u202F')

    private fun caption(cardView: View, text: String) {
        cardView.findViewById<TextView>(R.id.ai_card_caption)?.apply {
            this.text = text
            visibility = View.VISIBLE
        }
    }

    private fun legend(cardView: View, vararg items: LegendItem?) {
        cardView.findViewById<ViewGroup>(R.id.ai_card_legend)?.let { ChartLegend.show(it, items.filterNotNull()) }
    }

    private fun logScale(scale: ChartScale, strings: StringProvider): LegendItem? =
        LegendItem(strings.get(R.string.ai_legend_log_scale)).takeIf { scale == ChartScale.LOG10 }

    /**
     * Release anything the card holds before its row is reused.
     *
     * Two things genuinely matter here: a pooled `CrystalStructureView` would otherwise keep its
     * animator running for a row that is no longer on screen, and an in-flight Picasso request would
     * land on whatever message the recycled row now shows.
     */
    fun unbind(cardView: View?) {
        if (cardView == null) return
        cardView.findViewById<CrystalStructureView>(R.id.ai_card_crystal)?.autoRotate = false
        cardView.findViewById<ImageView>(R.id.ai_card_emission)?.let { Picasso.get().cancelRequest(it) }
        // The caption and the legend start hidden in every card layout, so a recycled row must be put
        // back that way or one card's reappear under whichever card lands on the row next.
        cardView.findViewById<TextView>(R.id.ai_card_caption)?.visibility = View.GONE
        cardView.findViewById<ViewGroup>(R.id.ai_card_legend)?.let { ChartLegend.show(it, emptyList()) }
    }
}
