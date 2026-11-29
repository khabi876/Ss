package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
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
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storageMetadata
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SchoolRepository(
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please connect your authorized Teacher Google account first.")

    private fun <T> Flow<T>.handleStreamError(path: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
        throw error
    }

    // --- ANNOUNCEMENTS ---

    fun observeAnnouncements(): Flow<List<Announcement>> =
        db.collection(COL_ANNOUNCEMENTS)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Announcement::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<Announcement> { it.date }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .handleStreamError(COL_ANNOUNCEMENTS)

    suspend fun saveAnnouncement(
        existingId: String?,
        title: String,
        message: String,
        targetClass: String,
        date: String
    ): Result<Unit> {
        val trimmedTitle = title.trim()
        val trimmedMessage = message.trim()
        val trimmedDate = date.trim()
        val path = if (existingId.isNullOrBlank()) COL_ANNOUNCEMENTS else "$COL_ANNOUNCEMENTS/$existingId"
        return try {
            val uid = requireUserId()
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

            if (existingId.isNullOrBlank()) {
                val docRef = db.collection(COL_ANNOUNCEMENTS).document()
                val payload = mapOf(
                    "title" to trimmedTitle,
                    "message" to trimmedMessage,
                    "targetClass" to targetClass,
                    "date" to trimmedDate,
                    "authorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                db.collection(COL_ANNOUNCEMENTS).document(existingId).update(
                    mapOf(
                        "title" to trimmedTitle,
                        "message" to trimmedMessage,
                        "targetClass" to targetClass,
                        "date" to trimmedDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> =
        deleteDocument(COL_ANNOUNCEMENTS, id)

    // --- ATTENDANCE ---

    fun observeAttendanceForClass(className: String): Flow<List<AttendanceRecord>> =
        db.collection(COL_ATTENDANCE)
            .whereEqualTo("className", className)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AttendanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.date }
            }
            .handleStreamError(COL_ATTENDANCE)

    suspend fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>
    ): Result<Unit> {
        val cleanedNames = absentStudents.map { it.trim() }.filter { it.isNotEmpty() }
        val trimmedDate = date.trim()
        val docId = existingId?.takeIf { it.isNotBlank() }
            ?: "${className.replace("-", "_")}_$trimmedDate".replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val path = "$COL_ATTENDANCE/$docId"
        return try {
            val uid = requireUserId()
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Please select a date." }
            require(cleanedNames.size <= 200) { "Maximum 200 absent student entries allowed." }

            val docRef = db.collection(COL_ATTENDANCE).document(docId)
            val existingSnapshot = docRef.get().await()
            if (existingSnapshot.exists()) {
                docRef.update(
                    mapOf(
                        "className" to className,
                        "date" to trimmedDate,
                        "absentStudents" to cleanedNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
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
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendance(id: String): Result<Unit> =
        deleteDocument(COL_ATTENDANCE, id)

    // --- DIARY ---

    fun observeDiaryForClass(className: String): Flow<List<DiaryEntry>> =
        db.collection(COL_DIARY)
            .whereEqualTo("className", className)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    DiaryEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<DiaryEntry> { it.date }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .handleStreamError(COL_DIARY)

    suspend fun uploadDiaryImage(
        className: String,
        imageUri: Uri,
        contentResolver: ContentResolver
    ): Result<String> {
        return try {
            requireUserId()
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

            val bytes = contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected image.")
            require(bytes.size <= 5 * 1024 * 1024) { "Image file must be smaller than 5 MB." }

            val safeClass = className.replace("-", "_")
            val fileName = "${UUID.randomUUID()}.jpg"
            val ref = storage.reference.child("diary_images/$safeClass/$fileName")
            val metadata = storageMetadata { contentType = mimeType }
            ref.putBytes(bytes, metadata).await()
            val url = ref.downloadUrl.await().toString()
            Result.success(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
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
    ): Result<Unit> {
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedNotes = additionalNotes.trim()
        val trimmedDate = date.trim()
        val cleanImageUrl = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
        val path = if (existingId.isNullOrBlank()) COL_DIARY else "$COL_DIARY/$existingId"
        return try {
            val uid = requireUserId()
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

            if (existingId.isNullOrBlank()) {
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
                db.collection(COL_DIARY).document().set(payload).await()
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
                db.collection(COL_DIARY).document(existingId).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDiaryEntry(id: String): Result<Unit> =
        deleteDocument(COL_DIARY, id)

    // --- TEST SCHEDULES ---

    fun observeTestSchedulesForClass(className: String): Flow<List<TestSchedule>> =
        db.collection(COL_TEST_SCHEDULES)
            .whereEqualTo("className", className)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    TestSchedule::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.testDate }
            }
            .handleStreamError(COL_TEST_SCHEDULES)

    suspend fun saveTestSchedule(
        existingId: String?,
        className: String,
        subjectName: String,
        testDate: String,
        syllabus: String
    ): Result<Unit> {
        val trimmedSubject = subjectName.trim()
        val trimmedDate = testDate.trim()
        val trimmedSyllabus = syllabus.trim()
        val path = if (existingId.isNullOrBlank()) COL_TEST_SCHEDULES else "$COL_TEST_SCHEDULES/$existingId"
        return try {
            val uid = requireUserId()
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

            if (existingId.isNullOrBlank()) {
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
                ).await()
            } else {
                db.collection(COL_TEST_SCHEDULES).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "testDate" to trimmedDate,
                        "syllabus" to trimmedSyllabus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTestSchedule(id: String): Result<Unit> =
        deleteDocument(COL_TEST_SCHEDULES, id)

    // --- SYLLABUS ---

    fun observeSyllabusForClass(className: String): Flow<List<SyllabusEntry>> =
        db.collection(COL_SYLLABUS)
            .whereEqualTo("className", className)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SyllabusEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(compareBy<SyllabusEntry> { it.subjectName }.thenBy { it.title })
            }
            .handleStreamError(COL_SYLLABUS)

    suspend fun saveSyllabus(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String
    ): Result<Unit> {
        val trimmedSubject = subjectName.trim()
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val path = if (existingId.isNullOrBlank()) COL_SYLLABUS else "$COL_SYLLABUS/$existingId"
        return try {
            val uid = requireUserId()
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

            if (existingId.isNullOrBlank()) {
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
                ).await()
            } else {
                db.collection(COL_SYLLABUS).document(existingId).update(
                    mapOf(
                        "className" to className,
                        "subjectName" to trimmedSubject,
                        "title" to trimmedTitle,
                        "content" to trimmedContent,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSyllabus(id: String): Result<Unit> =
        deleteDocument(COL_SYLLABUS, id)

    // --- RESULTS ---

    fun observePublishedResultsForClass(className: String): Flow<List<ResultRecord>> =
        db.collection(COL_RESULTS)
            .whereEqualTo("className", className)
            .whereEqualTo("published", true)
            .snapshots()
            .map { snapshot ->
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
            .handleStreamError(COL_RESULTS)

    fun observeTeacherResultsForClass(className: String): Flow<List<ResultRecord>> {
        val query = if (auth.currentUser != null) {
            db.collection(COL_RESULTS).whereEqualTo("className", className)
        } else {
            db.collection(COL_RESULTS).whereEqualTo("className", className).whereEqualTo("published", true)
        }
        return query
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ResultRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareBy<ResultRecord> { it.subjectName }
                        .thenByDescending { it.examDate }
                        .thenBy { it.studentName }
                )
            }
            .handleStreamError(COL_RESULTS)
    }

    suspend fun publishResultBatch(
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        maximumMarks: Double,
        published: Boolean,
        rows: List<StudentMarkDraft>
    ): Result<Unit> {
        val trimmedSubject = subjectName.trim()
        val trimmedExam = examName.trim()
        val trimmedDate = examDate.trim()
        return try {
            val uid = requireUserId()
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) { "Subject name is required." }
            require(trimmedExam.isNotEmpty() && trimmedExam.length <= 120) { "Exam name is required." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Exam date is required." }
            require(maximumMarks > 0.0) { "Maximum marks must be greater than 0." }

            val validRows = rows.filter { it.studentName.isNotBlank() || it.obtainedMarksText.isNotBlank() }
            require(validRows.isNotEmpty()) { "Add at least one student result row." }

            val batch = db.batch()
            validRows.forEach { row ->
                val name = row.studentName.trim()
                val marks = row.obtainedMarksText.trim().toDoubleOrNull()
                    ?: throw IllegalArgumentException("Enter valid numeric marks for ${name.ifEmpty { "student" }}.")
                require(name.isNotEmpty() && name.length <= 120) { "Student name is required for every row." }
                require(marks >= 0.0 && marks <= maximumMarks) {
                    "Marks for $name must be between 0 and $maximumMarks."
                }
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
            batch.commit().await()
            Result.success(Unit)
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
    ): Result<Unit> {
        val path = "$COL_RESULTS/$resultId"
        return try {
            requireUserId()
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
            val pct = ((obtainedMarks / maximumMarks) * 10000.0).roundToInt() / 100.0

            db.collection(COL_RESULTS).document(resultId).update(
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
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteResultRecord(id: String): Result<Unit> =
        deleteDocument(COL_RESULTS, id)

    // --- NOTES ---

    fun observeNotesForClass(className: String): Flow<List<NoteEntry>> =
        db.collection(COL_NOTES)
            .whereEqualTo("className", className)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    NoteEntry::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<NoteEntry> { it.date }
                        .thenBy { it.subjectName }
                )
            }
            .handleStreamError(COL_NOTES)

    suspend fun saveNote(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        date: String
    ): Result<Unit> {
        val trimmedSubject = subjectName.trim()
        val trimmedTitle = title.trim()
        val trimmedContent = content.trim()
        val trimmedDate = date.trim()
        val path = if (existingId.isNullOrBlank()) COL_NOTES else "$COL_NOTES/$existingId"
        return try {
            val uid = requireUserId()
            require(className in SchoolClasses.classes) { "Please select a valid class." }
            require(trimmedSubject.isNotEmpty() && trimmedSubject.length <= 100) { "Subject is required." }
            require(trimmedTitle.isNotEmpty() && trimmedTitle.length <= 150) { "Note title is required." }
            require(trimmedContent.isNotEmpty() && trimmedContent.length <= 10000) { "Note content is required." }
            require(trimmedDate.isNotEmpty() && trimmedDate.length <= 30) { "Upload date is required." }

            if (existingId.isNullOrBlank()) {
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
                ).await()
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
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(id: String): Result<Unit> =
        deleteDocument(COL_NOTES, id)

    private suspend fun deleteDocument(collection: String, id: String): Result<Unit> {
        val path = "$collection/$id"
        return try {
            requireUserId()
            require(id.isNotBlank()) { "Document ID must not be blank." }
            db.collection(collection).document(id).delete().await()
            Result.success(Unit)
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
