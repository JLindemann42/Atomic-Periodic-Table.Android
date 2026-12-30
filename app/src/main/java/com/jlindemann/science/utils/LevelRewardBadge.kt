package com.jlindemann.science.utils

import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.jlindemann.science.R

/** The badge on a level box (level_box.xml) whose level adds to the XP games give, as on Windows and the website. */
object LevelRewardBadge {

    private const val ICON_DP = 16

    fun bind(box: View, levels: IntRange, userLevel: Int, hasProPlus: Boolean) {
        val badge = box.findViewById<TextView>(R.id.level_reward_badge)
        val proPlus = box.findViewById<View>(R.id.level_reward_pro_badge)
        val rewardLevel = BonusTrack.REWARD_LEVELS.firstOrNull { it in levels }
        badge.visibility = if (rewardLevel != null) View.VISIBLE else View.GONE
        proPlus.visibility = if (rewardLevel != null && !hasProPlus) View.VISIBLE else View.GONE
        if (rewardLevel == null) return

        val earned = hasProPlus && userLevel >= rewardLevel
        val text = MaterialColors.getColor(
            badge, if (earned) R.attr.colorOnTertiary else R.attr.colorOnTertiaryContainer
        )
        badge.text = badge.context.getString(R.string.xp_reward_badge, BonusTrack.REWARD_PERCENT)
        badge.setTextColor(text)
        badge.backgroundTintList = ColorStateList.valueOf(
            MaterialColors.getColor(badge, if (earned) R.attr.colorTertiary else R.attr.colorTertiaryContainer)
        )
        val icon = ContextCompat.getDrawable(badge.context, if (earned) R.drawable.ic_check else R.drawable.ic_gift)
        val size = (ICON_DP * badge.resources.displayMetrics.density).toInt()
        icon?.setBounds(0, 0, size, size)
        badge.setCompoundDrawablesRelative(icon, null, null, null)
        badge.compoundDrawableTintList = ColorStateList.valueOf(text)
    }
}
