package com.example.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PasscodeTeacherAccessGate
import com.example.data.SchoolRepository
import com.example.data.TeacherAccessGate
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
import com.example.model.WriteOutcome
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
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
    val hasPendingWrites: StateFlow<Boolean> = repository.hasPendingWrites
    val isFromCache: StateFlow<Boolean> = repository.isFromCache
    val pendingDocumentIds: StateFlow<Set<String>> = repository.pendingDocumentIds
    val syncErrorMessage: StateFlow<String?> = repository.syncErrorMessage

    private val _isPasscodeUnlocked = MutableStateFlow(false)
    val isPasscodeUnlocked: StateFlow<Boolean> = _isPasscodeUnlocked.asStateFlow()

    private val _selectedClass = MutableStateFlow(SchoolClasses.classes.first())
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isErrorStatus = MutableStateFlow(false)
    val isErrorStatus: StateFlow<Boolean> = _isErrorStatus.asStateFlow()

    private val _authRefreshTick = MutableStateFlow(0)

    fun unlockWithPasscode(passcode: String): Boolean {
        val ok = accessGate.verifyPasscode(passcode.trim())
        _isPasscodeUnlocked.value = ok
        return ok
    }

    fun lockTeacherPanel() {
        _isPasscodeUnlocked.value = false
    }

    fun selectClass(className: String) {
        if (className in SchoolClasses.classes) {
            _selectedClass.value = className
        }
    }

    fun notifyAuthChanged() {
        _authRefreshTick.value += 1
    }

    fun clearStatus() {
        _statusMessage.value = null
        _isErrorStatus.value = false
        repository.clearSyncError()
    }

    val announcementsState: StateFlow<UiState<List<Announcement>>> =
        repository.observeAnnouncements().asUiState("announcements")

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        _selectedClass.flatMapLatest { repository.observeAttendanceForClass(it) }
            .asUiState("attendance")

    val diaryState: StateFlow<UiState<List<DiaryEntry>>> =
        _selectedClass.flatMapLatest { repository.observeDiaryForClass(it) }
            .asUiState("diary")

    val testSchedulesState: StateFlow<UiState<List<TestSchedule>>> =
        _selectedClass.flatMapLatest { repository.observeTestSchedulesForClass(it) }
            .asUiState("testSchedules")

    val syllabusState: StateFlow<UiState<List<SyllabusEntry>>> =
        _selectedClass.flatMapLatest { repository.observeSyllabusForClass(it) }
            .asUiState("syllabus")

    val resultsState: StateFlow<UiState<List<ResultRecord>>> =
        _selectedClass.flatMapLatest { cls ->
            _authRefreshTick.flatMapLatest { repository.observeTeacherResultsForClass(cls) }
        }.asUiState("results")

    val notesState: StateFlow<UiState<List<NoteEntry>>> =
        _selectedClass.flatMapLatest { repository.observeNotesForClass(it) }
            .asUiState("notes")

    private fun <T> Flow<List<T>>.asUiState(label: String): StateFlow<UiState<List<T>>> =
        map<List<T>, UiState<List<T>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.toUserFriendlyFirestoreMessage("Failed to load $label.")))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun runMutation(
        syncedMessage: String,
        queuedOfflineMessage: String = "Saved offline — queued to sync automatically once connected.",
        onSuccess: () -> Unit = {},
        block: suspend () -> Result<WriteOutcome>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            val result = block()
            _isBusy.value = false
            result.fold(
                onSuccess = { outcome ->
                    _isErrorStatus.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> syncedMessage
                        WriteOutcome.QUEUED_OFFLINE -> queuedOfflineMessage
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    _isErrorStatus.value = true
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
            notifyStudents -> "Announcement published & student push notification triggered."
            else -> "Announcement published."
        }
        val offlineText = if (existingId == null && notifyStudents) {
            "Announcement saved offline — queued to sync & notify students when back online."
        } else {
            "Saved offline — queued to sync automatically once connected."
        }
        runMutation(syncedText, offlineText, onSuccess) {
            repository.saveAnnouncement(existingId, title, message, targetClass, date, notifyStudents)
        }
    }

    fun deleteAnnouncement(id: String) = runMutation("Announcement deleted.") {
        repository.deleteAnnouncement(id)
    }

    fun publishAttendance(
        existingId: String?,
        className: String,
        date: String,
        absentStudents: List<String>,
        onSuccess: () -> Unit = {}
    ) = runMutation("Attendance published for $className.", onSuccess = onSuccess) {
        repository.publishAttendance(existingId, className, date, absentStudents)
    }

    fun deleteAttendance(id: String) = runMutation("Attendance record deleted.") {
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
            var finalImageUrl = existingImageUrl
            if (diaryType == DiaryType.IMAGE && selectedImageUri != null) {
                val uploadRes = repository.uploadDiaryImage(className, selectedImageUri, contentResolver)
                if (uploadRes.isFailure) {
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _statusMessage.value = uploadRes.exceptionOrNull()
                        ?.toUserFriendlyFirestoreMessage("Image upload failed.")
                    return@launch
                }
                finalImageUrl = uploadRes.getOrNull()
            }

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
            _isBusy.value = false
            saveRes.fold(
                onSuccess = { outcome ->
                    _isErrorStatus.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> if (existingId == null) "Diary published." else "Diary updated."
                        WriteOutcome.QUEUED_OFFLINE -> "Diary saved offline — queued to sync automatically once connected."
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    _isErrorStatus.value = true
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Failed to save diary.")
                }
            )
        }
    }

    fun deleteDiary(id: String) = runMutation("Diary entry deleted.") {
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
        if (existingId == null) "Test schedule published." else "Test schedule updated.",
        onSuccess = onSuccess
    ) {
        repository.saveTestSchedule(existingId, className, subjectName, testDate, syllabus)
    }

    fun deleteTestSchedule(id: String) = runMutation("Test schedule deleted.") {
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
        if (existingId == null) "Syllabus published." else "Syllabus updated.",
        onSuccess = onSuccess
    ) {
        repository.saveSyllabus(existingId, className, subjectName, title, content)
    }

    fun deleteSyllabus(id: String) = runMutation("Syllabus deleted.") {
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
        if (published) "Results published for $className." else "Results saved as unpublished draft.",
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
    ) = runMutation("Result record updated.", onSuccess = onSuccess) {
        repository.updateResultRecord(
            resultId, className, subjectName, examName, examDate,
            studentName, obtainedMarks, maximumMarks, published
        )
    }

    fun deleteResultRecord(id: String) = runMutation("Result record deleted.") {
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
        if (existingId == null) "Notes published." else "Notes updated.",
        onSuccess = onSuccess
    ) {
        repository.saveNote(existingId, className, subjectName, title, content, date)
    }

    fun deleteNote(id: String) = runMutation("Note deleted.") {
        repository.deleteNote(id)
    }

    private companion object {
        const val TAG = "TeacherVM"
    }
}
