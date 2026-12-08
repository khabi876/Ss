package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Abstraction for the Teacher Panel entry gate so the initial demo passcode
 * can later be replaced cleanly with server-side teacher authorization.
 */
interface TeacherAccessGate {
    fun verifyPasscode(input: String): Boolean
}

/**
 * Verifies the initial teacher access passcode using a salted SHA-256 digest
 * rather than embedding the plaintext passcode in source code.
 */
class PasscodeTeacherAccessGate(
    private val expectedSaltedHashHex: String = DEFAULT_DEMO_HASH
) : TeacherAccessGate {

    override fun verifyPasscode(input: String): Boolean {
        val candidate = sha256Hex("$SALT:$input")
        return constantTimeEquals(candidate, expectedSaltedHashHex.lowercase())
    }

    private fun sha256Hex(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private companion object {
        const val SALT = "sphs_v1_salt"
        const val DEFAULT_DEMO_HASH =
            "35c0ba8118088c01d790fb46d0c12376d7a766e8a18010d7dd76779ea675c7cc"
    }
}

class TeacherSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isTeacherUidEnrolled(uid: String?): Boolean {
        if (uid.isNullOrBlank()) return false
        val enrolledSet = prefs.getStringSet(KEY_ENROLLED_UIDS, emptySet()) ?: emptySet()
        return uid in enrolledSet
    }

    fun markTeacherUidEnrolled(uid: String) {
        if (uid.isBlank()) return
        val updated = (prefs.getStringSet(KEY_ENROLLED_UIDS, emptySet()) ?: emptySet())
            .toMutableSet()
            .apply { add(uid) }
        prefs.edit()
            .putStringSet(KEY_ENROLLED_UIDS, updated)
            .putString(KEY_ACTIVE_UID, uid)
            .apply()
    }

    fun isActiveSessionUid(uid: String?): Boolean {
        if (uid.isNullOrBlank()) return false
        return prefs.getString(KEY_ACTIVE_UID, null) == uid && isTeacherUidEnrolled(uid)
    }

    fun clearActiveSession() {
        prefs.edit().remove(KEY_ACTIVE_UID).apply()
    }

    private companion object {
        const val PREFS_NAME = "saqib_teacher_session_prefs"
        const val KEY_ENROLLED_UIDS = "enrolled_teacher_uids"
        const val KEY_ACTIVE_UID = "active_teacher_uid"
    }
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val credContext = context.findActivity()?.let { MutableContextWrapper(it) } ?: context
            val cred = credentialManager.getCredential(credContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    clearPreviousCredentialState: Boolean = false
) {
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In from current screen.")
        return
    }
    val clientId = resolveDefaultWebClientId(context)
    if (clientId == null) {
        // Still allow Firebase Web Google OAuth if Play Services client config is unavailable.
        launchGoogleBrowserSignIn(
            context = activity,
            onAuthSuccess = onAuthSuccess,
            onAuthError = onAuthError,
            onAuthCancelled = onAuthCancelled,
            scope = scope
        )
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            if (clearPreviousCredentialState) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
            }
            val mutableContext = MutableContextWrapper(activity)
            val cred = credentialManager.getCredential(mutableContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            Log.w("Auth", "No Google credentials in Credential Manager; switching to browser Google Sign-In", e)
            runGoogleBrowserOAuth(activity, onAuthSuccess, onAuthError, onAuthCancelled)
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.w("Auth", "Credential provider unavailable; switching to browser Google Sign-In", e)
            runGoogleBrowserOAuth(activity, onAuthSuccess, onAuthError, onAuthCancelled)
        } catch (e: GetCredentialUnsupportedException) {
            Log.w("Auth", "Credential Manager unsupported on device; switching to browser Google Sign-In", e)
            runGoogleBrowserOAuth(activity, onAuthSuccess, onAuthError, onAuthCancelled)
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed via Credential Manager", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed. Try Browser Sign-In below.")
        }
    }
}

fun launchGoogleBrowserSignIn(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity()
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In from current screen.")
        return
    }
    scope.launch {
        runGoogleBrowserOAuth(activity, onAuthSuccess, onAuthError, onAuthCancelled)
    }
}

fun consumePendingGoogleSignInIfAny(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val pendingTask = Firebase.auth.pendingAuthResult ?: return
    scope.launch {
        try {
            val result = pendingTask.await()
            if (result.user != null || Firebase.auth.currentUser != null) {
                onAuthSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Auth", "Pending Google browser sign-in did not complete", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In could not complete.")
        }
    }
}

private suspend fun runGoogleBrowserOAuth(
    activity: Activity,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit
) {
    try {
        val pendingTask = Firebase.auth.pendingAuthResult
        val authResult = if (pendingTask != null) {
            pendingTask.await()
        } else {
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
        }
        if (authResult.user != null || Firebase.auth.currentUser != null) {
            onAuthSuccess()
        } else {
            onAuthError("Google account session was not established. Please try again.")
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val msg = e.localizedMessage.orEmpty()
        if (msg.contains("cancel", ignoreCase = true) || msg.contains("closed", ignoreCase = true)) {
            Log.w("Auth", "Google browser OAuth cancelled by user: $msg", e)
            onAuthCancelled()
        } else {
            Log.e("Auth", "Google browser OAuth failed", e)
            onAuthError(msg.ifBlank { "Google Sign-In failed. Please check internet connection and retry." })
        }
    }
}

fun signOutTeacher(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

private fun resolveDefaultWebClientId(context: Context): String? {
    return runCatching { context.getString(R.string.default_web_client_id) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
