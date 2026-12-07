package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SchoolRepository
import com.example.data.StudentPreferencesStore
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.ExpiryPolicy
import com.example.model.NoteEntry
import com.example.model.ResultPdfEntry
import com.example.model.ResultRecord
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.StudentNotificationItem
import com.example.model.SyllabusEntry
import com.example.model.TestSchedule
import com.example.model.UiState
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StudentViewModel(
    private val repository: SchoolRepository,
    private val preferencesStore: StudentPreferencesStore? = null
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = repository.isOnline
    val isFromCache: StateFlow<Boolean> = repository.isFromCache
    val hasPendingWrites: StateFlow<Boolean> = repository.hasPendingWrites

    val markedClasses: StateFlow<Set<String>> =
        preferencesStore?.markedClasses ?: MutableStateFlow(emptySet<String>()).asStateFlow()

    val notifications: StateFlow<List<StudentNotificationItem>> =
        preferencesStore?.notifications ?: MutableStateFlow(emptyList<StudentNotificationItem>()).asStateFlow()

    val unreadNotificationCount: StateFlow<Int> =
        notifications
            .map { list -> list.count { !it.isRead } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = 0
            )

    private val _selectedAnnouncementFilter = MutableStateFlow(SchoolClasses.ALL_CLASSES)
    val selectedAnnouncementFilter: StateFlow<String> = _selectedAnnouncementFilter.asStateFlow()

    private val _selectedClass = MutableStateFlow(SchoolClasses.classes.first())
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private val _isInitialAppLoading = MutableStateFlow(true)
    val isInitialAppLoading: StateFlow<Boolean> = _isInitialAppLoading.asStateFlow()

    private val _isRefreshingSection = MutableStateFlow(false)
    val isRefreshingSection: StateFlow<Boolean> = _isRefreshingSection.asStateFlow()

    private var initialAnnouncementsLoaded = false
    private val seenAnnouncementIds = mutableSetOf<String>()

    private val _newlyArrivedAnnouncement = MutableStateFlow<Announcement?>(null)
    val newlyArrivedAnnouncement: StateFlow<Announcement?> = _newlyArrivedAnnouncement.asStateFlow()

    private val _latestSectionAlert = MutableStateFlow<StudentNotificationItem?>(null)
    val latestSectionAlert: StateFlow<StudentNotificationItem?> = _latestSectionAlert.asStateFlow()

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

    // In-memory cache per class so switching back to a visited option renders instantly while refreshing once
    private val attendanceCache = mutableMapOf<String, List<AttendanceRecord>>()
    private val diaryCache = mutableMapOf<String, List<DiaryEntry>>()
    private val testSchedulesCache = mutableMapOf<String, List<TestSchedule>>()
    private val syllabusCache = mutableMapOf<String, List<SyllabusEntry>>()
    private val resultsCache = mutableMapOf<String, List<ResultRecord>>()
    private val resultPdfsCache = mutableMapOf<String, List<ResultPdfEntry>>()
    private val notesCache = mutableMapOf<String, List<NoteEntry>>()

    private var announcementsJob: Job? = null
    private var sectionLoadJob: Job? = null

    init {
        performInitialAppLoad()
    }

    private fun performInitialAppLoad() {
        viewModelScope.launch {
            _isInitialAppLoading.value = true
            try {
                val classes = markedClasses.value
                NotificationHelper.syncMarkedClassTopics(classes)

                val annState = repository.fetchAnnouncements()
                applyAnnouncementsResult(annState)

                if (classes.isNotEmpty()) {
                    syncMarkedClassesOnce(classes)
                }
            } finally {
                _isInitialAppLoading.value = false
            }
        }
    }

    private suspend fun syncMarkedClassesOnce(classes: Set<String>) = coroutineScope {
        val jobs = classes.map { cls ->
            async {
                val att = repository.fetchAttendanceForClass(cls)
                val diary = repository.fetchDiaryForClass(cls)
                val tests = repository.fetchTestSchedulesForClass(cls)
                val syllabus = repository.fetchSyllabusForClass(cls)
                val results = repository.fetchPublishedResultsForClass(cls)
                val resultPdfs = repository.fetchPublishedResultPdfsForClass(cls)
                val notes = repository.fetchNotesForClass(cls)

                (att as? UiState.Success)?.data?.let { attendanceCache[cls] = it }
                (diary as? UiState.Success)?.data?.let { diaryCache[cls] = it }
                (tests as? UiState.Success)?.data?.let { testSchedulesCache[cls] = it }
                (syllabus as? UiState.Success)?.data?.let { syllabusCache[cls] = it }
                (results as? UiState.Success)?.data?.let { resultsCache[cls] = it }
                (resultPdfs as? UiState.Success)?.data?.let { resultPdfsCache[cls] = it }
                (notes as? UiState.Success)?.data?.let { notesCache[cls] = it }

                buildList {
                    (att as? UiState.Success)?.data?.take(3)?.forEach { r ->
                        add(
                            StudentNotificationItem(
                                id = "att_${r.id}",
                                title = "Attendance Updated (${r.className})",
                                message = if (r.absentStudents.isEmpty()) "All students marked present on ${r.date}."
                                else "Absent (${r.absentStudents.size}): ${r.absentStudents.joinToString(", ")}",
                                targetClass = r.className,
                                section = SchoolSection.ATTENDANCE,
                                date = r.date,
                                timestampMillis = r.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (diary as? UiState.Success)?.data?.take(3)?.forEach { d ->
                        val pdfHint = d.pdfFileName?.let { "PDF attached: $it" }
                        add(
                            StudentNotificationItem(
                                id = "diary_${d.id}",
                                title = "Diary: ${d.title}",
                                message = d.content.ifBlank {
                                    pdfHint ?: d.additionalNotes.ifBlank { "Media diary uploaded for ${d.className}." }
                                },
                                targetClass = d.className,
                                section = SchoolSection.DIARY,
                                date = d.date,
                                timestampMillis = d.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (tests as? UiState.Success)?.data?.take(3)?.forEach { t ->
                        add(
                            StudentNotificationItem(
                                id = "test_${t.id}",
                                title = "Test Scheduled: ${t.subjectName}",
                                message = "${t.testDate} • ${t.syllabus}",
                                targetClass = t.className,
                                section = SchoolSection.TEST_SCHEDULES,
                                date = t.testDate,
                                timestampMillis = t.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (syllabus as? UiState.Success)?.data?.take(3)?.forEach { s ->
                        add(
                            StudentNotificationItem(
                                id = "syl_${s.id}",
                                title = "Syllabus: ${s.subjectName} — ${s.title}",
                                message = s.content,
                                targetClass = s.className,
                                section = SchoolSection.SYLLABUS,
                                date = "",
                                timestampMillis = s.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (results as? UiState.Success)?.data?.take(3)?.forEach { res ->
                        add(
                            StudentNotificationItem(
                                id = "res_${res.id}",
                                title = "Result Published: ${res.subjectName}",
                                message = "${res.examName} (${res.examDate}) — ${res.studentName}",
                                targetClass = res.className,
                                section = SchoolSection.RESULTS,
                                date = res.examDate,
                                timestampMillis = res.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (resultPdfs as? UiState.Success)?.data?.take(3)?.forEach { rpdf ->
                        add(
                            StudentNotificationItem(
                                id = "rpdf_${rpdf.id}",
                                title = "Result PDF: ${rpdf.examName}",
                                message = "${rpdf.subjectName} (${rpdf.examDate}) • ${rpdf.pdfFileName}",
                                targetClass = rpdf.className,
                                section = SchoolSection.RESULTS,
                                date = rpdf.examDate,
                                timestampMillis = rpdf.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                    (notes as? UiState.Success)?.data?.take(3)?.forEach { n ->
                        add(
                            StudentNotificationItem(
                                id = "note_${n.id}",
                                title = "Notes: ${n.subjectName} — ${n.title}",
                                message = n.content.ifBlank { n.pdfFileName?.let { "PDF Notes: $it" } ?: "Study notes uploaded." },
                                targetClass = n.className,
                                section = SchoolSection.NOTES,
                                date = n.date,
                                timestampMillis = n.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
                                isRead = false
                            )
                        )
                    }
                }
            }
        }
        val existingIds = notifications.value.map { it.id }.toSet()
        val collected = jobs.awaitAll().flatten()
        val newlyDiscovered = collected.filter { it.id !in existingIds }
        if (newlyDiscovered.isNotEmpty()) {
            preferencesStore?.recordNotificationsBatch(newlyDiscovered)
            if (existingIds.isNotEmpty()) {
                _latestSectionAlert.value = newlyDiscovered.first()
            }
        }
    }

    private fun applyAnnouncementsResult(state: UiState<List<Announcement>>) {
        val current = _announcementsState.value
        if (state is UiState.Error && current is UiState.Success && current.data.isNotEmpty()) {
            return
        }
        _announcementsState.value = state
        val list = (state as? UiState.Success)?.data ?: return
        val marked = markedClasses.value
        val relevant = list.filter { ann ->
            marked.isEmpty() ||
                ann.targetClass == SchoolClasses.ALL_CLASSES ||
                ann.targetClass in marked
        }

        if (!initialAnnouncementsLoaded) {
            seenAnnouncementIds.addAll(list.map { it.id })
            initialAnnouncementsLoaded = true
            preferencesStore?.recordNotificationsBatch(
                relevant.take(15).map { ann ->
                    StudentNotificationItem(
                        id = "ann_${ann.id}",
                        title = ann.title,
                        message = ann.message,
                        targetClass = ann.targetClass,
                        section = SchoolSection.ANNOUNCEMENTS,
                        date = ann.date,
                        timestampMillis = ann.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                        isRead = true
                    )
                }
            )
        } else {
            val freshItems = list.filter { it.id.isNotBlank() && it.id !in seenAnnouncementIds }
            seenAnnouncementIds.addAll(list.map { it.id })
            freshItems
                .filter { ann ->
                    marked.isEmpty() ||
                        ann.targetClass == SchoolClasses.ALL_CLASSES ||
                        ann.targetClass in marked
                }
                .forEach { fresh ->
                    preferencesStore?.recordNotification(
                        StudentNotificationItem(
                            id = "ann_${fresh.id}",
                            title = fresh.title,
                            message = fresh.message,
                            targetClass = fresh.targetClass,
                            section = SchoolSection.ANNOUNCEMENTS,
                            date = fresh.date,
                            timestampMillis = System.currentTimeMillis(),
                            isRead = false
                        )
                    )
                    if (fresh.notifyStudents) {
                        _newlyArrivedAnnouncement.value = fresh
                    }
                }
        }
    }

    fun refreshAnnouncementsOnOpen() {
        announcementsJob?.cancel()
        announcementsJob = viewModelScope.launch {
            if (_announcementsState.value !is UiState.Success) {
                _announcementsState.value = UiState.Loading
            } else {
                _isRefreshingSection.value = true
            }
            try {
                val res = repository.fetchAnnouncements()
                applyAnnouncementsResult(res)
            } finally {
                _isRefreshingSection.value = false
            }
        }
    }

    fun openSection(section: SchoolSection, className: String) {
        if (className in SchoolClasses.classes) {
            _selectedClass.value = className
        }
        val activeClass = _selectedClass.value

        sectionLoadJob?.cancel()
        sectionLoadJob = viewModelScope.launch {
            try {
                when (section) {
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
                            val rowsDeferred = async { repository.fetchPublishedResultsForClass(activeClass) }
                            val pdfsDeferred = async { repository.fetchPublishedResultPdfsForClass(activeClass) }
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

                    SchoolSection.ANNOUNCEMENTS -> refreshAnnouncementsOnOpen()
                }
            } finally {
                _isRefreshingSection.value = false
            }
        }
    }

    fun toggleMarkedClass(className: String) {
        val updated = preferencesStore?.toggleMarkedClass(className) ?: return
        NotificationHelper.syncMarkedClassTopics(updated)
        if (className in updated && _selectedClass.value != className) {
            _selectedClass.value = className
        }
        val loadedAnnouncements = (announcementsState.value as? UiState.Success)?.data.orEmpty()
        val matching = loadedAnnouncements.filter {
            it.targetClass == SchoolClasses.ALL_CLASSES || it.targetClass in updated
        }.map { ann ->
            StudentNotificationItem(
                id = "ann_${ann.id}",
                title = ann.title,
                message = ann.message,
                targetClass = ann.targetClass,
                section = SchoolSection.ANNOUNCEMENTS,
                date = ann.date,
                timestampMillis = ann.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                isRead = false
            )
        }
        preferencesStore.recordNotificationsBatch(matching)
        if (className in updated) {
            viewModelScope.launch {
                syncMarkedClassesOnce(setOf(className))
            }
        }
    }

    fun markAllNotificationsRead() {
        preferencesStore?.markAllNotificationsRead()
    }

    fun markNotificationRead(id: String) {
        preferencesStore?.markNotificationRead(id)
    }

    fun clearNotifications() {
        preferencesStore?.clearNotifications()
    }

    fun dismissNewAnnouncementAlert() {
        _newlyArrivedAnnouncement.value = null
        _latestSectionAlert.value = null
    }

    fun selectAnnouncementFilter(target: String) {
        _selectedAnnouncementFilter.value = target
    }

    fun selectClass(className: String) {
        if (className in SchoolClasses.classes) {
            _selectedClass.value = className
        }
    }
}
