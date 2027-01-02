package com.jlindemann.science.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.jlindemann.science.R

object AuthManager {
    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    fun isSignedIn(): Boolean = firebaseAuth.currentUser != null

    fun getUid(): String? = firebaseAuth.currentUser?.uid

    fun getUserDisplayName(): String? = firebaseAuth.currentUser?.displayName
    fun getUserEmail(): String? = firebaseAuth.currentUser?.email

    fun signOut(googleClient: GoogleSignInClient? = null, onComplete: (() -> Unit)? = null) {
        // Clear the sync throttle, so signing in as somebody else syncs immediately rather than
        // waiting out the previous account's interval.
        com.jlindemann.science.sync.AutoSync.reset()
        try {
            firebaseAuth.signOut()
        } catch (_: Exception) { }
        try {
            googleClient?.signOut()?.addOnCompleteListener { onComplete?.invoke() } ?: onComplete?.invoke()
        } catch (_: Exception) {
            onComplete?.invoke()
        }
    }

    fun handleIdTokenForFirebase(idToken: String, onResult: (Boolean, Exception?) -> Unit) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        firebaseAuth.signInWithCredential(credential)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    onResult(true, null)
                } else {
                    onResult(false, task.exception)
                }
            }
    }

    /** The ways to sign in that go through a browser tab. Google has its own account picker. */
    enum class Provider(val id: String) {
        MICROSOFT("microsoft.com"),
        APPLE("apple.com")
    }

    /** [onResult] is not called when the user closed the browser: nothing went wrong then. */
    fun signInWith(provider: Provider, activity: Activity, onResult: (Boolean, Exception?) -> Unit) {
        val request = OAuthProvider.newBuilder(provider.id, firebaseAuth)
        when (provider) {
            // Somebody with several accounts has to be able to choose the one the other devices use.
            Provider.MICROSOFT -> request.addCustomParameter("prompt", "select_account")
            Provider.APPLE -> request.setScopes(listOf("email", "name"))
        }
        report(firebaseAuth.startActivityForSignInWithProvider(activity, request.build()), onResult)
    }

    /**
     * Takes over a sign-in that was under way in the browser when the system stopped the app.
     * Does nothing when there is none.
     */
    fun resumeSignIn(onResult: (Boolean, Exception?) -> Unit) {
        firebaseAuth.pendingAuthResult?.let { report(it, onResult) }
    }

    private fun report(task: Task<AuthResult>, onResult: (Boolean, Exception?) -> Unit) {
        task.addOnCompleteListener {
            if (it.isSuccessful) onResult(true, null)
            else if (!isCancelled(it.exception)) onResult(false, it.exception)
        }
    }

    private fun isCancelled(exception: Exception?): Boolean =
        (exception as? FirebaseAuthException)?.errorCode in
            setOf("ERROR_WEB_CONTEXT_CANCELED", "ERROR_WEB_CONTEXT_ALREADY_PRESENTED", "ERROR_USER_CANCELLED")

    /** What to tell the user, as a string resource. */
    fun failureText(exception: Exception?): Int =
        if (exception is FirebaseAuthUserCollisionException) R.string.sign_in_other_way else R.string.sign_in_failed

    fun buildGoogleSignInClient(activity: Activity, webClientId: String): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(activity.applicationContext, gso)
    }
}