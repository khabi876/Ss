package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.ExpiryPolicy
import com.example.model.NoteEntry
import com.example.model.PdfValidation
import com.example.model.ResultPdfEntry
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
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.Source
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.StorageReference
import com.google.firebase.storage.storageMetadata
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class TeacherCloudAuthRequiredException(
    message: String = "Please sign in with your Google account after entering the teacher passcode to publish updates."
) : IllegalStateException(message)

class SchoolRepository(
    private val db: FirebaseFirestore,
    private val connectivityMonitor: ConnectivityMonitor? = null,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = SchoolFirestoreProvider.getDatabase(context),
        connectivityMonitor = ConnectivityMonitor(context)
    )

    val isOnline: StateFlow<Boolean> =
        connectivityMonitor?.isOnline ?: MutableStateFlow(true).asStateFlow()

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

    @Volatile
    private var storageBucketUnavailable = false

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

    /**
     * Permanently enrolls the signed-in Google account in `/teachers/{uid}` so any passcode-verified
     * teacher using any verified Google account receives permanent Firestore write rights.
     */
    suspend fun ensureTeacherEnrolled(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val path = "$COL_TEACHERS/$uid"
        return try {
            val docRef = db.collection(COL_TEACHERS).document(uid)
            val existing = if (isOnline.value) {
                withTimeoutOrNull(4500L) { docRef.get(Source.SERVER).await() }
                    ?: runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            } else {
                runCatching { docRef.get(Source.CACHE).await() }.getOrNull()
            }

            if (existing?.exists() == true) {
                val isActive = existing.getBoolean("active") ?: false
                if (!isActive) {
                    return Result.failure(
                        IllegalStateException(
                            "This Google account has been deactivated by the school administrator."
                        )
                    )
                }
                return Result.success(Unit)
            }

            val rawName = user.displayName?.trim()?.takeIf { it.isNotEmpty() }
                ?: user.email?.substringBefore('@')?.trim()?.takeIf { it.isNotEmpty() }
                ?: "Teacher"
            val displayName = rawName.take(100)

            val task = docRef.set(
                mapOf(
                    "displayName" to displayName,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            if (isOnline.value) {
                task.await()
            } else {
                awaitOrQueueWrite(task, OperationType.CREATE, path)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun <T> fetchQueryState(
        collectionKey: String,
        label: String,
        query: Query,
        mapper: (QuerySnapshot) -> List<T>
    ): UiState<List<T>> {
        return try {
            val serverSnapshot = if (isOnline.value) {
                try {
                    withTimeoutOrNull(10_000L) {
                        query.get(Source.SERVER).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val firestoreError = generateSequence<Throwable>(e) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError != null &&
                        firestoreError.code != FirebaseFirestoreException.Code.UNAVAILABLE &&
                        firestoreError.code != FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                    ) {
                        throw e
                    }
                    null
                }
            } else null

            if (serverSnapshot != null) {
                recordSnapshotMetadata(collectionKey, serverSnapshot)
                return UiState.Success(mapper(serverSnapshot))
            }

            val cachedSnapshot = query.get(Source.CACHE).await()
            if (!cachedSnapshot.isEmpty || !isOnline.value) {
                recordSnapshotMetadata(collectionKey, cachedSnapshot)
                UiState.Success(mapper(cachedSnapshot))
            } else {
                UiState.Error("Connection timed out while loading $label. Tap Refresh to try again.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val cached = runCatching { query.get(Source.CACHE).await() }.getOrNull()
            if (cached != null && !cached.isEmpty) {
                recordSnapshotMetadata(collectionKey, cached)
                UiState.Success(mapper(cached))
            } else {
                val firestoreError = generateSequence<Throwable>(e) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                val rootError = firestoreError ?: e
                handleFirestoreError(rootError, OperationType.LIST, collectionKey)
                UiState.Error(rootError.toUserFriendlyFirestoreMessage("Failed to load $label."))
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

    private suspend fun purgeExpiredDocuments(
        collectionName: String,
        expiredIds: List<String>,
        mediaUrlsToDelete: List<String> = emptyList()
    ) {
        if (expiredIds.isEmpty() || auth.currentUser == null || !isOnline.value) return
        val cleanIds = expiredIds.filter { it.isNotBlank() }.distinct()
        cleanIds.chunked(400).forEach { chunk ->
            runCatching {
                val batch = db.batch()
                chunk.forEach { docId ->
                    batch.delete(db.collection(collectionName).document(docId))
                }
                withTimeoutOrNull(3000L) { batch.commit().await() }
            }
        }
        val cleanMediaUrls = mediaUrlsToDelete
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        cleanMediaUrls
            .filter { it.startsWith("https://") }
            .forEach { url ->
                runCatching {
                    withTimeoutOrNull(2000L) {
                        referenceFromDownloadUrl(url).delete().await()
                    }
                }
            }
        cleanMediaUrls
            .mapNotNull { FirestoreMediaStore.extractMediaId(it) }
            .distinct()
            .forEach { mediaId ->
                runCatching {
                    FirestoreMediaStore.deleteMediaById(db, mediaId)
                }
            }
    }

    private fun alternateStorageOrNull(): FirebaseStorage? {
        val app = storage.app
        val projectId = app.options.projectId?.trim().takeIf { !it.isNullOrEmpty() } ?: return null
        val currentBucket = storage.reference.bucket.removePrefix("gs://").trim()
        val altBucket = when {
            currentBucket.endsWith(".firebasestorage.app") -> "$projectId.appspot.com"
            currentBucket.endsWith(".appspot.com") -> "$projectId.firebasestorage.app"
            else -> "$projectId.appspot.com"
        }
        if (altBucket == currentBucket) return null
        return runCatching { FirebaseStorage.getInstance(app, "gs://$altBucket") }.getOrNull()
    }

    private fun referenceFromDownloadUrl(url: String): StorageReference {
        val segments = runCatching { Uri.parse(url).pathSegments }.getOrNull().orEmpty()
        val bIndex = segments.indexOf("b")
        val bucket = if (bIndex >= 0 && bIndex + 1 < segments.size) segments[bIndex + 1] else null
        val targetStorage = if (!bucket.isNullOrBlank()) {
            runCatching { FirebaseStorage.getInstance(storage.app, "gs://$bucket") }.getOrDefault(storage)
        } else {
            storage
        }
        return targetStorage.getReferenceFromUrl(url)
    }

    private fun Throwable.isStorageNotFoundError(): Boolean {
        val storageErr = generateSequence(this) { it.cause }
            .filterIsInstance<StorageException>()
            .firstOrNull()
        if (storageErr != null) {
            if (storageErr.errorCode == StorageException.ERROR_BUCKET_NOT_FOUND ||
                storageErr.errorCode == StorageException.ERROR_PROJECT_NOT_FOUND ||
                storageErr.errorCode == StorageException.ERROR_OBJECT_NOT_FOUND ||
                storageErr.httpResultCode == 404
            ) {
                return true
            }
        }
        val msg = message.orEmpty()
        return msg.contains("404") ||
            msg.contains("Object does not exist", ignoreCase = true) ||
            msg.contains("Not Found", ignoreCase = true)
    }

    private fun Throwable.toFriendlyStorageException(isImage: Boolean): Throwable {
        val storageErr = generateSequence(this) { it.cause }
            .filterIsInstance<StorageException>()
            .firstOrNull()
        val projectId = storage.app.options.projectId?.takeIf { it.isNotBlank() } ?: "your Firebase project"
        if (storageErr?.errorCode == StorageException.ERROR_NOT_AUTHORIZED || storageErr?.httpResultCode == 403) {
            return IllegalStateException(
                "Upload blocked by Firebase Storage rules (403). Open Firebase Console ($projectId) > Storage > Rules and publish storage.rules."
            )
        }
        if (isStorageNotFoundError()) {
            return IllegalStateException(
                if (isImage) {
                    "Firebase Storage is not enabled yet in Firebase Console ($projectId). Open Build > Storage > Get Started or publish a Text Diary."
                } else {
                    "Firebase Storage is not enabled yet in Firebase Console ($projectId). Open Build > Storage > Get Started and publish storage.rules to upload PDFs."
                }
            )
        }
        return this
    }

    private suspend fun uploadBytesWithBucketFallback(
        objectPath: String,
        bytes: ByteArray,
        metadata: StorageMetadata,
        onProgress: (Float) -> Unit
    ): String {
        suspend fun execute(targetStorage: FirebaseStorage): String {
            val ref = targetStorage.reference.child(objectPath)
            val task = ref.putBytes(bytes, metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1L)
                val fraction = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                onProgress(0.10f + fraction * 0.80f)
            }
            task.await()
            onProgress(0.92f)
            return ref.downloadUrl.await().toString()
        }

        return try {
            execute(storage)
        } catch (e: CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            val alt = alternateStorageOrNull()
            if (alt != null && primaryError.isStorageNotFoundError()) {
                execute(alt)
            } else {
                throw primaryError
            }
        }
    }

    private suspend fun uploadFileWithBucketFallback(
        objectPath: String,
        fileUri: Uri,
        metadata: StorageMetadata,
        onProgress: (Float) -> Unit
    ): String {
        suspend fun execute(targetStorage: FirebaseStorage): String {
            val ref = targetStorage.reference.child(objectPath)
            val task = ref.putFile(fileUri, metadata)
            task.addOnProgressListener { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1L)
                val fraction = (snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                onProgress(0.12f + fraction * 0.78f)
            }
            task.await()
            onProgress(0.94f)
            return ref.downloadUrl.await().toString()
        }

        return try {
            execute(storage)
        } catch (e: CancellationException) {
            throw e
        } catch (primaryError: Exception) {
            val alt = alternateStorageOrNull()
            if (alt != null && primaryError.isStorageNotFoundError()) {
                execute(alt)
            } else {
                throw primaryError
            }
        }
    }

    // --- ANNOUNCEMENTS ---

    suspend fun fetchAnnouncements(): UiState<List<Announcement>> =
        fetchQueryState(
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
        deleteDocument(COL_ANNOUNCEMENTS, id)

    // --- ATTENDANCE ---

    suspend fun fetchAttendanceForClass(className: String): UiState<List<AttendanceRecord>> {
        val expiredToPurge = mutableListOf<String>()
        val result = fetchQueryState(
            collectionKey = COL_ATTENDANCE,
            label = "attendance",
            query = db.collection(COL_ATTENDANCE).whereEqualTo("className", className)
        ) { snapshot ->
            val nowMillis = System.currentTimeMillis()
            val all = snapshot.toObjects(
                AttendanceRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val (expired, active) = all.partition {
                ExpiryPolicy.isExpired(it.expiresAt, it.createdAt, it.expiryDays, nowMillis)
            }
            expiredToPurge.addAll(expired.map { it.id })
            active.sortedByDescending { it.date }
        }
        purgeExpiredDocuments(COL_ATTENDANCE, expiredToPurge)
        return result
    }

    suspend fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>,
        expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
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
            require(expiryDays in ExpiryPolicy.MIN_EXPIRY_DAYS..ExpiryPolicy.MAX_EXPIRY_DAYS) {
                "Expiry days must be between ${ExpiryPolicy.MIN_EXPIRY_DAYS} and ${ExpiryPolicy.MAX_EXPIRY_DAYS}."
            }

            val uid = requireUserId()
            val expiresAt = ExpiryPolicy.computeExpiresAt(expiryDays)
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
                        "expiryDays" to expiryDays,
                        "expiresAt" to expiresAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                docRef.set(
                    mapOf(
                        "className" to className,
                        "date" to trimmedDate,
                        "absentStudents" to cleanedNames,
                        "expiryDays" to expiryDays,
                        "expiresAt" to expiresAt,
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
        deleteDocument(COL_ATTENDANCE, id)

    // --- DIARY ---

    suspend fun fetchDiaryForClass(className: String): UiState<List<DiaryEntry>> {
        val expiredToPurge = mutableListOf<String>()
        val expiredMediaUrls = mutableListOf<String>()
        val result = fetchQueryState(
            collectionKey = COL_DIARY,
            label = "diary",
            query = db.collection(COL_DIARY).whereEqualTo("className", className)
        ) { snapshot ->
            val nowMillis = System.currentTimeMillis()
            val all = snapshot.toObjects(
                DiaryEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val (expired, active) = all.partition {
                ExpiryPolicy.isExpired(it.expiresAt, it.createdAt, it.expiryDays, nowMillis)
            }
            expiredToPurge.addAll(expired.map { it.id })
            expired.forEach { item ->
                item.imageUrl?.takeIf { it.isNotBlank() }?.let { expiredMediaUrls.add(it) }
                item.pdfUrl?.takeIf { it.isNotBlank() }?.let { expiredMediaUrls.add(it) }
            }
            active.sortedWith(
                compareByDescending<DiaryEntry> { it.date }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }
        purgeExpiredDocuments(COL_DIARY, expiredToPurge, expiredMediaUrls)
        return result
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

            val uid = requireUserId()
            val safeClass = className.replace("-", "_")
            val fileName = "${UUID.randomUUID()}.jpg"
            val metadata = storageMetadata { contentType = mimeType }

            onProgress(0.10f)
            val url = if (storageBucketUnavailable) {
                FirestoreMediaStore.uploadImageBytes(
                    db = db,
                    folder = "diary_images",
                    className = className,
                    fileName = fileName,
                    mimeType = mimeType,
                    rawBytes = bytes,
                    authorUid = uid,
                    onProgress = onProgress
                )
            } else {
                try {
                    uploadBytesWithBucketFallback(
                        objectPath = "diary_images/$safeClass/$fileName",
                        bytes = bytes,
                        metadata = metadata,
                        onProgress = onProgress
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryError: Exception) {
                    if (primaryError.isStorageNotFoundError()) {
                        storageBucketUnavailable = true
                        FirestoreMediaStore.uploadImageBytes(
                            db = db,
                            folder = "diary_images",
                            className = className,
                            fileName = fileName,
                            mimeType = mimeType,
                            rawBytes = bytes,
                            authorUid = uid,
                            onProgress = onProgress
                        )
                    } else {
                        throw primaryError
                    }
                }
            }
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isFirestoreError = e is FirebaseFirestoreException ||
                generateSequence<Throwable>(e) { it.cause }.any { it is FirebaseFirestoreException }
            val friendly = if (isFirestoreError) {
                IllegalStateException(e.toUserFriendlyFirestoreMessage("Failed to upload diary image."), e)
            } else {
                e.toFriendlyStorageException(isImage = true)
            }
            Result.failure(friendly)
        }
    }

    suspend fun uploadPdfDocument(
        folder: String,
        className: String,
        pdfUri: Uri,
        contentResolver: ContentResolver,
        onProgress: (Float) -> Unit = {}
    ): Result<Pair<String, String>> {
        return try {
            require(isOnline.value) {
                "You are currently offline. Connect to the internet to upload a PDF document."
            }
            require(folder in setOf(FOLDER_DIARY_PDFS, FOLDER_NOTES_PDFS, FOLDER_RESULT_PDFS)) {
                "Invalid PDF storage folder."
            }
            require(className in SchoolClasses.classes) { "Please select a valid class." }

            var queriedName: String? = null
            var queriedSize: Long? = null
            contentResolver.query(
                pdfUri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) queriedName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) queriedSize = cursor.getLong(sizeIdx)
                }
            }

            val mimeType = contentResolver.getType(pdfUri)?.lowercase().orEmpty()
            val safeDisplayName = PdfValidation.sanitizePdfFileName(queriedName)
            require(
                mimeType == "application/pdf" ||
                    mimeType.endsWith("/pdf") ||
                    mimeType.isBlank() ||
                    queriedName?.lowercase()?.endsWith(".pdf") == true
            ) {
                "Only PDF (.pdf) documents are allowed."
            }
            if (queriedSize != null && queriedSize!! > PdfValidation.MAX_PDF_BYTES) {
                throw IllegalArgumentException("PDF file must be smaller than 20 MB.")
            }

            onProgress(0.06f)
            val header = ByteArray(5)
            var headerRead = 0
            var totalBytes = 0L
            contentResolver.openInputStream(pdfUri)?.use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count <= 0) break
                    if (headerRead < header.size) {
                        val copyLen = minOf(count, header.size - headerRead)
                        System.arraycopy(buffer, 0, header, headerRead, copyLen)
                        headerRead += copyLen
                    }
                    totalBytes += count
                    if (totalBytes > PdfValidation.MAX_PDF_BYTES) {
                        throw IllegalArgumentException("PDF file must be smaller than 20 MB.")
                    }
                }
            } ?: throw IllegalStateException("Unable to read selected PDF file.")

            require(headerRead == header.size && PdfValidation.hasPdfHeader(header)) {
                "The selected file does not appear to be a valid PDF document."
            }

            val uid = requireUserId()
            val safeClass = className.replace("-", "_")
            val remoteFileName = "${UUID.randomUUID()}.pdf"
            val metadata = storageMetadata { contentType = "application/pdf" }

            onProgress(0.12f)
            val url = if (storageBucketUnavailable) {
                FirestoreMediaStore.uploadPdfFromUri(
                    db = db,
                    contentResolver = contentResolver,
                    folder = folder,
                    className = className,
                    fileName = safeDisplayName,
                    pdfUri = pdfUri,
                    authorUid = uid,
                    onProgress = onProgress
                )
            } else {
                try {
                    uploadFileWithBucketFallback(
                        objectPath = "$folder/$safeClass/$remoteFileName",
                        fileUri = pdfUri,
                        metadata = metadata,
                        onProgress = onProgress
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (primaryError: Exception) {
                    if (primaryError.isStorageNotFoundError()) {
                        storageBucketUnavailable = true
                        FirestoreMediaStore.uploadPdfFromUri(
                            db = db,
                            contentResolver = contentResolver,
                            folder = folder,
                            className = className,
                            fileName = safeDisplayName,
                            pdfUri = pdfUri,
                            authorUid = uid,
                            onProgress = onProgress
                        )
                    } else {
                        throw primaryError
                    }
                }
            }
            Result.success(url to safeDisplayName)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val isFirestoreError = e is FirebaseFirestoreException ||
                generateSequence<Throwable>(e) { it.cause }.any { it is FirebaseFirestoreException }
            val friendly = if (isFirestoreError) {
                IllegalStateException(e.toUserFriendlyFirestoreMessage("Failed to upload PDF document."), e)
            } else {
                e.toFriendlyStorageException(isImage = false)
            }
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
        pdfUrl: String? = null,
        pdfFileName: String? = null,
        additionalNotes: String,
        date: String,
        expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
    ): Result<WriteOutcome> {
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedNotes = additionalNotes.trim()
        val trimmedDate = date.trim()
        val cleanImageUrl = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPdfUrl = pdfUrl?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPdfFileName = cleanPdfUrl?.let { PdfValidation.sanitizePdfFileName(pdfFileName, "diary.pdf") }
        val path = if (existingId.isNullOrBlank()) COL_DIARY else "$COL_DIARY/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) {
                "Diary title must be between 1 and 150 characters."
            }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) {
                "Please select a diary date."
            }
            require(expiryDays in ExpiryPolicy.MIN_EXPIRY_DAYS..ExpiryPolicy.MAX_EXPIRY_DAYS) {
                "Expiry days must be between ${ExpiryPolicy.MIN_EXPIRY_DAYS} and ${ExpiryPolicy.MAX_EXPIRY_DAYS}."
            }
            when (diaryType) {
                DiaryType.TEXT -> require(trimmedContent.isNotEmpty()) { "Please enter diary content." }
                DiaryType.IMAGE -> require(!cleanImageUrl.isNullOrBlank()) { "Please select and upload a diary image." }
                DiaryType.PDF -> require(!cleanPdfUrl.isNullOrBlank()) { "Please select and upload a diary PDF." }
            }

            val uid = requireUserId()
            val expiresAt = ExpiryPolicy.computeExpiresAt(expiryDays)
            val task = if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "className" to className,
                    "title" to trimmedTitle,
                    "diaryType" to diaryType.name,
                    "content" to trimmedContent,
                    "imageUrl" to if (diaryType == DiaryType.IMAGE) cleanImageUrl else null,
                    "pdfUrl" to if (diaryType == DiaryType.PDF) cleanPdfUrl else null,
                    "pdfFileName" to if (diaryType == DiaryType.PDF) cleanPdfFileName else null,
                    "additionalNotes" to trimmedNotes,
                    "date" to trimmedDate,
                    "expiryDays" to expiryDays,
                    "expiresAt" to expiresAt,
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
                    "expiryDays" to expiryDays,
                    "expiresAt" to expiresAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                when (diaryType) {
                    DiaryType.TEXT -> {
                        updates["imageUrl"] = FieldValue.delete()
                        updates["pdfUrl"] = FieldValue.delete()
                        updates["pdfFileName"] = FieldValue.delete()
                    }
                    DiaryType.IMAGE -> {
                        if (cleanImageUrl != null) updates["imageUrl"] = cleanImageUrl
                        updates["pdfUrl"] = FieldValue.delete()
                        updates["pdfFileName"] = FieldValue.delete()
                    }
                    DiaryType.PDF -> {
                        updates["imageUrl"] = FieldValue.delete()
                        if (cleanPdfUrl != null) updates["pdfUrl"] = cleanPdfUrl
                        if (cleanPdfFileName != null) updates["pdfFileName"] = cleanPdfFileName
                    }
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
        deleteDocument(COL_DIARY, id)

    // --- TEST SCHEDULES ---

    suspend fun fetchTestSchedulesForClass(className: String): UiState<List<TestSchedule>> =
        fetchQueryState(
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
        deleteDocument(COL_TEST_SCHEDULES, id)

    // --- SYLLABUS ---

    suspend fun fetchSyllabusForClass(className: String): UiState<List<SyllabusEntry>> =
        fetchQueryState(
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
        deleteDocument(COL_SYLLABUS, id)

    // --- RESULTS ---

    suspend fun fetchPublishedResultsForClass(className: String): UiState<List<ResultRecord>> =
        fetchQueryState(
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

    suspend fun fetchTeacherResultsForClass(className: String): UiState<List<ResultRecord>> {
        val query = if (auth.currentUser != null) {
            db.collection(COL_RESULTS).whereEqualTo("className", className)
        } else {
            db.collection(COL_RESULTS).whereEqualTo("className", className).whereEqualTo("published", true)
        }
        return fetchQueryState(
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
        deleteDocument(COL_RESULTS, id)

    // --- RESULT PDFs ---

    suspend fun fetchPublishedResultPdfsForClass(className: String): UiState<List<ResultPdfEntry>> =
        fetchQueryState(
            collectionKey = COL_RESULT_PDFS,
            label = "result PDFs",
            query = db.collection(COL_RESULT_PDFS)
                .whereEqualTo("className", className)
                .whereEqualTo("published", true)
        ) { snapshot ->
            snapshot.toObjects(
                ResultPdfEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<ResultPdfEntry> { it.examDate }
                    .thenBy { it.examName }
                    .thenBy { it.subjectName }
            )
        }

    suspend fun fetchTeacherResultPdfsForClass(className: String): UiState<List<ResultPdfEntry>> {
        val query = if (auth.currentUser != null) {
            db.collection(COL_RESULT_PDFS).whereEqualTo("className", className)
        } else {
            db.collection(COL_RESULT_PDFS).whereEqualTo("className", className).whereEqualTo("published", true)
        }
        return fetchQueryState(
            collectionKey = COL_RESULT_PDFS,
            label = "result PDFs",
            query = query
        ) { snapshot ->
            snapshot.toObjects(
                ResultPdfEntry::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<ResultPdfEntry> { it.examDate }
                    .thenBy { it.examName }
                    .thenBy { it.subjectName }
            )
        }
    }

    suspend fun saveResultPdf(
        existingId: String?,
        className: String,
        examName: String,
        subjectName: String,
        examDate: String,
        pdfUrl: String?,
        pdfFileName: String?,
        published: Boolean
    ): Result<WriteOutcome> {
        val trimmedExam = examName.trim()
        val trimmedSubject = subjectName.trim().ifEmpty { "All Subjects" }
        val trimmedDate = examDate.trim()
        val cleanPdfUrl = pdfUrl?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPdfName = PdfValidation.sanitizePdfFileName(pdfFileName, "result_sheet.pdf")
        val path = if (existingId.isNullOrBlank()) COL_RESULT_PDFS else "$COL_RESULT_PDFS/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedExam.isNotEmpty() && trimmedExam.length <= 120) { "Exam name is required." }
            require(trimmedSubject.length <= 100) { "Subject name must be at most 100 characters." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Exam date is required." }
            require(!cleanPdfUrl.isNullOrBlank() && cleanPdfUrl.length <= 1000) {
                "Please select and upload a Result PDF file."
            }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                db.collection(COL_RESULT_PDFS).document().set(
                    mapOf(
                        "className" to className,
                        "examName" to trimmedExam,
                        "subjectName" to trimmedSubject,
                        "examDate" to trimmedDate,
                        "pdfUrl" to cleanPdfUrl,
                        "pdfFileName" to cleanPdfName,
                        "published" to published,
                        "authorUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                db.collection(COL_RESULT_PDFS).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "examName" to trimmedExam,
                        "subjectName" to trimmedSubject,
                        "examDate" to trimmedDate,
                        "pdfUrl" to cleanPdfUrl,
                        "pdfFileName" to cleanPdfName,
                        "published" to published,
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

    suspend fun deleteResultPdf(id: String): Result<WriteOutcome> =
        deleteDocument(COL_RESULT_PDFS, id)

    // --- NOTES ---

    suspend fun fetchNotesForClass(className: String): UiState<List<NoteEntry>> =
        fetchQueryState(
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
        pdfUrl: String? = null,
        pdfFileName: String? = null,
        clearExistingPdf: Boolean = false,
        date: String
    ): Result<WriteOutcome> {
        val trimmedSubject = subjectName.trim()
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedDate = date.trim()
        val cleanPdfUrl = pdfUrl?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPdfName = cleanPdfUrl?.let { PdfValidation.sanitizePdfFileName(pdfFileName, "notes.pdf") }
        val path = if (existingId.isNullOrBlank()) COL_NOTES else "$COL_NOTES/$existingId"
        return try {
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) { "Subject is required." }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) { "Note title is required." }
            require(trimmedContent.length <= 10000) { "Note content must be at most 10000 characters." }
            require(trimmedContent.isNotEmpty() || !cleanPdfUrl.isNullOrBlank()) {
                "Please enter note content or attach a PDF document."
            }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Upload date is required." }

            val uid = requireUserId()
            val task = if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "className" to className,
                    "subjectName" to trimmedSubject,
                    "title" to trimmedTitle,
                    "content" to trimmedContent,
                    "pdfUrl" to cleanPdfUrl,
                    "pdfFileName" to cleanPdfName,
                    "date" to trimmedDate,
                    "authorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection(COL_NOTES).document().set(payload)
            } else {
                val updates = mutableMapOf<String, Any>(
                    "className" to className,
                    "subjectName" to trimmedSubject,
                    "title" to trimmedTitle,
                    "content" to trimmedContent,
                    "date" to trimmedDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanPdfUrl != null) {
                    updates["pdfUrl"] = cleanPdfUrl
                    if (cleanPdfName != null) updates["pdfFileName"] = cleanPdfName
                } else if (clearExistingPdf) {
                    updates["pdfUrl"] = FieldValue.delete()
                    updates["pdfFileName"] = FieldValue.delete()
                }
                db.collection(COL_NOTES).document(existingId).update(updates)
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
        deleteDocument(COL_NOTES, id)

    private suspend fun deleteDocument(
        collection: String,
        id: String
    ): Result<WriteOutcome> {
        val path = "$collection/$id"
        return try {
            require(id.isNotBlank()) { "Document ID must not be blank." }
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
        const val COL_RESULT_PDFS = "resultPdfs"
        const val COL_NOTES = "notes"
        const val COL_TEACHERS = "teachers"

        const val FOLDER_DIARY_PDFS = "diary_pdfs"
        const val FOLDER_NOTES_PDFS = "notes_pdfs"
        const val FOLDER_RESULT_PDFS = "result_pdfs"
    }
}
