package com.jlindemann.science.auth

import android.app.Activity
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.jlindemann.science.R
import com.jlindemann.science.utils.OfflineMode

/** Asks how to sign in: with Google, Microsoft or Apple. */
object SignInDialog {

    /**
     * @param onGoogle starts Google's own account picker, which each screen has its launcher for.
     * @param onResult what came of signing in with one of the others. Not called when the user
     * changed their mind.
     */
    fun show(activity: Activity, onGoogle: () -> Unit, onResult: (Boolean, Exception?) -> Unit) {
        if (OfflineMode.blocks(activity)) return
        val view = activity.layoutInflater.inflate(R.layout.dialog_sign_in, null)
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.login_for_sync_and_more)
            .setView(view)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        fun choose(id: Int, action: () -> Unit) {
            view.findViewById<MaterialButton>(id).setOnClickListener {
                dialog.dismiss()
                action()
            }
        }
        choose(R.id.sign_in_google, onGoogle)
        choose(R.id.sign_in_microsoft) { AuthManager.signInWith(AuthManager.Provider.MICROSOFT, activity, onResult) }
        choose(R.id.sign_in_apple) { AuthManager.signInWith(AuthManager.Provider.APPLE, activity, onResult) }
        dialog.show()
    }
}
