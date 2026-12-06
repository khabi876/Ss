package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.NoteEntry
import com.example.model.ResultRecord
import com.example.model.SchoolClasses
import com.example.model.StudentMarkDraft
import com.example.model.SyllabusEntry
import com.example.model.TestSchedule
import com.example.model.UiState
import com.example.model.WriteOutcome
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storageMetadata
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class TeacherCloudAuthRequiredException(
    message: String = "Cloud write authorization required. Re-unlock with the teacher passcode (once teacherApi is deployed) or tap Verify Cloud Write Access with Google."
) : IllegalStateException(message)

class SchoolRepository(
    private val db: FirebaseFirestore,
    private val connectivityMonitor: ConnectivityMonitor? = null,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val auth: FirebaseAuth = Firebase.auth,
    private val teacherApiClient: TeacherApiClient? = null
) {
    constructor(
        context: Context,
        teacherApiClient: TeacherApiClient? = null
    ) : this(
        db = SchoolFirestoreProvider.getDatabase(context),
        connectivityMonitor = ConnectivityMonitor(context),
        teacherApiClient = teacherApiClient
    )

    val isOnline: StateFlow<Boolean> =
        connectivityMonitor?.isOnline ?: MutableStateFlow(true).asStateFlow()

    val apiSessionToken: StateFlow<String?> =
        teacherApiClient?.sessionToken ?: MutableStateFlow<String?>(null).asStateFlow()

    val apiPendingWritesCount: StateFlow<Int> =
        teacherApiClient?.pendingQueueCount ?: MutableStateFlow(0).asStateFlow()

    fun hasTeacherApiSession(): Boolean = teacherApiClient?.hasActiveSession() == true

    suspend fun verifyTeacherPasscodeSession(passcode: String): PasscodeUnlockResult {
        val client = teacherApiClient
            ?: return PasscodeUnlockResult.ServerNotConfigured("Teacher Cloud API client unavailable.")
        return client.verifyPasscode(passcode)
    }

    suspend fun flushPendingTeacherApiWrites(): Result<Int> {
        val client = teacherApiClient ?: return Result.success(0)
        return client.flushPendingQueue()
    }

    suspend fun clearTeacherApiSession() {
        teacherApiClient?.clearAll()
    }

    private fun useTeacherApi(): Boolean = teacherApiClient?.hasActiveSession() == true

    private val pendingByCollection = ConcurrentHashMap<String, Set<String>>()
    private val cacheByCollection = ConcurrentHashMap<String, Boolean>()

    private val _pendingDocumentIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingDocumentIds: StateFlow<Set<String>> = _pendingDocumentIds.asStateFlow()

    private val _hasPendingWrites = MutableStateFlow(false)
    val hasPendingWrites: StateFlow<Boolean> = _hasPendingWrites.asStateFlow()

    private val _isFromCache = MutableStateFlow(false)
    val isFromCache: StateFlow<Boolean> = _isFromCache.asStateFlow()

    private val _syncErrorMessage = MutableStateFlow<String?>(null)
    val syncErrorMessage: StateFlow<String?> = _syncErrorMessage.asStateFlow()

    fun clearSyncError() {
        _syncErrorMessage.value = null
    }

    private fun recordSnapshotMetadata(collectionKey: String, snapshot: QuerySnapshot) {
        val pendingIds = snapshot.documents
            .filter { it.metadata.hasPendingWrites() }
            .map { it.id }
            .toSet()
        pendingByCollection[collectionKey] = pendingIds
        cacheByCollection[collectionKey] = snapshot.metadata.isFromCache

        val allPending = pendingByCollection.values.flatten().toSet()
        _pendingDocumentIds.value = allPending
        _hasPendingWrites.value = snapshot.metadata.hasPendingWrites() || allPending.isNotEmpty()
        _isFromCache.value = cacheByCollection.values.any { it }
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw TeacherCloudAuthRequiredException()

    private fun <T> observeQueryState(
        collectionKey: String,
        label: String,
        query: Query,
        mapper: (QuerySnapshot) -> List<T>
    ): Flow<UiState<List<T>>> = channelFlow {
        send(UiState.Loading)
        var settled = false
        val timeoutJob: Job = launch {
            delay(3500L)
            if (!settled) {
                settled = true
                send(UiState.Success(emptyList()))
            }
        }

        query.snapshots(MetadataChanges.INCLUDE)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                timeoutJob.cancel()
                val rootError = firestoreError ?: error
                handleFirestoreError(rootError, OperationType.LIST, collectionKey)
                send(UiState.Error(rootError.toUserFriendlyFirestoreMessage("Failed to load $label.")))
            }
            .collect { snapshot ->
                recordSnapshotMetadata(collectionKey, snapshot)
                val items = mapper(snapshot)
                val waitingForServer =
                    !settled && items.isEmpty() && snapshot.metadata.isFromCache && isOnline.value
                if (!waitingForServer) {
                    settled = true
                    timeoutJob.cancel()
                    send(UiState.Success(items))
                }
            }
    }

    private suspend fun awaitOrQueueWrite(
        task: Task<Void>,
        operationType: OperationType,
        path: String
    ): WriteOutcome {
        task.addOnFailureListener { error ->
            handleFirestoreError(error, operationType, path)
            _syncErrorMessage.value = error.toUserFriendlyFirestoreMessage("Background sync failed.")
        }

        if (!isOnline.value) {
            return WriteOutcome.QUEUED_OFFLINE
        }

        val completedWithinWindow = withTimeoutOrNull(2500L) {
            task.await()
            true
        }
        return if (completedWithinWindow == true) {
            WriteOutcome.SYNCED
        } else {
            WriteOutcome.QUEUED_OFFLINE
        }
    }

    // --- ANNOUNCEMENTS ---

    fun observeAnnouncements(): Flow<UiState<List<Announcement>>> =
        observeQueryState(
            collectionKey = COL_ANNOUNCEMENTS,
            label = "announcements",
            query = db.collection(COL_ANNOUNCEMENTS)
        ) { snapshot ->
            snapshot.toObjects(
                Announcement::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<Announcement> { it.date }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }

    suspend fun saveAnnouncement(
        existingId: String?,
        title: String,
        message: String,
        targetClass: String,
        date: String,
        notifyStudents: Boolean
    ): Result<WriteOutcome> {
        val trimmedTitle = title.trim()
        val trimmedMessage = message.trim()
        val trimmedDate = date.trim()
        val path = if (existingId.isNullOrBlank()) COL_ANNOUNCEMENTS else "$COL_ANNOUNCEMENTS/$existingId"
        return try {
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) {
                "Announcement title must be between 1 and 150 characters."
            }
            require(trimmedMessage.isNotEmpty() && trimmedMessage.length <= 4000) {
                "Announcement message must be between 1 and 4000 characters."
            }
            require(targetClass in SchoolClasses.announcementTargets) {
                "Please select a valid target class."
            }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) {
                "Please select an announcement date."
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.saveAnnouncement(
                    existingId = existingId,
                    title = trimmedTitle,
                    message = trimmedMessage,
                    targetClass = targetClass,
                    date = trimmedDate,
                    notifyStudents = notifyStudents
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                val docRef = db.collection(COL_ANNOUNCEMENTS).document()
                val payload = mapOf(
                    "title" to trimmedTitle,
                    "message" to trimmedMessage,
                    "targetClass" to targetClass,
                    "date" to trimmedDate,
                    "notifyStudents" to notifyStudents,
                    "authorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload)
            } else {
                db.collection(COL_ANNOUNCEMENTS).document(existingId).update(
                    mapOf(
                        "title" to trimmedTitle,
                        "message" to trimmedMessage,
                        "targetClass" to targetClass,
                        "date" to trimmedDate,
                        "notifyStudents" to notifyStudents,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            Result.success(awaitOrQueueWrite(task, op, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<WriteOutcome> =
        deleteDocument(COL_ANNOUNCEMENTS, "deleteAnnouncement", id)

    // --- ATTENDANCE ---

    fun observeAttendanceForClass(className: String): Flow<UiState<List<AttendanceRecord>>> =
        observeQueryState(
            collectionKey = COL_ATTENDANCE,
            label = "attendance",
            query = db.collection(COL_ATTENDANCE).whereEqualTo("className", className)
        ) { snapshot ->
            snapshot.toObjects(
                AttendanceRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedByDescending { it.date }
        }

    suspend fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>
    ): Result<WriteOutcome> {
        val cleanedNames = absentStudents.map { it.trim() }.filter { it.isNotEmpty() }
        val trimmedDate = date.trim()
        val docId = existingId?.takeIf { it.isNotBlank() }
            ?: "${className.replace("-", "_")}_$trimmedDate".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val path = "$COL_ATTENDANCE/$docId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Please select a date." }
            require(cleanedNames.size <= 200) { "Maximum 200 absent student entries allowed." }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.publishAttendance(
                    existingId = existingId,
                    className = className,
                    date = trimmedDate,
                    absentStudents = cleanedNames
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val docRef = db.collection(COL_ATTENDANCE).document(docId)
            val existingSnapshot = if (isOnline.value) {
                withTimeoutOrNull(1200L) { docRef.get(Source.DEFAULT).await() }
                    ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            } else {
                runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            }

            val task = if (existingSnapshot?.exists() == true) {
                docRef.update(
                    mapOf(
                        "className" to className,
                        "date" to trimmedDate,
                        "absentStudents" to cleanedNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "className" to className,
                        "date" to trimmedDate,
                        "absentStudents" to cleanedNames,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            Result.success(awaitOrQueueWrite(task, OperationType.WRITE, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendance(id: String): Result<WriteOutcome> =
        deleteDocument(COL_ATTENDANCE, "deleteAttendance", id)

    // --- DIARY ---

    fun observeDiaryForClass(className: String): Flow<UiState<List<DiaryEntry>>> =
        observeQueryState(
            collectionKey = COL_DIARY,
            label = "diary",
            query = db.collection(COL_DIARY).whereEqualTo("className", className)
        ) { snapshot ->
            snapshot.toObjects(
                DiaryEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<DiaryEntry> { it.date }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }

    suspend fun uploadDiaryImage(
        className: String,
        imageUri: Uri,
        contentResolver: ContentResolver,
        onProgress: (Float) -> Unit = {}
    ): Result<String> {
        return try {
            require(isOnline.value) {
                "You are currently offline. Connect to the internet to upload a diary image, or publish a Text Diary offline."
            }
            require(className in SchoolClasses.classes) { "Please select a valid class." }

            val mimeType = contentResolver.getType(imageUri) ?: "image/jpeg"
            require(mimeType.startsWith("image/")) { "Only image files are allowed for diary uploads." }

            val fileSize = contentResolver.query(imageUri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0) cursor.getLong(idx) else null
                    } else null
                }
            if (fileSize != null && fileSize > 5L * 1024L * 1024L) {
                throw IllegalArgumentException("Image file must be smaller than 5 MB.")
            }

            onProgress(0.05f)
            val bytes = contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected image.")
            require(bytes.size <= 5 * 1024 * 1024) { "Image file must be smaller than 5 MB." }

            if (useTeacherApi()) {
                val url = teacherApiClient!!.uploadDiaryImage(
                    className = className,
                    imageBytes = bytes,
                    mimeType = mimeType,
                    onProgress = onProgress
                )
                return Result.success(url)
            }

            requireUserId()
            val safeClass = className.replace("-", "_")
            val fileName = "${UUID.randomUUID()}.jpg"
            val ref = storage.reference.child("diary_images/$safeClass/$fileName")
            val metadata = storageMetadata { contentType = mimeType }

            onProgress(0.10f)
            val uploadTask = ref.putBytes(bytes, metadata)
            uploadTask.addOnProgressListener { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1L)
                val fraction = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                onProgress(0.10f + fraction * 0.80f)
            }
            uploadTask.await()
            onProgress(0.92f)
            val url = ref.downloadUrl.await().toString()
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is TeacherApiException) {
                return Result.failure(e)
            }
            val msg = e.message.orEmpty()
            val friendly = if (msg.contains("404") || msg.contains("Object does not exist") || msg.contains("Not Found")) {
                IllegalStateException(
                    "Firebase Storage is not enabled yet in Firebase Console. Enable Storage in your project or publish a Text Diary."
                )
            } else e
            Result.failure(friendly)
        }
    }

    suspend fun saveDiaryEntry(
        existingId: String?,
        className: String,
        title: String,
        diaryType: DiaryType,
        content: String,
        imageUrl: String?,
        additionalNotes: String,
        date: String
    ): Result<WriteOutcome> {
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedNotes = additionalNotes.trim()
        val trimmedDate = date.trim()
        val cleanImageUrl = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        val path = if (existingId.isNullOrBlank()) COL_DIARY else "$COL_DIARY/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) {
                "Diary title must be between 1 and 150 characters."
            }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) {
                "Please select a diary date."
            }
            if (diaryType == DiaryType.TEXT) {
                require(trimmedContent.isNotEmpty()) { "Please enter diary content." }
            } else {
                require(!cleanImageUrl.isNullOrBlank()) { "Please select and upload a diary image." }
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.saveDiaryEntry(
                    existingId = existingId,
                    className = className,
                    title = trimmedTitle,
                    diaryType = diaryType,
                    content = trimmedContent,
                    imageUrl = cleanImageUrl,
                    additionalNotes = trimmedNotes,
                    date = trimmedDate
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "className" to className,
                    "title" to trimmedTitle,
                    "diaryType" to diaryType.name,
                    "content" to trimmedContent,
                    "imageUrl" to cleanImageUrl,
                    "additionalNotes" to trimmedNotes,
                    "date" to trimmedDate,
                    "authorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection(COL_DIARY).document().set(payload)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "className" to className,
                    "title" to trimmedTitle,
                    "diaryType" to diaryType.name,
                    "content" to trimmedContent,
                    "additionalNotes" to trimmedNotes,
                    "date" to trimmedDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanImageUrl != null) {
                    updates["imageUrl"] = cleanImageUrl
                }
                db.collection(COL_DIARY).document(existingId).update(updates)
            }
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            Result.success(awaitOrQueueWrite(task, op, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteDiaryEntry(id: String): Result<WriteOutcome> =
        deleteDocument(COL_DIARY, "deleteDiaryEntry", id)

    // --- TEST SCHEDULES ---

    fun observeTestSchedulesForClass(className: String): Flow<UiState<List<TestSchedule>>> =
        observeQueryState(
            collectionKey = COL_TEST_SCHEDULES,
            label = "test schedules",
            query = db.collection(COL_TEST_SCHEDULES).whereEqualTo("className", className)
        ) { snapshot ->
            snapshot.toObjects(
                TestSchedule::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedBy { it.testDate }
        }

    suspend fun saveTestSchedule(
        existingId: String?,
        className: String,
        subjectName: String,
        testDate: String,
        syllabus: String
    ): Result<WriteOutcome> {
        val trimmedSubject = subjectName.trim()
        val trimmedDate = testDate.trim()
        val trimmedSyllabus = syllabus.trim()
        val path = if (existingId.isNullOrBlank()) COL_TEST_SCHEDULES else "$COL_TEST_SCHEDULES/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) {
                "Subject name is required (max 100 chars)."
            }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) {
                "Test date is required."
            }
            require(trimmedSyllabus.isNotEmpty() && trimmedSyllabus.length <= 3000) {
                "Test syllabus is required."
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.saveTestSchedule(
                    existingId = existingId,
                    className = className,
                    subjectName = trimmedSubject,
                    testDate = trimmedDate,
                    syllabus = trimmedSyllabus
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                db.collection(COL_TEST_SCHEDULES).document().set(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "testDate" to trimmedDate,
                        "syllabus" to trimmedSyllabus,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                db.collection(COL_TEST_SCHEDULES).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "testDate" to trimmedDate,
                        "syllabus" to trimmedSyllabus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            Result.success(awaitOrQueueWrite(task, op, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteTestSchedule(id: String): Result<WriteOutcome> =
        deleteDocument(COL_TEST_SCHEDULES, "deleteTestSchedule", id)

    // --- SYLLABUS ---

    fun observeSyllabusForClass(className: String): Flow<UiState<List<SyllabusEntry>>> =
        observeQueryState(
            collectionKey = COL_SYLLABUS,
            label = "syllabus",
            query = db.collection(COL_SYLLABUS).whereEqualTo("className", className)
        ) { snapshot ->
            snapshot.toObjects(
                SyllabusEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(compareBy<SyllabusEntry> { it.subjectName }.thenBy { it.title })
        }

    suspend fun saveSyllabus(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String
    ): Result<WriteOutcome> {
        val trimmedSubject = subjectName.trim()
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val path = if (existingId.isNullOrBlank()) COL_SYLLABUS else "$COL_SYLLABUS/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) {
                "Subject name is required."
            }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) {
                "Syllabus title is required."
            }
            require(trimmedContent.isNotEmpty() && trimmedContent.length <= 8000) {
                "Syllabus content is required."
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.saveSyllabus(
                    existingId = existingId,
                    className = className,
                    subjectName = trimmedSubject,
                    title = trimmedTitle,
                    content = trimmedContent
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                db.collection(COL_SYLLABUS).document().set(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "title" to trimmedTitle,
                        "content" to trimmedContent,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                db.collection(COL_SYLLABUS).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "title" to trimmedTitle,
                        "content" to trimmedContent,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            Result.success(awaitOrQueueWrite(task, op, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteSyllabus(id: String): Result<WriteOutcome> =
        deleteDocument(COL_SYLLABUS, "deleteSyllabus", id)

    // --- RESULTS ---

    fun observePublishedResultsForClass(className: String): Flow<UiState<List<ResultRecord>>> =
        observeQueryState(
            collectionKey = COL_RESULTS,
            label = "results",
            query = db.collection(COL_RESULTS)
                .whereEqualTo("className", className)
                .whereEqualTo("published", true)
        ) { snapshot ->
            snapshot.toObjects(
                ResultRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareBy<ResultRecord> { it.subjectName }
                    .thenByDescending { it.examDate }
                    .thenByDescending { it.obtainedMarks }
                    .thenBy { it.studentName }
            )
        }

    fun observeTeacherResultsForClass(className: String): Flow<UiState<List<ResultRecord>>> {
        val query = if (auth.currentUser != null) {
            db.collection(COL_RESULTS).whereEqualTo("className", className)
        } else {
            db.collection(COL_RESULTS).whereEqualTo("className", className).whereEqualTo("published", true)
        }
        return observeQueryState(
            collectionKey = COL_RESULTS,
            label = "results",
            query = query
        ) { snapshot ->
            snapshot.toObjects(
                ResultRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareBy<ResultRecord> { it.subjectName }
                    .thenByDescending { it.examDate }
                    .thenBy { it.studentName }
            )
        }
    }

    suspend fun publishResultBatch(
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        maximumMarks: Double,
        published: Boolean,
        rows: List<StudentMarkDraft>
    ): Result<WriteOutcome> {
        val trimmedSubject = subjectName.trim()
        val trimmedExam = examName.trim()
        val trimmedDate = examDate.trim()
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) { "Subject name is required." }
            require(trimmedExam.isNotEmpty() && trimmedExam.length <= 120) { "Exam name is required." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Exam date is required." }
            require(maximumMarks > 0.0) { "Maximum marks must be greater than 0." }

            val validRows = rows.filter { it.studentName.isNotBlank() || it.obtainedMarksText.isNotBlank() }
            require(validRows.isNotEmpty()) { "Add at least one student result row." }

            validRows.forEach { row ->
                val name = row.studentName.trim()
                val marks = row.obtainedMarksText.trim().toDoubleOrNull()
                    ?: throw IllegalArgumentException("Enter valid numeric marks for ${name.ifEmpty { "student" }}.")
                require(name.isNotEmpty() && name.length <= 120) { "Student name is required for every row." }
                require(marks >= 0.0 && marks <= maximumMarks) {
                    "Marks for $name must be between 0 and $maximumMarks."
                }
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.publishResultBatch(
                    className = className,
                    subjectName = trimmedSubject,
                    examName = trimmedExam,
                    examDate = trimmedDate,
                    maximumMarks = maximumMarks,
                    published = published,
                    rows = validRows
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val batch = db.batch()
            validRows.forEach { row ->
                val name = row.studentName.trim()
                val marks = row.obtainedMarksText.trim().toDouble()
                val pct = ((marks / maximumMarks) * 10000.0).roundToInt() / 100.0
                val docRef = db.collection(COL_RESULTS).document()
                batch.set(
                    docRef,
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "examName" to trimmedExam,
                        "examDate" to trimmedDate,
                        "studentName" to name,
                        "obtainedMarks" to marks,
                        "maximumMarks" to maximumMarks,
                        "percentage" to pct,
                        "published" to published,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val task = batch.commit()
            Result.success(awaitOrQueueWrite(task, OperationType.CREATE, COL_RESULTS))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, COL_RESULTS)
            Result.failure(e)
        }
    }

    suspend fun updateResultRecord(
        resultId: String,
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        studentName: String,
        obtainedMarks: Double,
        maximumMarks: Double,
        published: Boolean
    ): Result<WriteOutcome> {
        val path = "$COL_RESULTS/$resultId"
        return try {
            require(resultId.isNotBlank()) { "Result ID is required." }
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(subjectName.trim().isNotEmpty()) { "Subject name is required." }
            require(examName.trim().isNotEmpty()) { "Exam name is required." }
            require(examDate.trim().isNotEmpty()) { "Exam date is required." }
            require(studentName.trim().isNotEmpty()) { "Student name is required." }
            require(maximumMarks > 0.0) { "Maximum marks must be greater than 0." }
            require(obtainedMarks >= 0.0 && obtainedMarks <= maximumMarks) {
                "Obtained marks must be between 0 and $maximumMarks."
            }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.updateResultRecord(
                    resultId = resultId,
                    className = className,
                    subjectName = subjectName.trim(),
                    examName = examName.trim(),
                    examDate = examDate.trim(),
                    studentName = studentName.trim(),
                    obtainedMarks = obtainedMarks,
                    maximumMarks = maximumMarks,
                    published = published
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            requireUserId()
            val pct = ((obtainedMarks / maximumMarks) * 10000.0).roundToInt() / 100.0
            val task = db.collection(COL_RESULTS).document(resultId).update(
                mapOf(
                    "className" to className,
                    "subjectName" to subjectName.trim(),
                    "examName" to examName.trim(),
                    "examDate" to examDate.trim(),
                    "studentName" to studentName.trim(),
                    "obtainedMarks" to obtainedMarks,
                    "maximumMarks" to maximumMarks,
                    "percentage" to pct,
                    "published" to published,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            Result.success(awaitOrQueueWrite(task, OperationType.UPDATE, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteResultRecord(id: String): Result<WriteOutcome> =
        deleteDocument(COL_RESULTS, "deleteResultRecord", id)

    // --- NOTES ---

    fun observeNotesForClass(className: String): Flow<UiState<List<NoteEntry>>> =
        observeQueryState(
            collectionKey = COL_NOTES,
            label = "notes",
            query = db.collection(COL_NOTES).whereEqualTo("className", className)
        ) { snapshot ->
            snapshot.toObjects(
                NoteEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<NoteEntry> { it.date }
                    .thenBy { it.subjectName }
            )
        }

    suspend fun saveNote(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        date: String
    ): Result<WriteOutcome> {
        val trimmedSubject = subjectName.trim()
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedDate = date.trim()
        val path = if (existingId.isNullOrBlank()) COL_NOTES else "$COL_NOTES/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) { "Subject is required." }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) { "Note title is required." }
            require(trimmedContent.isNotEmpty() && trimmedContent.length <= 10000) { "Note content is required." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Upload date is required." }

            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.saveNote(
                    existingId = existingId,
                    className = className,
                    subjectName = trimmedSubject,
                    title = trimmedTitle,
                    content = trimmedContent,
                    date = trimmedDate
                )
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                db.collection(COL_NOTES).document().set(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "title" to trimmedTitle,
                        "content" to trimmedContent,
                        "date" to trimmedDate,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                db.collection(COL_NOTES).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "title" to trimmedTitle,
                        "content" to trimmedContent,
                        "date" to trimmedDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val op = if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            Result.success(awaitOrQueueWrite(task, op, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE,
                path
            )
            Result.failure(e)
        }
    }

    suspend fun deleteNote(id: String): Result<WriteOutcome> =
        deleteDocument(COL_NOTES, "deleteNote", id)

    private suspend fun deleteDocument(
        collection: String,
        apiAction: String,
        id: String
    ): Result<WriteOutcome> {
        val path = "$collection/$id"
        return try {
            require(id.isNotBlank()) { "Document ID must not be blank." }
            if (useTeacherApi()) {
                val payload = TeacherApiPayloads.deleteById(apiAction, id)
                return Result.success(teacherApiClient!!.executeWriteOrQueue(payload, isOnline.value))
            }
            requireUserId()
            val task = db.collection(collection).document(id).delete()
            Result.success(awaitOrQueueWrite(task, OperationType.DELETE, path))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val COL_ANNOUNCEMENTS = "announcements"
        const val COL_ATTENDANCE = "attendance"
        const val COL_DIARY = "diary"
        const val COL_TEST_SCHEDULES = "testSchedules"
        const val COL_SYLLABUS = "syllabus"
        const val COL_RESULTS = "results"
        const val COL_NOTES = "notes"
    }
}
