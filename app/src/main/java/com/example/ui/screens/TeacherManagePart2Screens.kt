package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.ResultRecord
import com.example.model.StudentMarkDraft
import com.example.model.UiState
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.DatePickerOutlinedField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.PendingSyncBadge
import com.example.ui.components.SchoolDateUtils
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberContainer
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.auth.FirebaseUser
import java.util.Locale
import java.util.UUID

@Composable
fun ManageTestSchedulesScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.testSchedulesState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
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
        item(key = "test_form") {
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
                        text = if (editingId == null) "Schedule a Test" else "Edit Test Schedule",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        tagPrefix = "test_class"
                    )
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("1. Subject Name") },
                        singleLine = true,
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("publish_test_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (editingId == null) "Publish Test Schedule" else "Update Test Schedule")
                        }
                        if (editingId != null) {
                            OutlinedButton(onClick = resetForm, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        item { Text("Scheduled Tests — Class $selectedClass", style = MaterialTheme.typography.titleMedium) }

        when (val s = state) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.EventNote, "No test scheduled.") }
                } else {
                    items(s.data, key = { it.id }) { item ->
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
                                            text = "${item.subjectName} • ${item.testDate}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (item.id in pendingDocumentIds) {
                                            PendingSyncBadge()
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            testDate = item.testDate
                                            syllabus = item.syllabus
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit test", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { viewModel.deleteTestSchedule(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete test", tint = ErrorRed)
                                        }
                                    }
                                }
                                Text(item.syllabus, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.syllabusState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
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
        item(key = "syllabus_form") {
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
                        text = if (editingId == null) "Publish Class Syllabus" else "Edit Syllabus",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall)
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
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_subject_input")
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Syllabus Title (e.g., First Term Syllabus)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("syllabus_title_input")
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Syllabus Content") },
                        minLines = 4,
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
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("publish_syllabus_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (editingId == null) "Publish Syllabus" else "Update Syllabus")
                        }
                        if (editingId != null) {
                            OutlinedButton(onClick = resetForm, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        item { Text("Published Syllabus — Class $selectedClass", style = MaterialTheme.typography.titleMedium) }

        when (val s = state) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(Icons.AutoMirrored.Filled.MenuBook, "No syllabus uploaded for $selectedClass.") }
                } else {
                    items(s.data, key = { it.id }) { item ->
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
                                            text = item.subjectName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (item.id in pendingDocumentIds) {
                                            PendingSyncBadge()
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            title = item.title
                                            content = item.content
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit syllabus", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { viewModel.deleteSyllabus(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete syllabus", tint = ErrorRed)
                                        }
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(item.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ManageResultsScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.resultsState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val pendingDocumentIds by viewModel.pendingDocumentIds.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()

    var subjectName by remember { mutableStateOf("") }
    var examName by remember { mutableStateOf("") }
    var examDate by remember { mutableStateOf(SchoolDateUtils.todayIso()) }
    var maximumMarksText by remember { mutableStateOf("100") }
    var publishImmediately by remember { mutableStateOf(true) }
    val rows = remember { mutableStateListOf(StudentMarkDraft(UUID.randomUUID().toString())) }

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

    TeacherScaffold(
        title = "Manage Results",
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
        item(key = "results_form") {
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
                    Text("Upload Subject Results", style = MaterialTheme.typography.titleMedium)
                    Text("1. Select Class", style = MaterialTheme.typography.titleSmall)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        tagPrefix = "results_class"
                    )

                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("2. Subject Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("results_subject_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = examName,
                            onValueChange = { examName = it },
                            label = { Text("Exam Name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("results_exam_name_input")
                        )
                        OutlinedTextField(
                            value = maximumMarksText,
                            onValueChange = { maximumMarksText = it },
                            label = { Text("Max Marks") },
                            singleLine = true,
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
                            Text("Publish to Student Panel", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (publishImmediately) "Visible to students right away" else "Saved as unpublished draft",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = publishImmediately,
                            onCheckedChange = { publishImmediately = it },
                            modifier = Modifier.testTag("results_publish_switch")
                        )
                    }

                    Text("Student Marks Rows", style = MaterialTheme.typography.titleSmall)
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
                                    modifier = Modifier.weight(1.3f).testTag("result_student_name_$index")
                                )
                                OutlinedTextField(
                                    value = draft.obtainedMarksText,
                                    onValueChange = { rows[index] = draft.copy(obtainedMarksText = it) },
                                    label = { Text("Marks") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.8f).testTag("result_obtained_marks_$index")
                                )
                                if (rows.size > 1) {
                                    IconButton(
                                        onClick = { rows.removeAt(index) },
                                        modifier = Modifier.size(48.dp).testTag("remove_result_row_$index")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove student row", tint = ErrorRed)
                                    }
                                }
                            }
                            if (pctPreview != null) {
                                Text(
                                    text = "Calculated Percentage: $pctPreview",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { rows.add(StudentMarkDraft(UUID.randomUUID().toString())) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("add_result_student_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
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
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("publish_results_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                        else Text(if (publishImmediately) "Publish Results" else "Save Unpublished Draft")
                    }
                }
            }
        }

        item { Text("Saved Results — Class $selectedClass", style = MaterialTheme.typography.titleMedium) }

        when (val s = state) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.Assessment, "No results uploaded for $selectedClass.") }
                } else {
                    items(s.data, key = { it.id }) { record ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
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
                                            fontWeight = FontWeight.SemiBold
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
                                        if (record.id in pendingDocumentIds) {
                                            PendingSyncBadge()
                                        }
                                    }
                                    Text(
                                        text = "${record.subjectName} • ${record.examName} (${record.examDate})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${formatMarks(record.obtainedMarks)} / ${formatMarks(record.maximumMarks)} (${String.format(Locale.US, "%.1f", record.percentage)}%)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { editingRecord = record }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit result", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { viewModel.deleteResultRecord(record.id) }, modifier = Modifier.size(48.dp)) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete result", tint = ErrorRed)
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
        title = { Text("Edit Result (${record.className})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = studentName, onValueChange = { studentName = it }, label = { Text("Student Name") }, singleLine = true)
                OutlinedTextField(value = subjectName, onValueChange = { subjectName = it }, label = { Text("Subject") }, singleLine = true)
                OutlinedTextField(value = examName, onValueChange = { examName = it }, label = { Text("Exam") }, singleLine = true)
                OutlinedTextField(value = examDate, onValueChange = { examDate = it }, label = { Text("Exam Date") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = obtainedText,
                        onValueChange = { obtainedText = it },
                        label = { Text("Obtained") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maximumText,
                        onValueChange = { maximumText = it },
                        label = { Text("Max") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Published to Students")
                    Switch(checked = published, onCheckedChange = { published = it })
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    studentName,
                    subjectName,
                    examName,
                    examDate,
                    obtainedText.toDoubleOrNull() ?: 0.0,
                    maximumText.toDoubleOrNull() ?: 0.0,
                    published
                )
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ManageNotesScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val state by viewModel.notesState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isErrorStatus by viewModel.isErrorStatus.collectAsStateWithLifecycle()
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

    val resetForm = {
        editingId = null
        subjectName = ""
        title = ""
        content = ""
        date = SchoolDateUtils.todayIso()
    }

    TeacherScaffold(
        title = "Manage Notes",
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
        item(key = "notes_form") {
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
                        text = if (editingId == null) "Upload Study Notes" else "Edit Notes",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Select Class", style = MaterialTheme.typography.titleSmall)
                    ClassSelectorGrid(
                        selectedClass = selectedClass,
                        onClassSelected = viewModel::selectClass,
                        tagPrefix = "notes_class"
                    )
                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it },
                        label = { Text("Subject Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("notes_subject_input")
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Note Title") },
                        singleLine = true,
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
                        label = { Text("Note Content") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("notes_content_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.saveNote(
                                    existingId = editingId,
                                    className = selectedClass,
                                    subjectName = subjectName,
                                    title = title,
                                    content = content,
                                    date = date,
                                    onSuccess = resetForm
                                )
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("publish_notes_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                            else Text(if (editingId == null) "Publish Notes" else "Update Notes")
                        }
                        if (editingId != null) {
                            OutlinedButton(onClick = resetForm, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Cancel")
                            }
                        }
                    }
                }
            }
        }

        item { Text("Published Notes — Class $selectedClass", style = MaterialTheme.typography.titleMedium) }

        when (val s = state) {
            is UiState.Loading -> item { LoaderBox() }
            is UiState.Error -> item { ErrorStateCard(s.message) }
            is UiState.Success -> {
                if (s.data.isEmpty()) {
                    item { EmptyStateCard(Icons.Default.Description, "No notes uploaded for $selectedClass.") }
                } else {
                    items(s.data, key = { it.id }) { item ->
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
                                            text = "${item.subjectName} • ${item.date}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (item.id in pendingDocumentIds) {
                                            PendingSyncBadge()
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingId = item.id
                                            subjectName = item.subjectName
                                            title = item.title
                                            content = item.content
                                            date = item.date
                                        }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit note", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(onClick = { viewModel.deleteNote(item.id) }, modifier = Modifier.size(48.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = ErrorRed)
                                        }
                                    }
                                }
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(item.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
