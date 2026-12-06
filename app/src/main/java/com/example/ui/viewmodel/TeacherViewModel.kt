package com.example.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PasscodeTeacherAccessGate
import com.example.data.PasscodeUnlockResult
import com.example.data.SchoolRepository
import com.example.data.TeacherAccessGate
import com.example.data.requiresTeacherCloudVerification
import com.example.data.toUserFriendlyFirestoreMessage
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
import com.example.model.UploadProgressState
import com.example.model.WriteOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherViewModel(
    private val repository: SchoolRepository,
    private val accessGate: TeacherAccessGate = PasscodeTeacherAccessGate()
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = repository.isOnline
    val hasPendingWrites: StateFlow<Boolean> = combine(
        repository.hasPendingWrites,
        repository.apiPendingWritesCount
    ) { firestorePending, apiPendingCount ->
        firestorePending || apiPendingCount > 0
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        repository.hasPendingWrites.value || repository.apiPendingWritesCount.value > 0
    )

    val hasApiSession: StateFlow<Boolean> = repository.apiSessionToken
        .map { it != null && repository.hasTeacherApiSession() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000L),
            repository.hasTeacherApiSession()
        )

    val isFromCache: StateFlow<Boolean> = repository.isFromCache
    val pendingDocumentIds: StateFlow<Set<String>> = repository.pendingDocumentIds
    val syncErrorMessage: StateFlow<String?> = repository.syncErrorMessage

    private val _isPasscodeUnlocked = MutableStateFlow(false)
    val isPasscodeUnlocked: StateFlow<Boolean> = _isPasscodeUnlocked.asStateFlow()

    private val _isUnlocking = MutableStateFlow(false)
    val isUnlocking: StateFlow<Boolean> = _isUnlocking.asStateFlow()

    private val _unlockNoticeMessage = MutableStateFlow<String?>(null)
    val unlockNoticeMessage: StateFlow<String?> = _unlockNoticeMessage.asStateFlow()

    private val _selectedClass = MutableStateFlow(SchoolClasses.classes.first())
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _uploadProgress = MutableStateFlow<UploadProgressState?>(null)
    val uploadProgress: StateFlow<UploadProgressState?> = _uploadProgress.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isErrorStatus = MutableStateFlow(false)
    val isErrorStatus: StateFlow<Boolean> = _isErrorStatus.asStateFlow()

    private val _needsCloudAuthVerification = MutableStateFlow(false)
    val needsCloudAuthVerification: StateFlow<Boolean> = _needsCloudAuthVerification.asStateFlow()

    private val _authRefreshTick = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online && repository.apiPendingWritesCount.value > 0 && repository.hasTeacherApiSession()) {
                    repository.flushPendingTeacherApiWrites().onFailure { error ->
                        _isErrorStatus.value = true
                        _needsCloudAuthVerification.value = false
                        _statusMessage.value = error.toUserFriendlyFirestoreMessage("Background sync failed.")
                    }
                }
            }
        }
    }

    suspend fun unlockWithPasscode(passcode: String): String? {
        val trimmed = passcode.trim()
        if (trimmed.isEmpty()) {
            return "Please enter the teacher passcode."
        }
        _isUnlocking.value = true
        return try {
            when (val apiResult = repository.verifyTeacherPasscodeSession(trimmed)) {
                is PasscodeUnlockResult.Success -> {
                    _unlockNoticeMessage.value = null
                    _isPasscodeUnlocked.value = true
                    null
                }
                is PasscodeUnlockResult.InvalidPasscode -> {
                    _isPasscodeUnlocked.value = false
                    apiResult.message
                }
                is PasscodeUnlockResult.RateLimited -> {
                    _isPasscodeUnlocked.value = false
                    apiResult.message
                }
                is PasscodeUnlockResult.ServerNotConfigured -> {
                    if (accessGate.verifyPasscode(trimmed)) {
                        _unlockNoticeMessage.value =
                            "Teacher Cloud API (teacherApi) is not deployed yet on Firebase. Deploy functions/ with TEACHER_PASSCODE to publish from any device without Google sign-in."
                        _isPasscodeUnlocked.value = true
                        null
                    } else {
                        _isPasscodeUnlocked.value = false
                        "Incorrect passcode, or Teacher Cloud API is not deployed yet."
                    }
                }
                is PasscodeUnlockResult.NetworkUnavailable -> {
                    if (accessGate.verifyPasscode(trimmed)) {
                        _unlockNoticeMessage.value =
                            "Unlocked offline. Re-enter the passcode when online to activate password-only cloud writes."
                        _isPasscodeUnlocked.value = true
                        null
                    } else {
                        _isPasscodeUnlocked.value = false
                        apiResult.message
                    }
                }
                is PasscodeUnlockResult.ServerError -> {
                    _isPasscodeUnlocked.value = false
                    apiResult.message
                }
            }
        } finally {
            _isUnlocking.value = false
        }
    }

    fun lockTeacherPanel() {
        _isPasscodeUnlocked.value = false
        _unlockNoticeMessage.value = null
        viewModelScope.launch {
            repository.clearTeacherApiSession()
        }
    }

    fun dismissUnlockNotice() {
        _unlockNoticeMessage.value = null
    }

    fun selectClass(className: String) {
        if (className in SchoolClasses.classes) {
            _selectedClass.value = className
        }
    }

    fun notifyAuthChanged() {
        _authRefreshTick.value += 1
        _needsCloudAuthVerification.value = false
    }

    fun clearStatus() {
        _statusMessage.value = null
        _isErrorStatus.value = false
        _needsCloudAuthVerification.value = false
        repository.clearSyncError()
    }

    val announcementsState: StateFlow<UiState<List<Announcement>>> =
        repository.observeAnnouncements()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        _selectedClass.flatMapLatest { repository.observeAttendanceForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val diaryState: StateFlow<UiState<List<DiaryEntry>>> =
        _selectedClass.flatMapLatest { repository.observeDiaryForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val testSchedulesState: StateFlow<UiState<List<TestSchedule>>> =
        _selectedClass.flatMapLatest { repository.observeTestSchedulesForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val syllabusState: StateFlow<UiState<List<SyllabusEntry>>> =
        _selectedClass.flatMapLatest { repository.observeSyllabusForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val resultsState: StateFlow<UiState<List<ResultRecord>>> =
        _selectedClass.flatMapLatest { cls ->
            _authRefreshTick.flatMapLatest { repository.observeTeacherResultsForClass(cls) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notesState: StateFlow<UiState<List<NoteEntry>>> =
        _selectedClass.flatMapLatest { repository.observeNotesForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private fun runMutation(
        uploadLabel: String,
        syncedMessage: String,
        queuedOfflineMessage: String = "Saved offline — queued to sync automatically once connected.",
        onSuccess: () -> Unit = {},
        block: suspend () -> Result<WriteOutcome>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            _uploadProgress.value = UploadProgressState(label = uploadLabel, progress = 0.25f)
            delay(80L)
            _uploadProgress.value = UploadProgressState(label = uploadLabel, progress = 0.65f)

            val result = block()
            result.fold(
                onSuccess = { outcome ->
                    _uploadProgress.value = UploadProgressState(
                        label = if (outcome == WriteOutcome.SYNCED) "Upload complete" else "Saved to offline queue",
                        progress = 1.0f
                    )
                    delay(260L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> syncedMessage
                        WriteOutcome.QUEUED_OFFLINE -> queuedOfflineMessage
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _needsCloudAuthVerification.value = error.requiresTeacherCloudVerification()
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Operation failed.")
                }
            )
        }
    }

    fun saveAnnouncement(
        existingId: String?,
        title: String,
        message: String,
        targetClass: String,
        date: String,
        notifyStudents: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val syncedText = when {
            existingId != null -> "Announcement updated."
            notifyStudents -> "Announcement published & student notification triggered."
            else -> "Announcement published."
        }
        val offlineText = if (existingId == null && notifyStudents) {
            "Announcement saved offline — queued to sync & notify students when back online."
        } else {
            "Saved offline — queued to sync automatically once connected."
        }
        runMutation(
            uploadLabel = if (existingId == null) "Publishing announcement..." else "Updating announcement...",
            syncedMessage = syncedText,
            queuedOfflineMessage = offlineText,
            onSuccess = onSuccess
        ) {
            repository.saveAnnouncement(existingId, title, message, targetClass, date, notifyStudents)
        }
    }

    fun deleteAnnouncement(id: String) = runMutation(
        uploadLabel = "Removing announcement...",
        syncedMessage = "Announcement deleted."
    ) {
        repository.deleteAnnouncement(id)
    }

    fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = "Uploading attendance...",
        syncedMessage = "Attendance published for $className.",
        onSuccess = onSuccess
    ) {
        repository.publishAttendance(existingId, className, date, absentStudents)
    }

    fun deleteAttendance(id: String) = runMutation(
        uploadLabel = "Removing attendance record...",
        syncedMessage = "Attendance record deleted."
    ) {
        repository.deleteAttendance(id)
    }

    fun saveTextOrExistingImageDiary(
        existingId: String?,
        className: String,
        title: String,
        diaryType: DiaryType,
        content: String,
        existingImageUrl: String?,
        selectedImageUri: Uri?,
        contentResolver: ContentResolver,
        additionalNotes: String,
        date: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            _uploadProgress.value = UploadProgressState(
                label = if (diaryType == DiaryType.IMAGE && selectedImageUri != null) {
                    "Uploading diary image..."
                } else {
                    "Publishing diary..."
                },
                progress = 0.08f
            )

            var finalImageUrl = existingImageUrl
            if (diaryType == DiaryType.IMAGE && selectedImageUri != null) {
                val uploadRes = repository.uploadDiaryImage(
                    className = className,
                    imageUri = selectedImageUri,
                    contentResolver = contentResolver,
                    onProgress = { pct ->
                        _uploadProgress.value = UploadProgressState(
                            label = "Uploading diary image...",
                            progress = pct
                        )
                    }
                )
                if (uploadRes.isFailure) {
                    val err = uploadRes.exceptionOrNull()
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _needsCloudAuthVerification.value = err?.requiresTeacherCloudVerification() == true
                    _statusMessage.value = err?.toUserFriendlyFirestoreMessage("Image upload failed.")
                    return@launch
                }
                finalImageUrl = uploadRes.getOrNull()
            } else {
                _uploadProgress.value = UploadProgressState(
                    label = "Uploading diary entry...",
                    progress = 0.65f
                )
            }

            _uploadProgress.value = UploadProgressState(
                label = "Saving diary to cloud...",
                progress = 0.94f
            )

            val saveRes = repository.saveDiaryEntry(
                existingId = existingId,
                className = className,
                title = title,
                diaryType = diaryType,
                content = content,
                imageUrl = if (diaryType == DiaryType.IMAGE) finalImageUrl else null,
                additionalNotes = additionalNotes,
                date = date
            )
            saveRes.fold(
                onSuccess = { outcome ->
                    _uploadProgress.value = UploadProgressState(
                        label = if (outcome == WriteOutcome.SYNCED) "Diary uploaded" else "Saved offline",
                        progress = 1.0f
                    )
                    delay(260L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> if (existingId == null) "Diary published." else "Diary updated."
                        WriteOutcome.QUEUED_OFFLINE -> "Diary saved offline — queued to sync automatically once connected."
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _needsCloudAuthVerification.value = error.requiresTeacherCloudVerification()
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Failed to save diary.")
                }
            )
        }
    }

    fun deleteDiary(id: String) = runMutation(
        uploadLabel = "Removing diary entry...",
        syncedMessage = "Diary entry deleted."
    ) {
        repository.deleteDiaryEntry(id)
    }

    fun saveTestSchedule(
        existingId: String?,
        className: String,
        subjectName: String,
        testDate: String,
        syllabus: String,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = if (existingId == null) "Publishing test schedule..." else "Updating test schedule...",
        syncedMessage = if (existingId == null) "Test schedule published." else "Test schedule updated.",
        onSuccess = onSuccess
    ) {
        repository.saveTestSchedule(existingId, className, subjectName, testDate, syllabus)
    }

    fun deleteTestSchedule(id: String) = runMutation(
        uploadLabel = "Removing test schedule...",
        syncedMessage = "Test schedule deleted."
    ) {
        repository.deleteTestSchedule(id)
    }

    fun saveSyllabus(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = if (existingId == null) "Publishing syllabus..." else "Updating syllabus...",
        syncedMessage = if (existingId == null) "Syllabus published." else "Syllabus updated.",
        onSuccess = onSuccess
    ) {
        repository.saveSyllabus(existingId, className, subjectName, title, content)
    }

    fun deleteSyllabus(id: String) = runMutation(
        uploadLabel = "Removing syllabus...",
        syncedMessage = "Syllabus deleted."
    ) {
        repository.deleteSyllabus(id)
    }

    fun publishResultsBatch(
        className: String,
        subjectName: String,
        examName: String,
        examDate: String,
        maximumMarks: Double,
        published: Boolean,
        rows: List<StudentMarkDraft>,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = if (published) "Publishing student results..." else "Saving results draft...",
        syncedMessage = if (published) "Results published for $className." else "Results saved as unpublished draft.",
        onSuccess = onSuccess
    ) {
        repository.publishResultBatch(
            className, subjectName, examName, examDate, maximumMarks, published, rows
        )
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
        published: Boolean,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = "Updating result record...",
        syncedMessage = "Result record updated.",
        onSuccess = onSuccess
    ) {
        repository.updateResultRecord(
            resultId, className, subjectName, examName, examDate,
            studentName, obtainedMarks, maximumMarks, published
        )
    }

    fun deleteResultRecord(id: String) = runMutation(
        uploadLabel = "Removing result record...",
        syncedMessage = "Result record deleted."
    ) {
        repository.deleteResultRecord(id)
    }

    fun saveNote(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        date: String,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        uploadLabel = if (existingId == null) "Publishing study notes..." else "Updating study notes...",
        syncedMessage = if (existingId == null) "Notes published." else "Notes updated.",
        onSuccess = onSuccess
    ) {
        repository.saveNote(existingId, className, subjectName, title, content, date)
    }

    fun deleteNote(id: String) = runMutation(
        uploadLabel = "Removing note...",
        syncedMessage = "Note deleted."
    ) {
        repository.deleteNote(id)
    }
}
