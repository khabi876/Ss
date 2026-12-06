package com.example.data

import android.util.Base64
import com.example.BuildConfig
import com.example.model.DiaryType
import com.example.model.StudentMarkDraft
import com.example.model.WriteOutcome
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

class TeacherApiException(
    val statusCode: Int,
    message: String
) : IllegalStateException(message)

sealed interface PasscodeUnlockResult {
    data class Success(val token: String, val expiresAtMillis: Long) : PasscodeUnlockResult
    data class InvalidPasscode(val message: String) : PasscodeUnlockResult
    data class RateLimited(val message: String) : PasscodeUnlockResult
    data class ServerNotConfigured(val message: String) : PasscodeUnlockResult
    data class NetworkUnavailable(val message: String) : PasscodeUnlockResult
    data class ServerError(val message: String) : PasscodeUnlockResult
}

object TeacherApiPayloads {
    fun verifyPasscode(passcode: String): JSONObject = JSONObject().apply {
        put("action", "verifyPasscode")
        put("passcode", passcode)
    }

    fun saveAnnouncement(
        existingId: String?,
        title: String,
        message: String,
        targetClass: String,
        date: String,
        notifyStudents: Boolean
    ): JSONObject = JSONObject().apply {
        put("action", "saveAnnouncement")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("title", title)
        put("message", message)
        put("targetClass", targetClass)
        put("date", date)
        put("notifyStudents", notifyStudents)
    }

    fun deleteById(action: String, id: String): JSONObject = JSONObject().apply {
        put("action", action)
        put("id", id)
    }

    fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>
    ): JSONObject = JSONObject().apply {
        put("action", "publishAttendance")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("className", className)
        put("date", date)
        put("absentStudents", JSONArray(absentStudents))
    }

    fun uploadDiaryImage(
        className: String,
        imageBase64: String,
        mimeType: String
    ): JSONObject = JSONObject().apply {
        put("action", "uploadDiaryImage")
        put("className", className)
        put("imageBase64", imageBase64)
        put("mimeType", mimeType)
    }

    fun saveDiaryEntry(
        existingId: String?,
        className: String,
        title: String,
        diaryType: DiaryType,
        content: String,
        imageUrl: String?,
        additionalNotes: String,
        date: String
    ): JSONObject = JSONObject().apply {
        put("action", "saveDiaryEntry")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("className", className)
        put("title", title)
        put("diaryType", diaryType.name)
        put("content", content)
        if (!imageUrl.isNullOrBlank()) put("imageUrl", imageUrl)
        put("additionalNotes", additionalNotes)
        put("date", date)
    }

    fun saveTestSchedule(
        existingId: String?,
        className: String,
        subjectName: String,
        testDate: String,
        syllabus: String
    ): JSONObject = JSONObject().apply {
        put("action", "saveTestSchedule")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("className", className)
        put("subjectName", subjectName)
        put("testDate", testDate)
        put("syllabus", syllabus)
    }

    fun saveSyllabus(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String
    ): JSONObject = JSONObject().apply {
        put("action", "saveSyllabus")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("className", className)
        put("subjectName", subjectName)
        put("title", title)
        put("content", content)
    }

    fun publishResultBatch(
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        maximumMarks: Double,
        published: Boolean,
        rows: List<StudentMarkDraft>
    ): JSONObject = JSONObject().apply {
        put("action", "publishResultBatch")
        put("className", className)
        put("subjectName", subjectName)
        put("examName", examName)
        put("examDate", examDate)
        put("maximumMarks", maximumMarks)
        put("published", published)
        val rowsArray = JSONArray()
        rows.forEach { row ->
            rowsArray.put(
                JSONObject().apply {
                    put("studentName", row.studentName.trim())
                    put("obtainedMarks", row.obtainedMarksText.trim().toDouble())
                }
            )
        }
        put("rows", rowsArray)
    }

    fun updateResultRecord(
        resultId: String,
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        studentName: String,
        obtainedMarks: Double,
        maximumMarks: Double,
        published: Boolean
    ): JSONObject = JSONObject().apply {
        put("action", "updateResultRecord")
        put("resultId", resultId)
        put("className", className)
        put("subjectName", subjectName)
        put("examName", examName)
        put("examDate", examDate)
        put("studentName", studentName)
        put("obtainedMarks", obtainedMarks)
        put("maximumMarks", maximumMarks)
        put("published", published)
    }

    fun saveNote(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        date: String
    ): JSONObject = JSONObject().apply {
        put("action", "saveNote")
        if (!existingId.isNullOrBlank()) put("existingId", existingId)
        put("className", className)
        put("subjectName", subjectName)
        put("title", title)
        put("content", content)
        put("date", date)
    }

    fun parseErrorMessage(responseBody: String?, fallback: String): String {
        if (responseBody.isNullOrBlank()) return fallback
        return runCatching {
            JSONObject(responseBody).optString("error").takeIf { it.isNotBlank() }
        }.getOrNull() ?: fallback
    }

    fun parseUnlockResponse(statusCode: Int, responseBody: String?): PasscodeUnlockResult {
        val serverMsg = parseErrorMessage(responseBody, "Passcode verification failed.")
        return when (statusCode) {
            200 -> {
                val json = runCatching { JSONObject(responseBody.orEmpty()) }.getOrNull()
                val token = json?.optString("token").orEmpty()
                val expiresAt = json?.optLong("expiresAt", 0L) ?: 0L
                if (token.isNotBlank()) {
                    PasscodeUnlockResult.Success(token = token, expiresAtMillis = expiresAt)
                } else {
                    PasscodeUnlockResult.ServerError("Invalid session response from server.")
                }
            }
            401 -> PasscodeUnlockResult.InvalidPasscode(serverMsg)
            429 -> PasscodeUnlockResult.RateLimited(serverMsg)
            404, 503 -> PasscodeUnlockResult.ServerNotConfigured(serverMsg)
            else -> PasscodeUnlockResult.ServerError(serverMsg)
        }
    }

    fun resolveEndpointUrl(configuredUrl: String?): String {
        val trimmed = configuredUrl?.trim().orEmpty()
        return if (trimmed.startsWith("https://")) trimmed else DEFAULT_TEACHER_API_URL
    }

    const val DEFAULT_TEACHER_API_URL =
        "https://us-central1-gen-lang-client-0447731273.cloudfunctions.net/teacherApi"
}

