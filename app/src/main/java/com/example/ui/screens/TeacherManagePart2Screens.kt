package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ResultPdfEntry
import com.example.model.ResultRecord
import com.example.model.SchoolSection
import com.example.model.StudentMarkDraft
import com.example.model.UiState
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.DatePickerOutlinedField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PdfAttachmentCard
import com.example.ui.components.PdfUriUtils
import com.example.ui.components.PendingSyncBadge
import com.example.ui.components.SchoolDateUtils
import com.example.ui.components.SelectedPdfDraftCard
import com.example.ui.components.rememberScrollSafeState
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ExamsIndigo
import com.example.ui.theme.ExamsIndigoContainer
import com.example.ui.theme.LightBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.ResultsViolet
import com.example.ui.theme.ResultsVioletContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import java.util.Locale
import java.util.UUID

@Composable
private fun academicFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = RoyalBlue,
    unfocusedBorderColor = BorderSlate
)

@Composable
fun ManageTestSchedulesScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.TEST_SCHEDULES)
    }

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.testSchedulesState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleState = rememberScrollSafeState(state, listState)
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
    var subjectName by remember { mutableStateOf("") }
    var testDate by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var syllabus by remember { mutableStateOf("") }

    val resetForm = {
        editingId = null
        subjectName = ""
        testDate = SchoolDateUtils.todayIso()
        syllabus = ""
    }

    TeacherScaffold(
        title = "Manage Test Schedules",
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
        onRefresh = { viewModel.openManageSection(SchoolSection.TEST_SCHEDULES) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "test_form") {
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
                        text = if (editingId == null) "Schedule a Test" else "Edit Test Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        accentColor = ExamsIndigo,
                        tagPrefix = "test_class"
                    )
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("1. Subject Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("test_subject_input")
                    )
                    DatePickerOutlinedField(
                        label = "2. Test Date (YYYY-MM-DD)",
                        dateValue = testDate,
                        onDateSelected = { testDate = it },
                        testTag = "test_date_input"
                    )
                    OutlinedTextField(
                        value = syllabus,
                        onValueChange = { syllabus = it },
                        label = { Text("3. Test Syllabus") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("test_syllabus_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveTestSchedule(
                                    existingId = editingId,
                                    className = selectedClass,
                                    subjectName = subjectName,
                                    testDate = testDate,
                                    syllabus = syllabus,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("publish_test_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                            else Text(if (editingId == null) "Publish Test Schedule" else "Update Test Schedule")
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

        item { Text("Scheduled Tests — Class $selectedClass", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }

        when (val s = visibleState) {
            is UiState.Loading -> item { LoaderBox("Loading test schedules...") }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.ClipboardList, "No test scheduled.") }
                } else {
                    items(s.data, key = { it.id }, contentType = { "test" }) { item ->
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
                                        Surface(shape = RoundedCornerShape(8.dp), color = ExamsIndigoContainer) {
                                            Text(
                                                text = "${item.subjectName} • ${item.testDate}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ExamsIndigo,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (item.id in pendingDocumentIds) PendingSyncBadge()
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            testDate = item.testDate
                                            syllabus = item.syllabus
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Pencil, contentDescription = "Edit test", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.deleteTestSchedule(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Trash2, contentDescription = "Delete test", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(item.syllabus, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ManageSyllabusScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.SYLLABUS)
    }

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.syllabusState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleState = rememberScrollSafeState(state, listState)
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
    var subjectName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }

    val resetForm = {
        editingId = null
        subjectName = ""
        title = ""
        content = ""
    }

    TeacherScaffold(
        title = "Manage Syllabus",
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
        onRefresh = { viewModel.openManageSection(SchoolSection.SYLLABUS) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "syllabus_form") {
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
                        text = if (editingId == null) "Publish Class Syllabus" else "Edit Syllabus",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        tagPrefix = "syllabus_class"
                    )
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("Subject Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_subject_input")
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Syllabus Title (e.g., First Term Syllabus)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_title_input")
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Syllabus Content") },
                        minLines = 4,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_content_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveSyllabus(
                                    existingId = editingId,
                                    className = selectedClass,
                                    subjectName = subjectName,
                                    title = title,
                                    content = content,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("publish_syllabus_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                            else Text(if (editingId == null) "Publish Syllabus" else "Update Syllabus")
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

        item { Text("Published Syllabus — Class $selectedClass", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }

        when (val s = visibleState) {
            is UiState.Loading -> item { LoaderBox("Loading syllabus...") }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.BookOpen, "No syllabus uploaded for $selectedClass.") }
                } else {
                    items(s.data, key = { it.id }, contentType = { "syllabus" }) { item ->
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
                                        Surface(shape = RoundedCornerShape(8.dp), color = LightBlue) {
                                            Text(
                                                text = item.subjectName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RoyalBlue,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (item.id in pendingDocumentIds) PendingSyncBadge()
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            title = item.title
                                            content = item.content
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Pencil, contentDescription = "Edit syllabus", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.deleteSyllabus(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Trash2, contentDescription = "Delete syllabus", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(item.content, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManageResultsScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.RESULTS)
    }

    val context = LocalContext.current
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.resultsState.collectAsStateWithLifecycle()
    val pdfsState by viewModel.resultPdfsState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleState = rememberScrollSafeState(state, listState)
    val visiblePdfsState = rememberScrollSafeState(pdfsState, listState)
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

    var isPdfMode by remember { mutableStateOf(false) }

    var subjectName by remember { mutableStateOf("") }
    var examName by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var maximumMarksText by remember { mutableStateOf("100") }
    var publishImmediately by remember { mutableStateOf(true) }
    val rows = remember { mutableStateListOf(StudentMarkDraft(UUID.randomUUID().toString())) }

    var editingPdfId by remember { mutableStateOf<String?>(null) }
    var pdfSubjectName by remember { mutableStateOf("All Subjects") }
    var pdfExamName by remember { mutableStateOf("") }
    var pdfExamDate by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var pdfPublishImmediately by remember { mutableStateOf(true) }
    var selectedResultPdfUri by remember { mutableStateOf<Uri?>(null) }
    var existingResultPdfUrl by remember { mutableStateOf<String?>(null) }
    var existingResultPdfName by remember { mutableStateOf<String?>(null) }

    val resultPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) selectedResultPdfUri = uri
        }
    )

    var editingRecord by remember { mutableStateOf<ResultRecord?>(null) }

    val resetBatchForm: () -> Unit = {
        subjectName = ""
        examName = ""
        examDate = SchoolDateUtils.todayIso()
        maximumMarksText = "100"
        publishImmediately = true
        rows.clear()
        rows.add(StudentMarkDraft(UUID.randomUUID().toString()))
    }

    val resetPdfForm: () -> Unit = {
        editingPdfId = null
        pdfSubjectName = "All Subjects"
        pdfExamName = ""
        pdfExamDate = SchoolDateUtils.todayIso()
        pdfPublishImmediately = true
        selectedResultPdfUri = null
        existingResultPdfUrl = null
        existingResultPdfName = null
    }

    TeacherScaffold(
        title = "Manage Results",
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
        onRefresh = { viewModel.openManageSection(SchoolSection.RESULTS) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "results_form") {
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
                        text = if (isPdfMode) {
                            if (editingPdfId == null) "Upload Result Sheet PDF" else "Edit Result Sheet PDF"
                        } else {
                            "Upload Subject Results"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = !isPdfMode,
                            onClick = { isPdfMode = false },
                            label = { Text("Subject Marks Rows") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ResultsViolet,
                                selectedLabelColor = CardWhite
                            )
                        )
                        FilterChip(
                            selected = isPdfMode,
                            onClick = { isPdfMode = true },
                            label = { Text("Result Sheet PDF") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ResultsViolet,
                                selectedLabelColor = CardWhite
                            ),
                            modifier = Modifier.testTag("results_pdf_mode_chip")
                        )
                    }

                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        accentColor = ResultsViolet,
                        tagPrefix = "results_class"
                    )

                    if (!isPdfMode) {
                        OutlinedTextField(
                            value = subjectName,
                            onValueChange = { subjectName = it },
                            label = { Text("2. Subject Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = academicFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("results_subject_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = examName,
                                onValueChange = { examName = it },
                                label = { Text("Exam Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = academicFieldColors(),
                                modifier = Modifier.weight(1f).testTag("results_exam_name_input")
                            )
                            OutlinedTextField(
                                value = maximumMarksText,
                                onValueChange = { maximumMarksText = it },
                                label = { Text("Max Marks") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = academicFieldColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.width(120.dp).testTag("results_max_marks_input")
                            )
                        }

                        DatePickerOutlinedField(
                            label = "Exam Date (YYYY-MM-DD)",
                            dateValue = examDate,
                            onDateSelected = { examDate = it },
                            testTag = "results_exam_date_input"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Publish to Student Panel", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    text = if (publishImmediately) "Visible to students right away" else "Saved as unpublished draft",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = publishImmediately,
                                onCheckedChange = { publishImmediately = it },
                                modifier = Modifier.testTag("results_publish_switch")
                            )
                        }

                        Text("Student Marks Rows", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        val maxMarksVal = maximumMarksText.toDoubleOrNull() ?: 0.0

                        rows.forEachIndexed { index, draft ->
                            val obtainedVal = draft.obtainedMarksText.toDoubleOrNull()
                            val pctPreview = if (obtainedVal != null && maxMarksVal > 0.0) {
                                String.format(Locale.US, "%.1f%%", (obtainedVal / maxMarksVal) * 100.0)
                            } else null

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = draft.studentName,
                                        onValueChange = { rows[index] = draft.copy(studentName = it) },
                                        label = { Text("Student Name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = academicFieldColors(),
                                        modifier = Modifier.weight(1.3f).testTag("result_student_name_$index")
                                    )
                                    OutlinedTextField(
                                        value = draft.obtainedMarksText,
                                        onValueChange = { rows[index] = draft.copy(obtainedMarksText = it) },
                                        label = { Text("Marks") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = academicFieldColors(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(0.8f).testTag("result_obtained_marks_$index")
                                    )
                                    if (rows.size > 1) {
                                        IconButton(
                                            onClick = { rows.removeAt(index) },
                                            modifier = Modifier.size(48.dp).testTag("remove_result_row_$index")
                                        ) {
                                            Icon(LucideIcons.X, contentDescription = "Remove student row", tint = ErrorRed)
                                        }
                                    }
                                }
                                if (pctPreview != null) {
                                    Text(
                                        text = "Calculated Percentage: $pctPreview",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ResultsViolet
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { rows.add(StudentMarkDraft(UUID.randomUUID().toString())) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("add_result_student_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoyalBlue),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBlue)
                        ) {
                            Icon(LucideIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add Another Student")
                        }

                        Button(
                            onClick = {
                                viewModel.publishResultsBatch(
                                    className = selectedClass,
                                    subjectName = subjectName,
                                    examName = examName,
                                    examDate = examDate,
                                    maximumMarks = maximumMarksText.toDoubleOrNull() ?: 0.0,
                                    published = publishImmediately,
                                    rows = rows.toList(),
                                    onSuccess = resetBatchForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("publish_results_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                            else Text(if (publishImmediately) "Publish Results" else "Save Unpublished Draft")
                        }
                    } else {
                        OutlinedTextField(
                            value = pdfExamName,
                            onValueChange = { pdfExamName = it },
                            label = { Text("2. Exam Name (e.g., Annual Term Gazette)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = academicFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("result_pdf_exam_input")
                        )

                        OutlinedTextField(
                            value = pdfSubjectName,
                            onValueChange = { pdfSubjectName = it },
                            label = { Text("Subject Name (or All Subjects)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = academicFieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("result_pdf_subject_input")
                        )

                        DatePickerOutlinedField(
                            label = "Exam Date (YYYY-MM-DD)",
                            dateValue = pdfExamDate,
                            onDateSelected = { pdfExamDate = it },
                            testTag = "result_pdf_date_input"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Publish to Student Panel", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Text(
                                    text = if (pdfPublishImmediately) "PDF visible to students right away" else "Saved as unpublished draft",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Switch(
                                checked = pdfPublishImmediately,
                                onCheckedChange = { pdfPublishImmediately = it },
                                modifier = Modifier.testTag("result_pdf_publish_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = { resultPdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("select_result_pdf_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ResultsViolet),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ResultsViolet)
                        ) {
                            Icon(LucideIcons.UploadCloud, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (selectedResultPdfUri != null || !existingResultPdfUrl.isNullOrBlank()) "Change Result PDF" else "Select Result Sheet PDF")
                        }

                        val displayPdfName = selectedResultPdfUri?.let { PdfUriUtils.resolveDisplayName(context.contentResolver, it) }
                            ?: existingResultPdfName?.takeIf { !existingResultPdfUrl.isNullOrBlank() }
                        if (displayPdfName != null) {
                            SelectedPdfDraftCard(
                                fileName = displayPdfName,
                                accentColor = ResultsViolet,
                                onClear = {
                                    selectedResultPdfUri = null
                                    existingResultPdfUrl = null
                                    existingResultPdfName = null
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    viewModel.saveResultPdf(
                                        existingId = editingPdfId,
                                        className = selectedClass,
                                        examName = pdfExamName,
                                        subjectName = pdfSubjectName,
                                        examDate = pdfExamDate,
                                        published = pdfPublishImmediately,
                                        existingPdfUrl = existingResultPdfUrl,
                                        existingPdfFileName = existingResultPdfName,
                                        selectedPdfUri = selectedResultPdfUri,
                                        contentResolver = context.contentResolver,
                                        onSuccess = resetPdfForm
                                    )
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("publish_result_pdf_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalBlue,
                                    contentColor = CardWhite
                                )
                            ) {
                                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                                else Text(
                                    when {
                                        editingPdfId != null -> "Update Result PDF"
                                        pdfPublishImmediately -> "Publish Result PDF"
                                        else -> "Save Draft PDF"
                                    }
                                )
                            }
                            if (editingPdfId != null) {
                                OutlinedButton(
                                    onClick = resetPdfForm,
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
        }

        when (val pdfState = visiblePdfsState) {
            is UiState.Error -> item { ErrorStateCard(pdfState.message) }
            is UiState.Success -> {
                if (pdfState.data.isNotEmpty()) {
                    item {
                        Text(
                            text = "Result Sheet PDFs — Class $selectedClass",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    items(pdfState.data, key = { "rpdf_${it.id}" }, contentType = { "result_pdf" }) { pdfItem ->
                        ResultPdfAdminCard(
                            item = pdfItem,
                            isPendingSync = pdfItem.id in pendingDocumentIds,
                            onEdit = {
                                isPdfMode = true
                                editingPdfId = pdfItem.id
                                pdfExamName = pdfItem.examName
                                pdfSubjectName = pdfItem.subjectName
                                pdfExamDate = pdfItem.examDate
                                pdfPublishImmediately = pdfItem.published
                                existingResultPdfUrl = pdfItem.pdfUrl
                                existingResultPdfName = pdfItem.pdfFileName
                                selectedResultPdfUri = null
                            },
                            onDelete = { viewModel.deleteResultPdf(pdfItem.id) }
                        )
                    }
                }
            }
            is UiState.Loading -> Unit
        }

        item { Text("Saved Subject Marks — Class $selectedClass", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }

        when (val s = visibleState) {
            is UiState.Loading -> item { LoaderBox("Loading class results...") }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                val hasPdfResults = (visiblePdfsState as? UiState.Success)?.data?.isNotEmpty() == true
                if (s.data.isEmpty() && !hasPdfResults) {
                    item { EmptyStateCard(LucideIcons.BarChart3, "No results or result PDFs uploaded for $selectedClass.") }
                } else if (s.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.BarChart3, "No individual marks rows yet (see Result PDFs above).") }
                } else {
                    items(s.data, key = { it.id }, contentType = { "result_record" }) { record ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            border = BorderStroke(1.dp, BorderSlate)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = record.studentName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (record.published) SuccessGreenContainer else WarningAmberContainer
                                        ) {
                                            Text(
                                                text = if (record.published) "Published" else "Draft",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (record.published) SuccessGreen else WarningAmber,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (record.id in pendingDocumentIds) PendingSyncBadge()
                                    }
                                    Text(
                                        text = "${record.subjectName} • ${record.examName} (${record.examDate})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ResultsVioletContainer,
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        Text(
                                            text = "${formatMarks(record.obtainedMarks)} / ${formatMarks(record.maximumMarks)} (${String.format(Locale.US, "%.1f", record.percentage)}%)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ResultsViolet,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = { editingRecord = record }, modifier = Modifier.size(48.dp)) {
                                    Icon(LucideIcons.Pencil, contentDescription = "Edit result", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { viewModel.deleteResultRecord(record.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(LucideIcons.Trash2, contentDescription = "Delete result", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingRecord?.let { rec ->
        EditResultDialog(
            record = rec,
            onDismiss = { editingRecord = null },
            onSave = { studentName, subject, exam, examDateVal, obtained, maximum, published ->
                viewModel.updateResultRecord(
                    resultId = rec.id,
                    className = rec.className,
                    subjectName = subject,
                    examName = exam,
                    examDate = examDateVal,
                    studentName = studentName,
                    obtainedMarks = obtained,
                    maximumMarks = maximum,
                    published = published,
                    onSuccess = { editingRecord = null }
                )
            }
        )
    }
}

@Composable
private fun EditResultDialog(
    record: ResultRecord,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double, Double, Boolean) -> Unit
) {
    var studentName by remember { mutableStateOf(record.studentName) }
    var subjectName by remember { mutableStateOf(record.subjectName) }
    var examName by remember { mutableStateOf(record.examName) }
    var examDate by remember { mutableStateOf(record.examDate) }
    var obtainedText by remember { mutableStateOf(formatMarks(record.obtainedMarks)) }
    var maximumText by remember { mutableStateOf(formatMarks(record.maximumMarks)) }
    var published by remember { mutableStateOf(record.published) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardWhite,
        shape = RoundedCornerShape(16.dp),
        title = { Text("Edit Result (${record.className})", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = studentName, onValueChange = { studentName = it }, label = { Text("Student Name") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = subjectName, onValueChange = { subjectName = it }, label = { Text("Subject") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("Exam") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("Exam Date") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = obtainedText,
                        onValueChange = { obtainedText = it },
                        label = { Text("Obtained") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maximumText,
                        onValueChange = { maximumText = it },
                        label = { Text("Max") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Published to Students", color = TextPrimary)
                    Switch(checked = published, onCheckedChange = { published = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        studentName,
                        subjectName,
                        examName,
                        examDate,
                        obtainedText.toDoubleOrNull() ?: 0.0,
                        maximumText.toDoubleOrNull() ?: 0.0,
                        published
                    )
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue, contentColor = CardWhite)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}

@Composable
private fun ResultPdfAdminCard(
    item: ResultPdfEntry,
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
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (item.published) SuccessGreenContainer else WarningAmberContainer
                    ) {
                        Text(
                            text = if (item.published) "Published" else "Draft",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (item.published) SuccessGreen else WarningAmber,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = ResultsVioletContainer) {
                        Text(
                            text = "${item.subjectName} • ${item.examDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ResultsViolet,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (isPendingSync) PendingSyncBadge()
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Pencil, contentDescription = "Edit result PDF", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(LucideIcons.Trash2, contentDescription = "Delete result PDF", tint = ErrorRed, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Text(item.examName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            PdfAttachmentCard(
                fileName = item.pdfFileName,
                subtitle = "Result sheet PDF (${item.className})",
                accentColor = ResultsViolet,
                onOpenPdf = { PdfUriUtils.openPdfUrl(context, item.pdfUrl) }
            )
        }
    }
}

@Composable
fun ManageNotesScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        viewModel.openManageSection(SchoolSection.NOTES)
    }

    val context = LocalContext.current
    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.notesState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val visibleState = rememberScrollSafeState(state, listState)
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
    var subjectName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var selectedPdfUri by remember { mutableStateOf<Uri?>(null) }
    var existingPdfUrl by remember { mutableStateOf<String?>(null) }
    var existingPdfFileName by remember { mutableStateOf<String?>(null) }
    var clearExistingPdf by remember { mutableStateOf(false) }

    val notePdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                selectedPdfUri = uri
                clearExistingPdf = false
            }
        }
    )

    val resetForm = {
        editingId = null
        subjectName = ""
        title = ""
        content = ""
        date = SchoolDateUtils.todayIso()
        selectedPdfUri = null
        existingPdfUrl = null
        existingPdfFileName = null
        clearExistingPdf = false
    }

    TeacherScaffold(
        title = "Manage Notes",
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
        onRefresh = { viewModel.openManageSection(SchoolSection.NOTES) },
        onDismissStatus = viewModel::clearStatus,
        onAuthChanged = { viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser) },
        onBack = {
            viewModel.clearStatus()
            onBack()
        }
    ) {
        item(key = "notes_form") {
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
                        text = if (editingId == null) "Upload Study Notes" else "Edit Notes",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        accentColor = NavyPrimary,
                        tagPrefix = "notes_class"
                    )
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("Subject Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("notes_subject_input")
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Note Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("notes_title_input")
                    )
                    DatePickerOutlinedField(
                        label = "Upload Date (YYYY-MM-DD)",
                        dateValue = date,
                        onDateSelected = { date = it },
                        testTag = "notes_date_input"
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Note Content (optional if PDF attached)") },
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp),
                        colors = academicFieldColors(),
                        modifier = Modifier.fillMaxWidth().testTag("notes_content_input")
                    )

                    OutlinedButton(
                        onClick = { notePdfPickerLauncher.launch(arrayOf("application/pdf")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("select_notes_pdf_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NavyPrimary),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = NavyPrimary)
                    ) {
                        Icon(LucideIcons.UploadCloud, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (selectedPdfUri != null || (!clearExistingPdf && !existingPdfUrl.isNullOrBlank())) {
                                "Change Attached PDF"
                            } else {
                                "Attach PDF Document (Optional)"
                            }
                        )
                    }

                    val displayPdfName = selectedPdfUri?.let { PdfUriUtils.resolveDisplayName(context.contentResolver, it) }
                        ?: if (!clearExistingPdf && !existingPdfUrl.isNullOrBlank()) {
                            existingPdfFileName ?: "notes.pdf"
                        } else null

                    if (displayPdfName != null) {
                        SelectedPdfDraftCard(
                            fileName = displayPdfName,
                            accentColor = NavyPrimary,
                            onClear = {
                                selectedPdfUri = null
                                existingPdfUrl = null
                                existingPdfFileName = null
                                clearExistingPdf = true
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveNote(
                                    existingId = editingId,
                                    className = selectedClass,
                                    subjectName = subjectName,
                                    title = title,
                                    content = content,
                                    existingPdfUrl = existingPdfUrl,
                                    existingPdfFileName = existingPdfFileName,
                                    selectedPdfUri = selectedPdfUri,
                                    clearExistingPdf = clearExistingPdf,
                                    contentResolver = context.contentResolver,
                                    date = date,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("publish_notes_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = CardWhite
                            )
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                            else Text(if (editingId == null) "Publish Notes" else "Update Notes")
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

        item { Text("Published Notes — Class $selectedClass", style = MaterialTheme.typography.titleMedium, color = TextPrimary) }

        when (val s = visibleState) {
            is UiState.Loading -> item { LoaderBox("Loading study notes...") }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(LucideIcons.FileText, "No notes uploaded for $selectedClass.") }
                } else {
                    items(s.data, key = { it.id }, contentType = { "note" }) { item ->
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
                                        Surface(shape = RoundedCornerShape(8.dp), color = LightBlue) {
                                            Text(
                                                text = "${item.subjectName} • ${item.date}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = NavyPrimary,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                        if (item.id in pendingDocumentIds) PendingSyncBadge()
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            title = item.title
                                            content = item.content
                                            date = item.date
                                            existingPdfUrl = item.pdfUrl
                                            existingPdfFileName = item.pdfFileName
                                            selectedPdfUri = null
                                            clearExistingPdf = false
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Pencil, contentDescription = "Edit note", tint = RoyalBlue, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { viewModel.deleteNote(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(LucideIcons.Trash2, contentDescription = "Delete note", tint = ErrorRed, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                if (item.content.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(item.content, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                }
                                val notePdfUrl = item.pdfUrl
                                if (!notePdfUrl.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    PdfAttachmentCard(
                                        fileName = item.pdfFileName ?: "${item.title}.pdf",
                                        subtitle = "Notes PDF attachment",
                                        accentColor = NavyPrimary,
                                        onOpenPdf = { PdfUriUtils.openPdfUrl(context, notePdfUrl) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
