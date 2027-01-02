package com.jlindemann.science.preferences

import android.content.Context

/**
 * The tier the iOS app last reported, as the wire string "free", "pro" or "pro+". It is one app for
 * iPhone, iPad and Mac, so this is the macOS tier too.
 *
 * Cached locally so the account screen can show an "iOS / macOS" licence row without a network round
 * trip. This app never writes entitlements.ios to the cloud: the iOS app owns that key.
 */
class IosTierPreference(context: Context) {

    val PREFERENCE_NAME = "Ios_Tier_Preference"
    val PREFERENCE_VALUE = "Ios_Tier_Value"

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