class TeacherApiClient(
    configuredUrl: String = BuildConfig.TEACHER_API_URL,
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val endpointUrl: String = TeacherApiPayloads.resolveEndpointUrl(configuredUrl)
    private val queueMutex = Mutex()
    private val pendingPayloads = ArrayDeque<String>()

    private val _sessionToken = MutableStateFlow<String?>(null)
    val sessionToken: StateFlow<String?> = _sessionToken.asStateFlow()

    private val _tokenExpiresAtMillis = MutableStateFlow(0L)

    private val _pendingQueueCount = MutableStateFlow(0)
    val pendingQueueCount: StateFlow<Int> = _pendingQueueCount.asStateFlow()

    fun hasActiveSession(): Boolean {
        val token = _sessionToken.value ?: return false
        if (token.isBlank()) return false
        val expiresAt = _tokenExpiresAtMillis.value
        if (expiresAt > 0L && System.currentTimeMillis() >= expiresAt) {
            clearSession()
            return false
        }
        return true
    }

    fun clearSession() {
        _sessionToken.value = null
        _tokenExpiresAtMillis.value = 0L
    }

    suspend fun clearAll() {
        clearSession()
        queueMutex.withLock {
            pendingPayloads.clear()
            _pendingQueueCount.value = 0
        }
    }

    suspend fun verifyPasscode(passcode: String): PasscodeUnlockResult {
        val payload = TeacherApiPayloads.verifyPasscode(passcode).toString()
        return try {
            val (code, body) = executePost(payloadJson = payload, bearerToken = null)
            val result = TeacherApiPayloads.parseUnlockResponse(code, body)
            if (result is PasscodeUnlockResult.Success) {
                _sessionToken.value = result.token
                _tokenExpiresAtMillis.value = result.expiresAtMillis
            }
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            PasscodeUnlockResult.NetworkUnavailable(
                "Network unavailable. Connect to the internet to verify teacher passcode."
            )
        } catch (e: Exception) {
            PasscodeUnlockResult.ServerError(e.message ?: "Unable to verify passcode.")
        }
    }

    suspend fun uploadDiaryImage(
        className: String,
        imageBytes: ByteArray,
        mimeType: String,
        onProgress: (Float) -> Unit = {}
    ): String {
        val token = activeTokenOrThrow()
        onProgress(0.25f)
        val base64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        onProgress(0.55f)
        val payload = TeacherApiPayloads.uploadDiaryImage(
            className = className,
            imageBase64 = base64,
            mimeType = mimeType
        ).toString()
        val (code, body) = executeAuthorizedPost(payloadJson = payload, token = token)
        onProgress(0.90f)
        if (code != 200) {
            throw TeacherApiException(
                code,
                TeacherApiPayloads.parseErrorMessage(body, "Failed to upload diary image (HTTP $code).")
            )
        }
        val imageUrl = runCatching { JSONObject(body.orEmpty()).optString("imageUrl") }.getOrNull().orEmpty()
        if (imageUrl.isBlank()) {
            throw TeacherApiException(500, "Server did not return a valid image URL.")
        }
        return imageUrl
    }

    suspend fun executeWriteOrQueue(
        payload: JSONObject,
        isOnline: Boolean
    ): WriteOutcome {
        val token = activeTokenOrThrow()
        val payloadString = payload.toString()

        if (!isOnline) {
            enqueuePayload(payloadString)
            return WriteOutcome.QUEUED_OFFLINE
        }

        return try {
            val (code, body) = executeAuthorizedPost(payloadString, token)
            if (code in 200..299) {
                WriteOutcome.SYNCED
            } else {
                throw TeacherApiException(
                    code,
                    TeacherApiPayloads.parseErrorMessage(body, "Server write failed (HTTP $code).")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            enqueuePayload(payloadString)
            WriteOutcome.QUEUED_OFFLINE
        }
    }

    suspend fun flushPendingQueue(): Result<Int> {
        val token = _sessionToken.value ?: return Result.success(0)
        if (!hasActiveSession()) {
            return Result.failure(
                TeacherApiException(401, "Teacher session expired. Re-enter passcode to sync queued changes.")
            )
        }
        var syncedCount = 0
        return queueMutex.withLock {
            try {
                while (pendingPayloads.isNotEmpty()) {
                    val nextPayload = pendingPayloads.first()
                    val (code, body) = executeAuthorizedPost(nextPayload, token)
                    when {
                        code in 200..299 -> {
                            pendingPayloads.removeFirst()
                            syncedCount += 1
                            _pendingQueueCount.value = pendingPayloads.size
                        }
                        code == 400 -> {
                            // Drop permanently invalid payload so queue is not blocked forever
                            pendingPayloads.removeFirst()
                            _pendingQueueCount.value = pendingPayloads.size
                            return@withLock Result.failure(
                                TeacherApiException(
                                    code,
                                    TeacherApiPayloads.parseErrorMessage(body, "Queued item rejected by server.")
                                )
                            )
                        }
                        else -> {
                            return@withLock Result.failure(
                                TeacherApiException(
                                    code,
                                    TeacherApiPayloads.parseErrorMessage(body, "Background sync failed (HTTP $code).")
                                )
                            )
                        }
                    }
                }
                Result.success(syncedCount)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Result.success(syncedCount)
            }
        }
    }

    private suspend fun enqueuePayload(payloadString: String) {
        queueMutex.withLock {
            pendingPayloads.addLast(payloadString)
            _pendingQueueCount.value = pendingPayloads.size
        }
    }

    private fun activeTokenOrThrow(): String {
        val token = _sessionToken.value
        if (token.isNullOrBlank() || !hasActiveSession()) {
            throw TeacherApiException(
                401,
                "Teacher session expired or missing. Please re-enter the teacher passcode."
            )
        }
        return token
    }

    private suspend fun executeAuthorizedPost(payloadJson: String, token: String): Pair<Int, String?> {
        val result = executePost(payloadJson = payloadJson, bearerToken = token)
        if (result.first == 401) {
            clearSession()
        }
        return result
    }

    private suspend fun executePost(
        payloadJson: String,
        bearerToken: String?
    ): Pair<Int, String?> = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
        if (!bearerToken.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $bearerToken")
        }
        val call = httpClient.newCall(requestBuilder.build())
        call.awaitResponse()
    }

    private suspend fun Call.awaitResponse(): Pair<Int, String?> =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { cancel() }
            enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        val bodyString = runCatching { res.body?.string() }.getOrNull()
                        if (cont.isActive) {
                            cont.resume(res.code to bodyString)
                        }
                    }
                }
            })
        }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}
