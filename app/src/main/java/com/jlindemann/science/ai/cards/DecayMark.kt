package com.jlindemann.science.ai.cards

import androidx.annotation.StringRes
import com.jlindemann.science.R

/**
 * The kinds of decay the isotope chart tells apart, in the order its legend lists them. The rarer
 * ones share a sign: more colours than these are hard to tell from each other.
 */
enum class DecayMark(@StringRes val label: Int) {
    STABLE(R.string.ai_stable_label),
    ALPHA(R.string.decay_alpha),
    BETA_MINUS(R.string.decay_beta_minus),
    BETA_PLUS(R.string.decay_beta_plus),
    OTHER(R.string.other_title);

    companion object {
        fun of(group: DecayGroup): DecayMark = when (group) {
            DecayGroup.STABLE -> STABLE
            DecayGroup.ALPHA -> ALPHA
            DecayGroup.BETA_MINUS -> BETA_MINUS
            DecayGroup.BETA_PLUS_EC -> BETA_PLUS
            DecayGroup.ISOMERIC, DecayGroup.FISSION, DecayGroup.NUCLEON_EMISSION, DecayGroup.OTHER -> OTHER
        }

        /** The kinds in [series], for its legend. */
        fun present(series: IsotopeSeries): List<DecayMark> =
            series.groupsPresent.map(::of).distinct().sorted()
    }
}
