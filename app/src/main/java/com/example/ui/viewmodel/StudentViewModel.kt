package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SchoolRepository
import com.example.data.toUserFriendlyFirestoreMessage
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.NoteEntry
import com.example.model.ResultRecord
import com.example.model.SchoolClasses
import com.example.model.SyllabusEntry
import com.example.model.TestSchedule
import com.example.model.UiState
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
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class StudentViewModel(
    private val repository: SchoolRepository
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = repository.isOnline
    val isFromCache: StateFlow<Boolean> = repository.isFromCache
    val hasPendingWrites: StateFlow<Boolean> = repository.hasPendingWrites

    private val _selectedAnnouncementFilter = MutableStateFlow(SchoolClasses.ALL_CLASSES)
    val selectedAnnouncementFilter: StateFlow<String> = _selectedAnnouncementFilter.asStateFlow()

    private val _selectedClass = MutableStateFlow(SchoolClasses.classes.first())
    val selectedClass: StateFlow<String> = _selectedClass.asStateFlow()

    private var initialAnnouncementsLoaded = false
    private val seenAnnouncementIds = mutableSetOf<String>()

    private val _newlyArrivedAnnouncement = MutableStateFlow<Announcement?>(null)
    val newlyArrivedAnnouncement: StateFlow<Announcement?> = _newlyArrivedAnnouncement.asStateFlow()

    fun dismissNewAnnouncementAlert() {
        _newlyArrivedAnnouncement.value = null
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
            .onEach { list ->
                if (!initialAnnouncementsLoaded) {
                    seenAnnouncementIds.addAll(list.map { it.id })
                    initialAnnouncementsLoaded = true
                } else {
                    val fresh = list.firstOrNull { it.id.isNotBlank() && it.id !in seenAnnouncementIds }
                    seenAnnouncementIds.addAll(list.map { it.id })
                    if (fresh != null && fresh.notifyStudents) {
                        _newlyArrivedAnnouncement.value = fresh
                    }
                }
            }
            .asUiState("announcements")

    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> =
        _selectedClass
            .flatMapLatest { repository.observeAttendanceForClass(it) }
            .asUiState("attendance")

    val diaryState: StateFlow<UiState<List<DiaryEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeDiaryForClass(it) }
            .asUiState("diary")

    val testSchedulesState: StateFlow<UiState<List<TestSchedule>>> =
        _selectedClass
            .flatMapLatest { repository.observeTestSchedulesForClass(it) }
            .asUiState("testSchedules")

    val syllabusState: StateFlow<UiState<List<SyllabusEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeSyllabusForClass(it) }
            .asUiState("syllabus")

    val resultsState: StateFlow<UiState<List<ResultRecord>>> =
        _selectedClass
            .flatMapLatest { repository.observePublishedResultsForClass(it) }
            .asUiState("results")

    val notesState: StateFlow<UiState<List<NoteEntry>>> =
        _selectedClass
            .flatMapLatest { repository.observeNotesForClass(it) }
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

    private companion object {
        const val TAG = "StudentVM"
    }
}
