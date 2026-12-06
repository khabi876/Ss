package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SchoolRepository
import com.example.data.StudentPreferencesStore
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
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

    private var initialAnnouncementsLoaded = false
    private val seenAnnouncementIds = mutableSetOf<String>()

    private val initialSectionSnapshotsDone = mutableSetOf<String>()
    private val seenSectionItemIds = mutableSetOf<String>()

    private val _newlyArrivedAnnouncement = MutableStateFlow<Announcement?>(null)
    val newlyArrivedAnnouncement: StateFlow<Announcement?> = _newlyArrivedAnnouncement.asStateFlow()

    private val _latestSectionAlert = MutableStateFlow<StudentNotificationItem?>(null)
    val latestSectionAlert: StateFlow<StudentNotificationItem?> = _latestSectionAlert.asStateFlow()

    init {
        viewModelScope.launch {
            markedClasses.collectLatest { classes ->
                NotificationHelper.syncMarkedClassTopics(classes)
                if (classes.isEmpty()) return@collectLatest

                // Observe real-time updates across all 6 class-specific sections for marked classes
                // so any teacher update immediately appears in the Student Notification Panel.
                val perClassFlows: List<Flow<List<StudentNotificationItem>>> = classes.map { cls ->
                    combine(
                        repository.observeAttendanceForClass(cls),
                        repository.observeDiaryForClass(cls),
                        repository.observeTestSchedulesForClass(cls),
                        repository.observeSyllabusForClass(cls),
                        repository.observePublishedResultsForClass(cls),
                        repository.observePublishedResultPdfsForClass(cls),
                        repository.observeNotesForClass(cls)
                    ) { flows ->
                        @Suppress("UNCHECKED_CAST")
                        val att = flows[0] as UiState<List<AttendanceRecord>>
                        @Suppress("UNCHECKED_CAST")
                        val diary = flows[1] as UiState<List<DiaryEntry>>
                        @Suppress("UNCHECKED_CAST")
                        val tests = flows[2] as UiState<List<TestSchedule>>
                        @Suppress("UNCHECKED_CAST")
                        val syllabus = flows[3] as UiState<List<SyllabusEntry>>
                        @Suppress("UNCHECKED_CAST")
                        val results = flows[4] as UiState<List<ResultRecord>>
                        @Suppress("UNCHECKED_CAST")
                        val resultPdfs = flows[5] as UiState<List<ResultPdfEntry>>
                        @Suppress("UNCHECKED_CAST")
                        val notes = flows[6] as UiState<List<NoteEntry>>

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
                                        isRead = true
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
                                        isRead = true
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
                                        isRead = true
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
                                        isRead = true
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
                                        isRead = true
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
                                        isRead = true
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
                                        isRead = true
                                    )
                                )
                            }
                        }
                    }
                }

                combine(perClassFlows) { arrayOfLists ->
                    arrayOfLists.flatMap { it }
                }.collect { items ->
                    val batchKey = classes.sorted().joinToString(",")
                    if (batchKey !in initialSectionSnapshotsDone) {
                        seenSectionItemIds.addAll(items.map { it.id })
                        initialSectionSnapshotsDone.add(batchKey)
                        preferencesStore?.recordNotificationsBatch(items)
                    } else {
                        val freshItems = items.filter { it.id !in seenSectionItemIds }
                        seenSectionItemIds.addAll(items.map { it.id })
                        if (freshItems.isNotEmpty()) {
                            val unread = freshItems.map { it.copy(isRead = false, timestampMillis = System.currentTimeMillis()) }
                            preferencesStore?.recordNotificationsBatch(unread)
                            _latestSectionAlert.value = unread.first()
                        }
                    }
                }
            }
        }
    }

    fun toggleMarkedClass(className: String) {
        val updated = preferencesStore?.toggleMarkedClass(className) ?: return
        if (className in updated && _selectedClass.value != className) {
            _selectedClass.value = className
        }
        // Immediately seed matching announcements already loaded for this marked class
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

    val announcementsState: StateFlow<UiState<List<Announcement>>> =
        repository.observeAnnouncements()
            .onEach { state ->
                val list = (state as? UiState.Success)?.data ?: return@onEach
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
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = UiState.Loading
            )

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        _selectedClass
            .flatMapLatest { repository.observeAttendanceForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val diaryState: StateFlow<UiState<List<DiaryEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeDiaryForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val testSchedulesState: StateFlow<UiState<List<TestSchedule>>> =
        _selectedClass
            .flatMapLatest { repository.observeTestSchedulesForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val syllabusState: StateFlow<UiState<List<SyllabusEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeSyllabusForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val resultsState: StateFlow<UiState<List<ResultRecord>>> =
        _selectedClass
            .flatMapLatest { repository.observePublishedResultsForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val resultPdfsState: StateFlow<UiState<List<ResultPdfEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observePublishedResultPdfsForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notesState: StateFlow<UiState<List<NoteEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeNotesForClass(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
}
