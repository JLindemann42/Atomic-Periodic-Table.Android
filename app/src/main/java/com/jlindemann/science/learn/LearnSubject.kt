package com.jlindemann.science.learn

import com.jlindemann.science.R

class LearnSubject(val key: String, val nameRes: Int, val iconRes: Int) {
    companion object {
        /** Every subject, in the order they are listed. A new one needs a line here, and its tag added to [WordPressPosts]. */
        val ALL = listOf(
            LearnSubject(LearnEntry.INTRODUCTION, R.string.learn_subject_introduction, R.drawable.ic_learn),
            LearnSubject("chemistry", R.string.learn_subject_chemistry, R.drawable.ic_chemistry),
            LearnSubject("physics", R.string.learn_subject_physics, R.drawable.ic_physics),
            LearnSubject("mathematics", R.string.learn_subject_mathematics, R.drawable.ic_math),
            LearnSubject("biology", R.string.learn_subject_biology, R.drawable.ic_biology),
            LearnSubject("water", R.string.learn_subject_water, R.drawable.ic_water)
        )
    }
}
