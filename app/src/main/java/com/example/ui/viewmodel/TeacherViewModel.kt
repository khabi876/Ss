package com.example.ui.viewmodel

import android.content.ContentResolver
import android.net.Uri
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PasscodeTeacherAccessGate
import com.example.data.SchoolRepository
import com.example.data.TeacherAccessGate
import com.example.data.TeacherSessionStore
import com.example.data.requiresTeacherCloudVerification
import com.example.data.signOutTeacher
import com.example.data.toUserFriendlyFirestoreMessage
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.ExpiryPolicy
import com.example.model.NoteEntry
import com.example.model.ResultPdfEntry
import com.example.model.ResultRecord
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.StudentMarkDraft
import com.example.model.SyllabusEntry
import com.example.model.TestSchedule
import com.example.model.UiState
import com.example.model.UploadProgressState
import com.example.model.WriteOutcome
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TeacherViewModel(
    private val repository: SchoolRepository,
    private val accessGate: TeacherAccessGate = PasscodeTeacherAccessGate(),
    private val sessionStore: TeacherSessionStore? = null
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = repository.isOnline
    val hasPendingWrites: StateFlow<Boolean> = repository.hasPendingWrites
    val isFromCache: StateFlow<Boolean> = repository.isFromCache
    val pendingDocumentIds: StateFlow<Set<String>> = repository.pendingDocumentIds
    val syncErrorMessage: StateFlow<String?> = repository.syncErrorMessage

    private val _isPasscodeVerifiedStep = MutableStateFlow(false)
    val isPasscodeVerifiedStep: StateFlow<Boolean> = _isPasscodeVerifiedStep.asStateFlow()

    private val _isEnrollingTeacher = MutableStateFlow(false)
    val isEnrollingTeacher: StateFlow<Boolean> = _isEnrollingTeacher.asStateFlow()

    private val _enrolledTeacherUid = MutableStateFlow(
        Firebase.auth.currentUser?.uid?.takeIf { sessionStore?.isActiveSessionUid(it) == true }
    )
    val enrolledTeacherUid: StateFlow<String?> = _enrolledTeacherUid.asStateFlow()

    private val _selectedClass = MutableStateFlow(SchoolClasses.classes.first())
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private val _activeSection = MutableStateFlow<SchoolSection?>(null)

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _isRefreshingSection = MutableStateFlow(false)
    val isRefreshingSection: StateFlow<Boolean> = _isRefreshingSection.asStateFlow()

    private val _uploadProgress = MutableStateFlow<UploadProgressState?>(null)
    val uploadProgress: StateFlow<UploadProgressState?> = _uploadProgress.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isErrorStatus = MutableStateFlow(false)
    val isErrorStatus: StateFlow<Boolean> = _isErrorStatus.asStateFlow()

    private val _needsCloudAuthVerification = MutableStateFlow(false)
    val needsCloudAuthVerification: StateFlow<Boolean> = _needsCloudAuthVerification.asStateFlow()

    private val _announcementsState = MutableStateFlow<UiState<List<Announcement>>>(UiState.Loading)
    val announcementsState: StateFlow<UiState<List<Announcement>>> = _announcementsState.asStateFlow()

    private val _attendanceState = MutableStateFlow<UiState<List<AttendanceRecord>>>(UiState.Loading)
    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> = _attendanceState.asStateFlow()

    private val _diaryState = MutableStateFlow<UiState<List<DiaryEntry>>>(UiState.Loading)
    val diaryState: StateFlow<UiState<List<DiaryEntry>>> = _diaryState.asStateFlow()

    private val _testSchedulesState = MutableStateFlow<UiState<List<TestSchedule>>>(UiState.Loading)
    val testSchedulesState: StateFlow<UiState<List<TestSchedule>>> = _testSchedulesState.asStateFlow()

    private val _syllabusState = MutableStateFlow<UiState<List<SyllabusEntry>>>(UiState.Loading)
    val syllabusState: StateFlow<UiState<List<SyllabusEntry>>> = _syllabusState.asStateFlow()

    private val _resultsState = MutableStateFlow<UiState<List<ResultRecord>>>(UiState.Loading)
    val resultsState: StateFlow<UiState<List<ResultRecord>>> = _resultsState.asStateFlow()

    private val _resultPdfsState = MutableStateFlow<UiState<List<ResultPdfEntry>>>(UiState.Loading)
    val resultPdfsState: StateFlow<UiState<List<ResultPdfEntry>>> = _resultPdfsState.asStateFlow()

    private val _notesState = MutableStateFlow<UiState<List<NoteEntry>>>(UiState.Loading)
    val notesState: StateFlow<UiState<List<NoteEntry>>> = _notesState.asStateFlow()

    private val attendanceCache = mutableMapOf<String, List<AttendanceRecord>>()
    private val diaryCache = mutableMapOf<String, List<DiaryEntry>>()
    private val testSchedulesCache = mutableMapOf<String, List<TestSchedule>>()
    private val syllabusCache = mutableMapOf<String, List<SyllabusEntry>>()
    private val resultsCache = mutableMapOf<String, List<ResultRecord>>()
    private val resultPdfsCache = mutableMapOf<String, List<ResultPdfEntry>>()
    private val notesCache = mutableMapOf<String, List<NoteEntry>>()

    private var sectionLoadJob: Job? = null

    init {
        val currentUser = Firebase.auth.currentUser
        if (currentUser != null && sessionStore?.isActiveSessionUid(currentUser.uid) == true) {
            _enrolledTeacherUid.value = currentUser.uid
            viewModelScope.launch {
                repository.ensureTeacherEnrolled(currentUser).onFailure { error ->
                    _isErrorStatus.value = true
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Unable to verify teacher access.")
                }
            }
        }
    }

    fun isPermanentlyUnlockedFor(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return _enrolledTeacherUid.value == user.uid || sessionStore?.isActiveSessionUid(user.uid) == true
    }

    fun verifyPasscodeStep(
        passcode: String,
        currentUser: FirebaseUser?,
        onEnrolled: () -> Unit,
        onNeedGoogleSignIn: () -> Unit,
        onError: (String) -> Unit
    ) {
        val trimmed = passcode.trim()
        if (trimmed.isEmpty()) {
            onError("Please enter the teacher passcode.")
            return
        }
        if (!accessGate.verifyPasscode(trimmed)) {
            _isPasscodeVerifiedStep.value = false
            onError("Incorrect passcode. Please try again.")
            return
        }
        _isPasscodeVerifiedStep.value = true
        if (currentUser != null && sessionStore?.isTeacherUidEnrolled(currentUser.uid) == true) {
            completeGoogleSignInEnrollment(currentUser, onEnrolled, onError)
        } else {
            onNeedGoogleSignIn()
        }
    }

    fun completeGoogleSignInEnrollment(
        user: FirebaseUser?,
        onEnrolled: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (user == null) {
            onError("Please sign in with a Google account to continue.")
            return
        }
        viewModelScope.launch {
            _isEnrollingTeacher.value = true
            val result = repository.ensureTeacherEnrolled(user)
            _isEnrollingTeacher.value = false
            result.fold(
                onSuccess = {
                    sessionStore?.markTeacherUidEnrolled(user.uid)
                    _enrolledTeacherUid.value = user.uid
                    _isPasscodeVerifiedStep.value = false
                    notifyAuthChanged()
                    onEnrolled()
                },
                onFailure = { error ->
                    onError(error.toUserFriendlyFirestoreMessage("Unable to activate cloud access for this Google account."))
                }
            )
        }
    }

    fun ensureSignedInTeacherEnrolled(user: FirebaseUser?) {
        if (user == null) return
        viewModelScope.launch {
            repository.ensureTeacherEnrolled(user).fold(
                onSuccess = {
                    sessionStore?.markTeacherUidEnrolled(user.uid)
                    _enrolledTeacherUid.value = user.uid
                    notifyAuthChanged()
                    clearStatus()
                },
                onFailure = { error ->
                    _isErrorStatus.value = true
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Failed to verify teacher profile.")
                }
            )
        }
    }

    fun resetPasscodeStep() {
        _isPasscodeVerifiedStep.value = false
    }

    fun switchTeacherAccount(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onComplete: () -> Unit
    ) {
        _isPasscodeVerifiedStep.value = false
        _enrolledTeacherUid.value = null
        sessionStore?.clearActiveSession()
        clearStatus()
        signOutTeacher(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = {
                notifyAuthChanged()
                onComplete()
            }
        )
    }

    fun selectClass(className: String) {
        if (className in SchoolClasses.classes) {
            _selectedClass.value = className
            _activeSection.value?.let { active ->
                if (active != SchoolSection.ANNOUNCEMENTS) {
                    openManageSection(active, className)
                }
            }
        }
    }

    fun openManageSection(section: SchoolSection, className: String? = null) {
        _activeSection.value = section
        if (className != null && className in SchoolClasses.classes) {
            _selectedClass.value = className
        }
        val activeClass = _selectedClass.value

        sectionLoadJob?.cancel()
        sectionLoadJob = viewModelScope.launch {
            try {
                when (section) {
                    SchoolSection.ANNOUNCEMENTS -> {
                        val hasExisting = _announcementsState.value is UiState.Success
                        if (hasExisting) _isRefreshingSection.value = true else _announcementsState.value = UiState.Loading
                        val fetched = repository.fetchAnnouncements()
                        if (fetched is UiState.Success || !hasExisting) {
                            _announcementsState.value = fetched
                        }
                    }

                    SchoolSection.ATTENDANCE -> {
                        val cached = attendanceCache[activeClass]?.filterNot {
                            ExpiryPolicy.isExpired(it.expiresAt, it.createdAt, it.expiryDays)
                        }
                        if (cached != null) {
                            attendanceCache[activeClass] = cached
                            _attendanceState.value = UiState.Success(cached)
                            _isRefreshingSection.value = true
                        } else {
                            _attendanceState.value = UiState.Loading
                        }
                        val fetched = repository.fetchAttendanceForClass(activeClass)
                        if (fetched is UiState.Success) {
                            attendanceCache[activeClass] = fetched.data
                            _attendanceState.value = fetched
                        } else if (cached == null) {
                            _attendanceState.value = fetched
                        }
                    }

                    SchoolSection.DIARY -> {
                        val cached = diaryCache[activeClass]?.filterNot {
                            ExpiryPolicy.isExpired(it.expiresAt, it.createdAt, it.expiryDays)
                        }
                        if (cached != null) {
                            diaryCache[activeClass] = cached
                            _diaryState.value = UiState.Success(cached)
                            _isRefreshingSection.value = true
                        } else {
                            _diaryState.value = UiState.Loading
                        }
                        val fetched = repository.fetchDiaryForClass(activeClass)
                        if (fetched is UiState.Success) {
                            diaryCache[activeClass] = fetched.data
                            _diaryState.value = fetched
                        } else if (cached == null) {
                            _diaryState.value = fetched
                        }
                    }

                    SchoolSection.TEST_SCHEDULES -> {
                        val cached = testSchedulesCache[activeClass]
                        if (cached != null) {
                            _testSchedulesState.value = UiState.Success(cached)
                            _isRefreshingSection.value = true
                        } else {
                            _testSchedulesState.value = UiState.Loading
                        }
                        val fetched = repository.fetchTestSchedulesForClass(activeClass)
                        if (fetched is UiState.Success) {
                            testSchedulesCache[activeClass] = fetched.data
                            _testSchedulesState.value = fetched
                        } else if (cached == null) {
                            _testSchedulesState.value = fetched
                        }
                    }

                    SchoolSection.SYLLABUS -> {
                        val cached = syllabusCache[activeClass]
                        if (cached != null) {
                            _syllabusState.value = UiState.Success(cached)
                            _isRefreshingSection.value = true
                        } else {
                            _syllabusState.value = UiState.Loading
                        }
                        val fetched = repository.fetchSyllabusForClass(activeClass)
                        if (fetched is UiState.Success) {
                            syllabusCache[activeClass] = fetched.data
                            _syllabusState.value = fetched
                        } else if (cached == null) {
                            _syllabusState.value = fetched
                        }
                    }

                    SchoolSection.RESULTS -> {
                        val cachedRows = resultsCache[activeClass]
                        val cachedPdfs = resultPdfsCache[activeClass]
                        if (cachedRows != null || cachedPdfs != null) {
                            _resultsState.value = UiState.Success(cachedRows.orEmpty())
                            _resultPdfsState.value = UiState.Success(cachedPdfs.orEmpty())
                            _isRefreshingSection.value = true
                        } else {
                            _resultsState.value = UiState.Loading
                            _resultPdfsState.value = UiState.Loading
                        }
                        coroutineScope {
                            val rowsDeferred = async { repository.fetchTeacherResultsForClass(activeClass) }
                            val pdfsDeferred = async { repository.fetchTeacherResultPdfsForClass(activeClass) }
                            val fetchedRows = rowsDeferred.await()
                            val fetchedPdfs = pdfsDeferred.await()

                            if (fetchedRows is UiState.Success) {
                                resultsCache[activeClass] = fetchedRows.data
                                _resultsState.value = fetchedRows
                            } else if (cachedRows == null) {
                                _resultsState.value = fetchedRows
                            }

                            if (fetchedPdfs is UiState.Success) {
                                resultPdfsCache[activeClass] = fetchedPdfs.data
                                _resultPdfsState.value = fetchedPdfs
                            } else if (cachedPdfs == null) {
                                _resultPdfsState.value = fetchedPdfs
                            }
                        }
                    }

                    SchoolSection.NOTES -> {
                        val cached = notesCache[activeClass]
                        if (cached != null) {
                            _notesState.value = UiState.Success(cached)
                            _isRefreshingSection.value = true
                        } else {
                            _notesState.value = UiState.Loading
                        }
                        val fetched = repository.fetchNotesForClass(activeClass)
                        if (fetched is UiState.Success) {
                            notesCache[activeClass] = fetched.data
                            _notesState.value = fetched
                        } else if (cached == null) {
                            _notesState.value = fetched
                        }
                    }
                }
            } finally {
                _isRefreshingSection.value = false
            }
        }
    }

    fun notifyAuthChanged() {
        _needsCloudAuthVerification.value = false
        _activeSection.value?.let { openManageSection(it) }
    }

    fun clearStatus() {
        _statusMessage.value = null
        _isErrorStatus.value = false
        _needsCloudAuthVerification.value = false
        repository.clearSyncError()
    }

    private fun runMutation(
        sectionToRefresh: SchoolSection,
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
                    delay(200L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> syncedMessage
                        WriteOutcome.QUEUED_OFFLINE -> queuedOfflineMessage
                    }
                    onSuccess()
                    openManageSection(sectionToRefresh)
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
            sectionToRefresh = SchoolSection.ANNOUNCEMENTS,
            uploadLabel = if (existingId == null) "Publishing announcement..." else "Updating announcement...",
            syncedMessage = syncedText,
            queuedOfflineMessage = offlineText,
            onSuccess = onSuccess
        ) {
            repository.saveAnnouncement(existingId, title, message, targetClass, date, notifyStudents)
        }
    }

    fun deleteAnnouncement(id: String) = runMutation(
        sectionToRefresh = SchoolSection.ANNOUNCEMENTS,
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
        expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS,
        onSuccess: () -> Unit = {}
    ) = runMutation(
        sectionToRefresh = SchoolSection.ATTENDANCE,
        uploadLabel = "Uploading attendance...",
        syncedMessage = "Attendance published for $className.",
        onSuccess = onSuccess
    ) {
        repository.publishAttendance(existingId, className, date, absentStudents, expiryDays)
    }

    fun deleteAttendance(id: String) = runMutation(
        sectionToRefresh = SchoolSection.ATTENDANCE,
        uploadLabel = "Removing attendance record...",
        syncedMessage = "Attendance record deleted."
    ) {
        repository.deleteAttendance(id)
    }

    fun saveDiaryWithMedia(
        existingId: String?,
        className: String,
        title: String,
        diaryType: DiaryType,
        content: String,
        existingImageUrl: String?,
        selectedImageUri: Uri?,
        existingPdfUrl: String?,
        existingPdfFileName: String?,
        selectedPdfUri: Uri?,
        contentResolver: ContentResolver,
        additionalNotes: String,
        date: String,
        expiryDays: Int = ExpiryPolicy.DEFAULT_EXPIRY_DAYS,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            val initialLabel = when {
                diaryType == DiaryType.IMAGE && selectedImageUri != null -> "Uploading diary image..."
                diaryType == DiaryType.PDF && selectedPdfUri != null -> "Uploading diary PDF..."
                else -> "Publishing diary..."
            }
            _uploadProgress.value = UploadProgressState(label = initialLabel, progress = 0.08f)

            var finalImageUrl = existingImageUrl
            var finalPdfUrl = existingPdfUrl
            var finalPdfName = existingPdfFileName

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
            } else if (diaryType == DiaryType.PDF && selectedPdfUri != null) {
                val uploadRes = repository.uploadPdfDocument(
                    folder = SchoolRepository.FOLDER_DIARY_PDFS,
                    className = className,
                    pdfUri = selectedPdfUri,
                    contentResolver = contentResolver,
                    onProgress = { pct ->
                        _uploadProgress.value = UploadProgressState(
                            label = "Uploading diary PDF...",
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
                    _statusMessage.value = err?.toUserFriendlyFirestoreMessage("PDF upload failed.")
                    return@launch
                }
                val uploaded = uploadRes.getOrNull()
                finalPdfUrl = uploaded?.first
                finalPdfName = uploaded?.second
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
                pdfUrl = if (diaryType == DiaryType.PDF) finalPdfUrl else null,
                pdfFileName = if (diaryType == DiaryType.PDF) finalPdfName else null,
                additionalNotes = additionalNotes,
                date = date,
                expiryDays = expiryDays
            )
            saveRes.fold(
                onSuccess = { outcome ->
                    _uploadProgress.value = UploadProgressState(
                        label = if (outcome == WriteOutcome.SYNCED) "Diary uploaded" else "Saved offline",
                        progress = 1.0f
                    )
                    delay(200L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> if (existingId == null) "Diary published." else "Diary updated."
                        WriteOutcome.QUEUED_OFFLINE -> "Diary saved offline — queued to sync automatically once connected."
                    }
                    onSuccess()
                    openManageSection(SchoolSection.DIARY, className)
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
        sectionToRefresh = SchoolSection.DIARY,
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
        sectionToRefresh = SchoolSection.TEST_SCHEDULES,
        uploadLabel = if (existingId == null) "Publishing test schedule..." else "Updating test schedule...",
        syncedMessage = if (existingId == null) "Test schedule published." else "Test schedule updated.",
        onSuccess = onSuccess
    ) {
        repository.saveTestSchedule(existingId, className, subjectName, testDate, syllabus)
    }

    fun deleteTestSchedule(id: String) = runMutation(
        sectionToRefresh = SchoolSection.TEST_SCHEDULES,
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
        sectionToRefresh = SchoolSection.SYLLABUS,
        uploadLabel = if (existingId == null) "Publishing syllabus..." else "Updating syllabus...",
        syncedMessage = if (existingId == null) "Syllabus published." else "Syllabus updated.",
        onSuccess = onSuccess
    ) {
        repository.saveSyllabus(existingId, className, subjectName, title, content)
    }

    fun deleteSyllabus(id: String) = runMutation(
        sectionToRefresh = SchoolSection.SYLLABUS,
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
        sectionToRefresh = SchoolSection.RESULTS,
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
        sectionToRefresh = SchoolSection.RESULTS,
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
        sectionToRefresh = SchoolSection.RESULTS,
        uploadLabel = "Removing result record...",
        syncedMessage = "Result record deleted."
    ) {
        repository.deleteResultRecord(id)
    }

    fun saveResultPdf(
        existingId: String?,
        className: String,
        examName: String,
        subjectName: String,
        examDate: String,
        published: Boolean,
        existingPdfUrl: String?,
        existingPdfFileName: String?,
        selectedPdfUri: Uri?,
        contentResolver: ContentResolver,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            _uploadProgress.value = UploadProgressState(
                label = if (selectedPdfUri != null) "Uploading result PDF..." else "Saving result PDF...",
                progress = 0.08f
            )

            var finalPdfUrl = existingPdfUrl
            var finalPdfName = existingPdfFileName
            if (selectedPdfUri != null) {
                val uploadRes = repository.uploadPdfDocument(
                    folder = SchoolRepository.FOLDER_RESULT_PDFS,
                    className = className,
                    pdfUri = selectedPdfUri,
                    contentResolver = contentResolver,
                    onProgress = { pct ->
                        _uploadProgress.value = UploadProgressState(
                            label = "Uploading result PDF...",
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
                    _statusMessage.value = err?.toUserFriendlyFirestoreMessage("Result PDF upload failed.")
                    return@launch
                }
                val uploaded = uploadRes.getOrNull()
                finalPdfUrl = uploaded?.first
                finalPdfName = uploaded?.second
            } else {
                _uploadProgress.value = UploadProgressState(
                    label = "Updating result PDF...",
                    progress = 0.65f
                )
            }

            _uploadProgress.value = UploadProgressState(
                label = "Saving result metadata...",
                progress = 0.94f
            )

            val saveRes = repository.saveResultPdf(
                existingId = existingId,
                className = className,
                examName = examName,
                subjectName = subjectName,
                examDate = examDate,
                pdfUrl = finalPdfUrl,
                pdfFileName = finalPdfName,
                published = published
            )
            saveRes.fold(
                onSuccess = { outcome ->
                    _uploadProgress.value = UploadProgressState(
                        label = if (outcome == WriteOutcome.SYNCED) "Result PDF saved" else "Saved offline",
                        progress = 1.0f
                    )
                    delay(200L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> when {
                            existingId != null -> "Result PDF updated."
                            published -> "Result PDF published for $className."
                            else -> "Result PDF saved as unpublished draft."
                        }
                        WriteOutcome.QUEUED_OFFLINE -> "Saved offline — queued to sync automatically once connected."
                    }
                    onSuccess()
                    openManageSection(SchoolSection.RESULTS, className)
                },
                onFailure = { error ->
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _needsCloudAuthVerification.value = error.requiresTeacherCloudVerification()
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Failed to save result PDF.")
                }
            )
        }
    }

    fun deleteResultPdf(id: String) = runMutation(
        sectionToRefresh = SchoolSection.RESULTS,
        uploadLabel = "Removing result PDF...",
        syncedMessage = "Result PDF deleted."
    ) {
        repository.deleteResultPdf(id)
    }

    fun saveNote(
        existingId: String?,
        className: String,
        subjectName: String,
        title: String,
        content: String,
        existingPdfUrl: String?,
        existingPdfFileName: String?,
        selectedPdfUri: Uri?,
        clearExistingPdf: Boolean,
        contentResolver: ContentResolver,
        date: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            clearStatus()
            _uploadProgress.value = UploadProgressState(
                label = if (selectedPdfUri != null) "Uploading notes PDF..." else "Publishing study notes...",
                progress = 0.08f
            )

            var finalPdfUrl = if (clearExistingPdf) null else existingPdfUrl
            var finalPdfName = if (clearExistingPdf) null else existingPdfFileName

            if (selectedPdfUri != null) {
                val uploadRes = repository.uploadPdfDocument(
                    folder = SchoolRepository.FOLDER_NOTES_PDFS,
                    className = className,
                    pdfUri = selectedPdfUri,
                    contentResolver = contentResolver,
                    onProgress = { pct ->
                        _uploadProgress.value = UploadProgressState(
                            label = "Uploading notes PDF...",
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
                    _statusMessage.value = err?.toUserFriendlyFirestoreMessage("Notes PDF upload failed.")
                    return@launch
                }
                val uploaded = uploadRes.getOrNull()
                finalPdfUrl = uploaded?.first
                finalPdfName = uploaded?.second
            } else {
                _uploadProgress.value = UploadProgressState(
                    label = if (existingId == null) "Publishing study notes..." else "Updating study notes...",
                    progress = 0.65f
                )
            }

            _uploadProgress.value = UploadProgressState(
                label = "Saving notes to cloud...",
                progress = 0.94f
            )

            val saveRes = repository.saveNote(
                existingId = existingId,
                className = className,
                subjectName = subjectName,
                title = title,
                content = content,
                pdfUrl = finalPdfUrl,
                pdfFileName = finalPdfName,
                clearExistingPdf = clearExistingPdf && selectedPdfUri == null,
                date = date
            )
            saveRes.fold(
                onSuccess = { outcome ->
                    _uploadProgress.value = UploadProgressState(
                        label = if (outcome == WriteOutcome.SYNCED) "Notes uploaded" else "Saved offline",
                        progress = 1.0f
                    )
                    delay(200L)
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = false
                    _needsCloudAuthVerification.value = false
                    _statusMessage.value = when (outcome) {
                        WriteOutcome.SYNCED -> if (existingId == null) "Notes published." else "Notes updated."
                        WriteOutcome.QUEUED_OFFLINE -> "Notes saved offline — queued to sync automatically once connected."
                    }
                    onSuccess()
                    openManageSection(SchoolSection.NOTES, className)
                },
                onFailure = { error ->
                    _uploadProgress.value = null
                    _isBusy.value = false
                    _isErrorStatus.value = true
                    _needsCloudAuthVerification.value = error.requiresTeacherCloudVerification()
                    _statusMessage.value = error.toUserFriendlyFirestoreMessage("Failed to save notes.")
                }
            )
        }
    }

    fun deleteNote(id: String) = runMutation(
        sectionToRefresh = SchoolSection.NOTES,
        uploadLabel = "Removing note...",
        syncedMessage = "Note deleted."
    ) {
        repository.deleteNote(id)
    }
}
