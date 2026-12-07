package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.ExpiryPolicy
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.UiState
import com.example.model.UploadProgressState
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.DatePickerOutlinedField
import com.example.ui.components.DevelopedByFooter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ExpiryCountdownBadge
import com.example.ui.components.ExpiryDaysSelector
import com.example.ui.components.PdfAttachmentCard
import com.example.ui.components.PdfUriUtils
import com.example.ui.components.PendingSyncBadge
import com.example.ui.components.SchoolDateUtils
import com.example.ui.components.SchoolLoadingState
import com.example.ui.components.SelectedPdfDraftCard
import com.example.ui.components.StatusBanner
import com.example.ui.components.UploadProgressBanner
import com.example.ui.components.rememberScrollSafeState
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.DiaryTeal
import com.example.ui.theme.DiaryTealContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.LightBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

@Composable
private fun teacherTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RoyalBlue,
    unfocusedBorderColor = BorderSlate
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageAnnouncementsScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.ANNOUNCEMENTS)
    }

    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleAnnouncementsState = rememberScrollSafeState(announcementsState, listState)
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
    val needsCloudAuth by viewModel.needsCloudAuthVerification.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val pendingDocumentIds by viewModel.pendingDocumentIds.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()

    var editingId by remember { mutableStateOf<String?>(null) }
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var targetClass by remember { mutableStateOf(SchoolClasses.ALL_CLASSES) }
    var date by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var notifyStudents by remember { mutableStateOf(true) }

    val resetForm = {
        editingId = null
        title = ""
        message = ""
        targetClass = SchoolClasses.ALL_CLASSES
        date = SchoolDateUtils.todayIso()
        notifyStudents = true
    }

    TeacherScaffold(
        title = "Manage Announcements",
        currentUser = currentUser,
        statusMessage = statusMessage,
        isErrorStatus = isErrorStatus,
        needsCloudAuth = needsCloudAuth,
        uploadProgress = uploadProgress,
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        isRefreshing = isRefreshing,
        listState = listState,
        onRefresh = { viewModel.openManageSection(SchoolSection.ANNOUNCEMENTS) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "announcement_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, BorderSlate)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Publish New Announcement" else "Edit Announcement",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Announcement Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = teacherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("announcement_title_input")
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Announcement Message") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        colors = teacherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("announcement_message_input")
                    )
                    Text("Target Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = targetClass,
                        onClassSelected = { targetClass = it },
                        classes = SchoolClasses.announcementTargets,
                        tagPrefix = "announcement_target"
                    )
                    DatePickerOutlinedField(
                        label = "Announcement Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { date = it },
                        testTag = "announcement_date_input"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notify Students (FCM Push)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (notifyStudents) {
                                    "Students marking $targetClass will receive an instant notification when published."
                                } else {
                                    "Announcement will post silently without a push alert."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = notifyStudents,
                            onCheckedChange = { notifyStudents = it },
                            modifier = Modifier.testTag("announcement_notify_switch")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveAnnouncement(
                                    existingId = editingId,
                                    title = title,
                                    message = message,
                                    targetClass = targetClass,
                                    date = date,
                                    notifyStudents = notifyStudents,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("publish_announcement_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(
                                    Modifier.size(20.dp),
                                    color = CardWhite,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(if (editingId == null) "Publish Announcement" else "Update Announcement")
                            }
                        }
                        if (editingId != null) {
                            OutlinedButton(
                                onClick = resetForm,
                                modifier = Modifier.heightIn(min = 50.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Published Announcements",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        when (val state = visibleAnnouncementsState) {
            is UiState.Loading -> item { LoaderBox("Loading announcements...") }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.Megaphone, "No announcement available.") }
                } else {
                    items(state.data, key = { it.id }, contentType = { "announcement" }) { item ->
                        AnnouncementAdminCard(
                            item = item,
                            isPendingSync = item.id in pendingDocumentIds,
                            onEdit = {
                                editingId = item.id
                                title = item.title
                                message = item.message
                                targetClass = item.targetClass
                                date = item.date
                                notifyStudents = item.notifyStudents
                            },
                            onDelete = { viewModel.deleteAnnouncement(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementAdminCard(
    item: Announcement,
    isPendingSync: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LightBlue
                    ) {
                        Text(
                            text = "${item.targetClass} • ${item.date}",
                            style = MaterialTheme.typography.labelMedium,
                            color = RoyalBlue,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (isPendingSync) PendingSyncBadge()
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Pencil, contentDescription = "Edit announcement", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Trash2, contentDescription = "Delete announcement", tint = ErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(item.message, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageAttendanceScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.ATTENDANCE)
    }

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleAttendanceState = rememberScrollSafeState(attendanceState, listState)
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
    val needsCloudAuth by viewModel.needsCloudAuthVerification.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val pendingDocumentIds by viewModel.pendingDocumentIds.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()

    var editingId by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var expiryDays by remember { mutableIntStateOf(ExpiryPolicy.DEFAULT_EXPIRY_DAYS) }
    val absentStudentInputs = remember { mutableStateListOf("") }

    LaunchedEffect(selectedClass, date, attendanceState) {
        val list = (attendanceState as? UiState.Success)?.data ?: return@LaunchedEffect
        val match = list.firstOrNull { it.date == date && it.className == selectedClass }
        if (match != null && editingId != match.id) {
            editingId = match.id
            expiryDays = ExpiryPolicy.clampExpiryDays(match.expiryDays)
            absentStudentInputs.clear()
            if (match.absentStudents.isEmpty()) {
                absentStudentInputs.add("")
            } else {
                absentStudentInputs.addAll(match.absentStudents)
            }
        }
    }

    TeacherScaffold(
        title = "Manage Attendance",
        currentUser = currentUser,
        statusMessage = statusMessage,
        isErrorStatus = isErrorStatus,
        needsCloudAuth = needsCloudAuth,
        uploadProgress = uploadProgress,
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        isRefreshing = isRefreshing,
        listState = listState,
        onRefresh = { viewModel.openManageSection(SchoolSection.ATTENDANCE) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "attendance_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, BorderSlate)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Upload Class Attendance" else "Edit Attendance ($selectedClass • $date)",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = {
                            editingId = null
                            expiryDays = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
                            absentStudentInputs.clear()
                            absentStudentInputs.add("")
                            viewModel.selectClass(it)
                        },
                        accentColor = SuccessGreen,
                        tagPrefix = "attendance_class"
                    )
                    DatePickerOutlinedField(
                        label = "2. Attendance Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { newDate ->
                            editingId = null
                            expiryDays = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
                            date = newDate
                        },
                        testTag = "attendance_date_input"
                    )
                    Text(
                        text = "3. Absent Student Names (leave empty if all present)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )

                    absentStudentInputs.forEachIndexed { idx, value ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = value,
                                onValueChange = { absentStudentInputs[idx] = it },
                                label = { Text("Absent Student ${idx + 1}") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = teacherTextFieldColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("absent_student_input_$idx")
                            )
                            if (absentStudentInputs.size > 1) {
                                IconButton(
                                    onClick = { absentStudentInputs.removeAt(idx) },
                                    modifier = Modifier.size(48.dp).testTag("remove_absent_student_$idx")
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.X,
                                        contentDescription = "Remove student box",
                                        tint = ErrorRed
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { absentStudentInputs.add("") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("add_another_student_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RoyalBlue),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBlue)
                    ) {
                        Icon(LucideIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Another Student")
                    }

                    ExpiryDaysSelector(
                        selectedDays = expiryDays,
                        onDaysSelected = { expiryDays = it },
                        accentColor = SuccessGreen,
                        tagPrefix = "attendance"
                    )

                    Button(
                        onClick = {
                            viewModel.publishAttendance(
                                existingId = editingId,
                                className = selectedClass,
                                date = date,
                                absentStudents = absentStudentInputs.toList(),
                                expiryDays = expiryDays
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("publish_attendance_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = CardWhite
                        )
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                        else Text(if (editingId == null) "Publish Attendance" else "Update Attendance")
                    }
                }
            }
        }

        item {
            Text(
                text = "Saved Attendance — Class $selectedClass",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        when (val state = visibleAttendanceState) {
            is UiState.Loading -> item { LoaderBox("Loading attendance records...") }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.UserCheck, "Attendance not uploaded yet.") }
                } else {
                    items(state.data, key = { it.id }, contentType = { "attendance" }) { record ->
                        AttendanceAdminCard(
                            record = record,
                            isPendingSync = record.id in pendingDocumentIds,
                            onEdit = {
                                editingId = record.id
                                date = record.date
                                expiryDays = ExpiryPolicy.clampExpiryDays(record.expiryDays)
                                absentStudentInputs.clear()
                                if (record.absentStudents.isEmpty()) absentStudentInputs.add("")
                                else absentStudentInputs.addAll(record.absentStudents)
                            },
                            onDelete = {
                                if (editingId == record.id) {
                                    editingId = null
                                    expiryDays = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
                                }
                                viewModel.deleteAttendance(record.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttendanceAdminCard(
    record: AttendanceRecord,
    isPendingSync: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = SuccessGreenContainer) {
                        Text(
                            text = "${record.className} • ${record.date}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SuccessGreen,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (isPendingSync) PendingSyncBadge()
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Pencil, contentDescription = "Edit attendance", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Trash2, contentDescription = "Delete attendance", tint = ErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
            ExpiryCountdownBadge(
                expiresAt = record.expiresAt,
                expiryDays = record.expiryDays
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (record.absentStudents.isEmpty()) "All students present"
                else "Absent (${record.absentStudents.size}): ${record.absentStudents.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManageDiaryScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.DIARY)
    }

    val context = LocalContext.current
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val diaryState by viewModel.diaryState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleDiaryState = rememberScrollSafeState(diaryState, listState, resetKey = selectedClass)
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
    val needsCloudAuth by viewModel.needsCloudAuthVerification.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val pendingDocumentIds by viewModel.pendingDocumentIds.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()

    var editingId by remember { mutableStateOf<String?>(null) }
    var diaryType by remember { mutableStateOf(DiaryType.TEXT) }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var additionalNotes by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var expiryDays by remember { mutableIntStateOf(ExpiryPolicy.DEFAULT_EXPIRY_DAYS) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var existingImageUrl by remember { mutableStateOf<String?>(null) }
    var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }
    var existingPdfUrl by remember { mutableStateOf<String?>(null) }
    var existingPdfFileName by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) selectedImageUri = uri
        }
    )

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) selectedPdfUri = uri
        }
    )

    val resetForm = {
        editingId = null
        title = ""
        content = ""
        additionalNotes = ""
        date = SchoolDateUtils.todayIso()
        expiryDays = ExpiryPolicy.DEFAULT_EXPIRY_DAYS
        selectedImageUri = null
        existingImageUrl = null
        selectedPdfUri = null
        existingPdfUrl = null
        existingPdfFileName = null
    }

    TeacherScaffold(
        title = "Manage Diary",
        currentUser = currentUser,
        statusMessage = statusMessage,
        isErrorStatus = isErrorStatus,
        needsCloudAuth = needsCloudAuth,
        uploadProgress = uploadProgress,
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        isRefreshing = isRefreshing,
        listState = listState,
        onRefresh = { viewModel.openManageSection(SchoolSection.DIARY) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "diary_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                border = BorderStroke(1.dp, BorderSlate)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Upload Class Diary" else "Edit Diary Entry",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        accentColor = DiaryTeal,
                        tagPrefix = "diary_class"
                    )

                    Text("2. Diary Format", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = diaryType == DiaryType.TEXT,
                            onClick = { diaryType = DiaryType.TEXT },
                            label = { Text("Text Diary") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DiaryTeal,
                                selectedLabelColor = CardWhite
                            )
                        )
                        FilterChip(
                            selected = diaryType == DiaryType.IMAGE,
                            onClick = { diaryType = DiaryType.IMAGE },
                            label = { Text("Image Diary") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DiaryTeal,
                                selectedLabelColor = CardWhite
                            )
                        )
                        FilterChip(
                            selected = diaryType == DiaryType.PDF,
                            onClick = { diaryType = DiaryType.PDF },
                            label = { Text("PDF Diary") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DiaryTeal,
                                selectedLabelColor = CardWhite
                            ),
                            modifier = Modifier.testTag("diary_format_pdf_chip")
                        )
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Diary Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = teacherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("diary_title_input")
                    )

                    DatePickerOutlinedField(
                        label = "Diary Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { date = it },
                        testTag = "diary_date_input"
                    )

                    when (diaryType) {
                        DiaryType.TEXT -> {
                            OutlinedTextField(
                                value = content,
                                onValueChange = { content = it },
                                label = { Text("Diary Content") },
                                minLines = 3,
                                shape = RoundedCornerShape(12.dp),
                                colors = teacherTextFieldColors(),
                                modifier = Modifier.fillMaxWidth().testTag("diary_content_input")
                            )
                        }
                        DiaryType.IMAGE -> {
                            OutlinedButton(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("select_diary_image_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DiaryTeal),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DiaryTeal)
                            ) {
                                Icon(LucideIcons.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (selectedImageUri != null || existingImageUrl != null) "Change Diary Image" else "Select Image From Device")
                            }

                            val previewModel: Any? = selectedImageUri ?: existingImageUrl
                            if (previewModel != null) {
                                AsyncImage(
                                    model = previewModel,
                                    contentDescription = "Selected diary image preview",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }
                        DiaryType.PDF -> {
                            OutlinedButton(
                                onClick = {
                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("select_diary_pdf_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DiaryTeal),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DiaryTeal)
                            ) {
                                Icon(LucideIcons.UploadCloud, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (selectedPdfUri != null || !existingPdfUrl.isNullOrBlank()) "Change Diary PDF" else "Select PDF From Device")
                            }

                            val displayPdfName = selectedPdfUri?.let { PdfUriUtils.resolveDisplayName(context.contentResolver, it) }
                                ?: existingPdfFileName?.takeIf { !existingPdfUrl.isNullOrBlank() }
                            if (displayPdfName != null) {
                                SelectedPdfDraftCard(
                                    fileName = displayPdfName,
                                    accentColor = DiaryTeal,
                                    onClear = {
                                        selectedPdfUri = null
                                        existingPdfUrl = null
                                        existingPdfFileName = null
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = additionalNotes,
                        onValueChange = { additionalNotes = it },
                        label = { Text("Optional Additional Notes / Homework Instructions") },
                        minLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = teacherTextFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("diary_notes_input")
                    )

                    ExpiryDaysSelector(
                        selectedDays = expiryDays,
                        onDaysSelected = { expiryDays = it },
                        accentColor = DiaryTeal,
                        tagPrefix = "diary"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveDiaryWithMedia(
                                    existingId = editingId,
                                    className = selectedClass,
                                    title = title,
                                    diaryType = diaryType,
                                    content = content,
                                    existingImageUrl = existingImageUrl,
                                    selectedImageUri = selectedImageUri,
                                    existingPdfUrl = existingPdfUrl,
                                    existingPdfFileName = existingPdfFileName,
                                    selectedPdfUri = selectedPdfUri,
                                    contentResolver = context.contentResolver,
                                    additionalNotes = additionalNotes,
                                    date = date,
                                    expiryDays = expiryDays,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("publish_diary_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                            else Text(if (editingId == null) "Publish Diary" else "Update Diary")
                        }
                        if (editingId != null) {
                            OutlinedButton(
                                onClick = resetForm,
                                modifier = Modifier.heightIn(min = 50.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Published Diary — Class $selectedClass",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
        }

        when (val state = visibleDiaryState) {
            is UiState.Loading -> item { LoaderBox("Loading class diary...") }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.NotebookPen, "No diary uploaded yet for $selectedClass.") }
                } else {
                    items(state.data, key = { it.id }, contentType = { "diary" }) { entry ->
                        DiaryAdminCard(
                            entry = entry,
                            isPendingSync = entry.id in pendingDocumentIds,
                            onEdit = {
                                editingId = entry.id
                                diaryType = DiaryType.fromRaw(entry.diaryType)
                                title = entry.title
                                content = entry.content
                                additionalNotes = entry.additionalNotes
                                date = entry.date
                                expiryDays = ExpiryPolicy.clampExpiryDays(entry.expiryDays)
                                existingImageUrl = entry.imageUrl
                                selectedImageUri = null
                                existingPdfUrl = entry.pdfUrl
                                existingPdfFileName = entry.pdfFileName
                                selectedPdfUri = null
                            },
                            onDelete = { viewModel.deleteDiary(entry.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaryAdminCard(
    entry: DiaryEntry,
    isPendingSync: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(shape = RoundedCornerShape(8.dp), color = DiaryTealContainer) {
                        Text(
                            text = "${entry.className} • ${entry.date} • ${entry.diaryType}",
                            style = MaterialTheme.typography.labelMedium,
                            color = DiaryTeal,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                    if (isPendingSync) PendingSyncBadge()
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Pencil, contentDescription = "Edit diary", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Trash2, contentDescription = "Delete diary", tint = ErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
            ExpiryCountdownBadge(
                expiresAt = entry.expiresAt,
                expiryDays = entry.expiryDays
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(entry.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            if (entry.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(entry.content, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            if (!entry.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                val imageRequest = remember(entry.imageUrl, context) {
                    ImageRequest.Builder(context)
                        .data(entry.imageUrl)
                        .crossfade(false)
                        .precision(Precision.INEXACT)
                        .size(800, 480)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = entry.title,
                    modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = DiaryTeal, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                        }
                    },
                    error = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Preview unavailable",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                )
            }
            val pdfUrl = entry.pdfUrl
            if (!pdfUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                PdfAttachmentCard(
                    fileName = entry.pdfFileName ?: "${entry.title}.pdf",
                    subtitle = "Diary PDF attachment",
                    accentColor = DiaryTeal,
                    onOpenPdf = { PdfUriUtils.openPdfUrl(context, pdfUrl) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherScaffold(
    title: String,
    currentUser: FirebaseUser?,
    statusMessage: String?,
    isErrorStatus: Boolean,
    onDismissStatus: () -> Unit,
    onAuthChanged: () -> Unit,
    onBack: () -> Unit,
    needsCloudAuth: Boolean = false,
    uploadProgress: UploadProgressState? = null,
    isOnline: Boolean = true,
    hasPendingWrites: Boolean = false,
    isFromCache: Boolean = false,
    syncErrorMessage: String? = null,
    isRefreshing: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
    onRefresh: (() -> Unit)? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CardWhite
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("teacher_section_back_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.ArrowLeft,
                            contentDescription = "Back",
                            tint = CardWhite
                        )
                    }
                },
                actions = {
                    if (onRefresh != null) {
                        IconButton(
                            onClick = onRefresh,
                            enabled = !isRefreshing,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("teacher_section_refresh_button")
                        ) {
                            Icon(
                                imageVector = LucideIcons.RefreshCw,
                                contentDescription = "Refresh section",
                                tint = CardWhite
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = NavyPrimary,
                    titleContentColor = CardWhite
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = RoyalBlue,
                    trackColor = LightBlue
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.widthIn(max = 800.dp).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (!isOnline || hasPendingWrites || isFromCache) {
                    item(key = "connectivity_banner") {
                        ConnectivitySyncBanner(
                            isOnline = isOnline,
                            hasPendingWrites = hasPendingWrites,
                            isFromCache = isFromCache,
                            isTeacherMode = true
                        )
                    }
                }
                if (uploadProgress != null) {
                    item(key = "upload_progress_banner") {
                        UploadProgressBanner(uploadProgress = uploadProgress)
                    }
                }
                if (syncErrorMessage != null && syncErrorMessage != statusMessage) {
                    item(key = "sync_error_banner") {
                        StatusBanner(
                            message = syncErrorMessage,
                            isError = true,
                            onDismiss = onDismissStatus
                        )
                    }
                }
                if (statusMessage != null) {
                    item(key = "status_banner") {
                        StatusBanner(
                            message = statusMessage,
                            isError = isErrorStatus,
                            onDismiss = onDismissStatus,
                            showCloudVerifyAction = needsCloudAuth,
                            onCloudVerified = onAuthChanged
                        )
                    }
                }
                content()
                item(key = "developed_by_footer") {
                    DevelopedByFooter()
                }
            }
        }
    }
}

@Composable
fun LoaderBox(message: String = "Loading real-time academic records...") {
    SchoolLoadingState(message = message)
}
