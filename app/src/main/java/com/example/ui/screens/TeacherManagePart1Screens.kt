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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.example.model.Announcement
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.SchoolClasses
import com.example.model.UiState
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.DatePickerOutlinedField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PendingSyncBadge
import com.example.ui.components.SchoolDateUtils
import com.example.ui.components.StatusBanner
import com.example.ui.components.TeacherGoogleAuthBanner
import com.example.ui.theme.ErrorRed
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.auth.FirebaseUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageAnnouncementsScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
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
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = viewModel::notifyAuthChanged,
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "announcement_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Publish New Announcement" else "Edit Announcement",
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Announcement Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("announcement_title_input")
                    )
                    OutlinedTextField(
                        value = message,
                        onValueChange = { message = it },
                        label = { Text("Announcement Message") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("announcement_message_input")
                    )
                    Text("Target Class", style = MaterialTheme.typography.titleSmall)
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
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (notifyStudents) {
                                    "Students subscribed to $targetClass will receive a push notification when published."
                                } else {
                                    "Announcement will post silently without a push alert."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("publish_announcement_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (editingId == null) "Publish Announcement" else "Update Announcement")
                        }
                        if (editingId != null) {
                            OutlinedButton(
                                onClick = resetForm,
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(10.dp)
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
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (val state = announcementsState) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        EmptyStateCard(Icons.Default.Campaign, "No announcement available.")
                    }
                } else {
                    items(state.data, key = { it.id }) { item ->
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
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "${item.targetClass} • ${item.date}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (isPendingSync) {
                        PendingSyncBadge()
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit announcement", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete announcement", tint = ErrorRed)
                    }
                }
            }
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(item.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val pendingDocumentIds by viewModel.pendingDocumentIds.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()

    var editingId by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    val absentStudentInputs = remember { mutableStateListOf("") }

    // Automatically prefill existing attendance when teacher selects a class or previous date
    LaunchedEffect(selectedClass, date, attendanceState) {
        val list = (attendanceState as? UiState.Success)?.data ?: return@LaunchedEffect
        val match = list.firstOrNull { it.date == date && it.className == selectedClass }
        if (match != null && editingId != match.id) {
            editingId = match.id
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
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = viewModel::notifyAuthChanged,
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "attendance_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Upload Class Attendance" else "Edit Attendance ($selectedClass • $date)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = {
                            editingId = null
                            absentStudentInputs.clear()
                            absentStudentInputs.add("")
                            viewModel.selectClass(it)
                        },
                        tagPrefix = "attendance_class"
                    )
                    DatePickerOutlinedField(
                        label = "2. Attendance Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { newDate ->
                            editingId = null
                            date = newDate
                        },
                        testTag = "attendance_date_input"
                    )
                    Text(
                        text = "3. Absent Student Names (one student per box; leave empty if all present)",
                        style = MaterialTheme.typography.titleSmall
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
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove student box",
                                        tint = ErrorRed
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { absentStudentInputs.add("") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_another_student_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Add Another Student")
                    }

                    Button(
                        onClick = {
                            viewModel.publishAttendance(
                                existingId = editingId,
                                className = selectedClass,
                                date = date,
                                absentStudents = absentStudentInputs.toList()
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("publish_attendance_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                        else Text(if (editingId == null) "Publish Attendance" else "Update Attendance")
                    }
                }
            }
        }

        item {
            Text(
                text = "Saved Attendance — Class $selectedClass",
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (val state = attendanceState) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.HowToReg, "Attendance not uploaded yet.") }
                } else {
                    items(state.data, key = { it.id }) { record ->
                        AttendanceAdminCard(
                            record = record,
                            isPendingSync = record.id in pendingDocumentIds,
                            onEdit = {
                                editingId = record.id
                                date = record.date
                                absentStudentInputs.clear()
                                if (record.absentStudents.isEmpty()) absentStudentInputs.add("")
                                else absentStudentInputs.addAll(record.absentStudents)
                            },
                            onDelete = {
                                if (editingId == record.id) editingId = null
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
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                    Text(
                        text = "${record.className} • ${record.date}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isPendingSync) {
                        PendingSyncBadge()
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit attendance", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete attendance", tint = ErrorRed)
                    }
                }
            }
            Text(
                text = if (record.absentStudents.isEmpty()) "All students present"
                else "Absent (${record.absentStudents.size}): ${record.absentStudents.joinToString(", ")}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageDiaryScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val diaryState by viewModel.diaryState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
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
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var existingImageUrl by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) selectedImageUri = uri
        }
    )

    val resetForm = {
        editingId = null
        title = ""
        content = ""
        additionalNotes = ""
        date = SchoolDateUtils.todayIso()
        selectedImageUri = null
        existingImageUrl = null
    }

    TeacherScaffold(
        title = "Manage Diary",
        currentUser = currentUser,
        statusMessage = statusMessage,
        isErrorStatus = isErrorStatus,
        isOnline = isOnline,
        hasPendingWrites = hasPendingWrites,
        isFromCache = isFromCache,
        syncErrorMessage = syncErrorMessage,
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = viewModel::notifyAuthChanged,
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "diary_form") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (editingId == null) "Upload Class Diary" else "Edit Diary Entry",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        tagPrefix = "diary_class"
                    )

                    Text("2. Diary Format", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = diaryType == DiaryType.TEXT,
                            onClick = { diaryType = DiaryType.TEXT },
                            label = { Text("Option A: Text Diary") },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        FilterChip(
                            selected = diaryType == DiaryType.IMAGE,
                            onClick = { diaryType = DiaryType.IMAGE },
                            label = { Text("Option B: Image Diary") },
                            shape = RoundedCornerShape(8.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }

                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Diary Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("diary_title_input")
                    )

                    DatePickerOutlinedField(
                        label = "Diary Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { date = it },
                        testTag = "diary_date_input"
                    )

                    if (diaryType == DiaryType.TEXT) {
                        OutlinedTextField(
                            value = content,
                            onValueChange = { content = it },
                            label = { Text("Diary Content") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth().testTag("diary_content_input")
                        )
                    } else {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("select_diary_image_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null)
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
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }

                    OutlinedTextField(
                        value = additionalNotes,
                        onValueChange = { additionalNotes = it },
                        label = { Text("Optional Additional Notes / Homework Instructions") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("diary_notes_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveTextOrExistingImageDiary(
                                    existingId = editingId,
                                    className = selectedClass,
                                    title = title,
                                    diaryType = diaryType,
                                    content = content,
                                    existingImageUrl = existingImageUrl,
                                    selectedImageUri = selectedImageUri,
                                    contentResolver = context.contentResolver,
                                    additionalNotes = additionalNotes,
                                    date = date,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("publish_diary_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (editingId == null) "Publish Diary" else "Update Diary")
                        }
                        if (editingId != null) {
                            OutlinedButton(
                                onClick = resetForm,
                                modifier = Modifier.heightIn(min = 48.dp),
                                shape = RoundedCornerShape(10.dp)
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
                style = MaterialTheme.typography.titleMedium
            )
        }

        when (val state = diaryState) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.EditNote, "No diary uploaded yet for $selectedClass.") }
                } else {
                    items(state.data, key = { it.id }) { entry ->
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
                                existingImageUrl = entry.imageUrl
                                selectedImageUri = null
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                    Text(
                        text = "${entry.className} • ${entry.date} • ${entry.diaryType}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isPendingSync) {
                        PendingSyncBadge()
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit diary", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete diary", tint = ErrorRed)
                    }
                }
            }
            Text(entry.title, style = MaterialTheme.typography.titleMedium)
            if (entry.content.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(entry.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!entry.imageUrl.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = entry.imageUrl,
                    contentDescription = entry.title,
                    modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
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
    isOnline: Boolean = true,
    hasPendingWrites: Boolean = false,
    isFromCache: Boolean = false,
    syncErrorMessage: String? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("teacher_section_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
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
                if (syncErrorMessage != null && syncErrorMessage != statusMessage) {
                    item(key = "sync_error_banner") {
                        StatusBanner(
                            message = syncErrorMessage,
                            isError = true,
                            onDismiss = onDismissStatus
                        )
                    }
                }
                if (currentUser == null) {
                    item(key = "auth_prompt") {
                        TeacherGoogleAuthBanner(
                            currentUser = null,
                            onAuthChanged = onAuthChanged
                        )
                    }
                }
                if (statusMessage != null) {
                    item(key = "status_banner") {
                        StatusBanner(
                            message = statusMessage,
                            isError = isErrorStatus,
                            onDismiss = onDismissStatus
                        )
                    }
                }
                content()
            }
        }
    }
}

@Composable
fun LoaderBox() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}
