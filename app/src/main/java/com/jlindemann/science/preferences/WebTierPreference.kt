package com.jlindemann.science.preferences

import android.content.Context

/**
 * The plan the website last reported, as the wire string "pro" or "pro+" (Web PRO / Web PRO+).
 *
 * Cached locally so the account screen can show a "Web" licence row without a network round trip.
 * This app never writes entitlements.web to the cloud: the website owns that key, as Windows owns
 * entitlements.windows.
 */
class WebTierPreference(context: Context) {

    val PREFERENCE_NAME = "Web_Tier_Preference"
    val PREFERENCE_VALUE = "Web_Tier_Value"

    val preference = context.getSharedPreferences(PREFERENCE_NAME, Context.MODE_PRIVATE)

    fun getValue(): String {
        return preference.getString(PREFERENCE_VALUE, "") ?: ""
    }

    fun setValue(tier: String) {
        val editor = preference.edit()
        editor.putString(PREFERENCE_VALUE, tier)
        editor.apply()
    }
}
