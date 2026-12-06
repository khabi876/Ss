package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = if (BuildConfig.DEBUG) {
        currentUser?.providerData?.map { provider ->
            JSONObject().apply {
                put("providerId", provider.providerId)
            }
        } ?: emptyList()
    } else {
        emptyList()
    }

    val authInfoJson = JSONObject().apply {
        put("isAuthenticated", currentUser != null)
        put("emailVerified", currentUser?.isEmailVerified == true)
        if (BuildConfig.DEBUG) {
            put("userId", currentUser?.uid)
            put("providerInfo", JSONArray(providerInfoList))
        }
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    if (BuildConfig.DEBUG) {
        Log.e("FirestoreError", "Firestore Error: $jsonString")
    } else {
        val code = (rootError as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
        Log.w("FirestoreError", "Firestore ${operationType.value} failed ($code) at $path")
    }
    return jsonString
}

fun Throwable.toUserFriendlyFirestoreMessage(fallback: String): String {
    val apiError = generateSequence(this) { it.cause }
        .filterIsInstance<TeacherApiException>()
        .firstOrNull()
    if (apiError != null) {
        return apiError.message?.takeIf { it.isNotBlank() } ?: fallback
    }

    val firestoreError = generateSequence(this) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    return when (firestoreError?.code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Cloud write authorization required by Firebase security rules. Deploy the teacherApi Cloud Function or verify once with a Google account."
        FirebaseFirestoreException.Code.UNAVAILABLE ->
            "Network unavailable. Please check your internet connection and try again."
        else -> message?.takeIf { it.isNotBlank() } ?: fallback
    }
}

fun Throwable.requiresTeacherCloudVerification(): Boolean {
    if (this is TeacherApiException) return false
    if (this is TeacherCloudAuthRequiredException) return true
    val firestoreError = generateSequence(this) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    return firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
}


