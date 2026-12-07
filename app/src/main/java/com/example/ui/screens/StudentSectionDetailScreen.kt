package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.model.AttendanceRecord
import com.example.model.DiaryEntry
import com.example.model.DiaryType
import com.example.model.NoteEntry
import com.example.model.ResultPdfEntry
import com.example.model.ResultRecord
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.SyllabusEntry
import com.example.model.TestSchedule
import com.example.model.UiState
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.DevelopedByFooter
import com.example.ui.components.DiaryDownloadUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.ExpiryCountdownBadge
import com.example.ui.components.FullscreenImageDialog
import com.example.ui.components.NoteDownloadUtils
import com.example.ui.components.PdfAttachmentCard
import com.example.ui.components.PdfUriUtils
import com.example.ui.components.SchoolDateUtils
import com.example.ui.components.SchoolLoadingState
import com.example.ui.components.rememberScrollSafeState
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.DiaryTeal
import com.example.ui.theme.DiaryTealContainer
import com.example.ui.theme.ExamsIndigo
import com.example.ui.theme.ExamsIndigoContainer
import com.example.ui.theme.LightBlue
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.ResultsViolet
import com.example.ui.theme.ResultsVioletContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SoftSurfaceTint
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudentViewModel
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentSectionDetailScreen(
    section: SchoolSection,
    initialClass: String,
    viewModel: StudentViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(section, initialClass) {
        viewModel.openSection(section, initialClass)
    }

    val selectedClass by viewModel.selectedClass.collectAsStateWithLifecycle()
    val markedClasses by viewModel.markedClasses.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isRefreshingSection by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val attendanceState by viewModel.attendanceState.collectAsStateWithLifecycle()
    val diaryState by viewModel.diaryState.collectAsStateWithLifecycle()
    val testSchedulesState by viewModel.testSchedulesState.collectAsStateWithLifecycle()
    val syllabusState by viewModel.syllabusState.collectAsStateWithLifecycle()
    val resultsState by viewModel.resultsState.collectAsStateWithLifecycle()
    val resultPdfsState by viewModel.resultPdfsState.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fullscreenDiary by remember { mutableStateOf<DiaryEntry?>(null) }
    val isCurrentClassMarked = selectedClass in markedClasses

    val accentColor: Color = when (section) {
        SchoolSection.ATTENDANCE -> SuccessGreen
        SchoolSection.DIARY -> DiaryTeal
        SchoolSection.TEST_SCHEDULES -> ExamsIndigo
        SchoolSection.RESULTS -> ResultsViolet
        SchoolSection.SYLLABUS, SchoolSection.ANNOUNCEMENTS -> RoyalBlue
        SchoolSection.NOTES -> NavyPrimary
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = section.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CardWhite
                        )
                        Text(
                            text = "Class: $selectedClass" + if (isCurrentClassMarked) " • Marked" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = LightBlue.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.ArrowLeft,
                            contentDescription = "Back",
                            tint = CardWhite
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.openSection(section, selectedClass) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("detail_refresh_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.RefreshCw,
                            contentDescription = "Refresh ${section.title}",
                            tint = CardWhite
                        )
                    }
                    IconButton(
                        onClick = { viewModel.toggleMarkedClass(selectedClass) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("detail_mark_class_button")
                    ) {
                        Icon(
                            imageVector = if (isCurrentClassMarked) LucideIcons.BookmarkCheck else LucideIcons.Bookmark,
                            contentDescription = if (isCurrentClassMarked) "Unmark $selectedClass" else "Mark $selectedClass",
                            tint = if (isCurrentClassMarked) Color(0xFF93C5FD) else CardWhite
                        )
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
            if (isRefreshingSection) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = accentColor,
                    trackColor = LightBlue
                )
            }

            Surface(
                color = CardWhite,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                val chipRowState = rememberLazyListState()
                LaunchedEffect(selectedClass) {
                    val idx = SchoolClasses.classes.indexOf(selectedClass)
                    if (idx >= 0) {
                        chipRowState.animateScrollToItem(idx)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    LazyRow(
                        state = chipRowState,
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SchoolClasses.classes, key = { it }, contentType = { "class_chip" }) { cls ->
                            val isSelected = cls == selectedClass
                            val isMarked = cls in markedClasses
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.openSection(section, cls) },
                                leadingIcon = if (isMarked) {
                                    {
                                        Icon(
                                            imageVector = LucideIcons.BookmarkCheck,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(cls) },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accentColor,
                                    selectedLabelColor = CardWhite,
                                    selectedLeadingIconColor = CardWhite
                                )
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BorderSlate)

            if (!isOnline || hasPendingWrites || isFromCache) {
                ConnectivitySyncBanner(
                    isOnline = isOnline,
                    hasPendingWrites = hasPendingWrites,
                    isFromCache = isFromCache,
                    isTeacherMode = false,
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (section) {
                    SchoolSection.ATTENDANCE -> StudentAttendanceContent(selectedClass, attendanceState)
                    SchoolSection.DIARY -> StudentDiaryContent(selectedClass, diaryState) { clickedEntry ->
                        fullscreenDiary = clickedEntry
                    }
                    SchoolSection.TEST_SCHEDULES -> StudentTestSchedulesContent(selectedClass, testSchedulesState)
                    SchoolSection.SYLLABUS -> StudentSyllabusContent(selectedClass, syllabusState)
                    SchoolSection.RESULTS -> StudentResultsContent(selectedClass, resultsState, resultPdfsState)
                    SchoolSection.NOTES -> StudentNotesContent(selectedClass, notesState)
                    SchoolSection.ANNOUNCEMENTS -> Unit
                }
            }

            DevelopedByFooter(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .padding(bottom = 4.dp)
            )
        }
    }

    fullscreenDiary?.let { entry ->
        val imgUrl = entry.imageUrl
        if (!imgUrl.isNullOrBlank()) {
            LaunchedEffect(entry.id, imgUrl) {
                if (DiaryDownloadUtils.hasGalleryWriteAccess(context) &&
                    !DiaryDownloadUtils.isAlreadyAutoSaved(context, entry)
                ) {
                    DiaryDownloadUtils.saveDiaryToGallery(context, entry).onSuccess {
                        Toast.makeText(
                            context,
                            "Diary saved to Gallery (Pictures/Saqib School Diary)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            FullscreenImageDialog(
                imageUrl = imgUrl,
                title = entry.title,
                onDismiss = { fullscreenDiary = null },
                onDownloadClick = {
                    scope.launch {
                        Toast.makeText(context, "Saving diary to Gallery...", Toast.LENGTH_SHORT).show()
                        DiaryDownloadUtils.saveDiaryToGallery(context, entry)
                            .onSuccess {
                                Toast.makeText(
                                    context,
                                    "Saved to Gallery (Pictures/Saqib School Diary)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .onFailure { err ->
                                Toast.makeText(
                                    context,
                                    err.localizedMessage ?: "Unable to save image to Gallery.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                }
            )
        }
    }
}

@Composable
private fun <T> ScrollSafeSectionBody(
    state: UiState<List<T>>,
    listState: LazyListState,
    resetKey: Any? = Unit,
    loadingMessage: String,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyMessage: String,
    content: @Composable (List<T>, LazyListState) -> Unit
) {
    val stableState = rememberScrollSafeState(state, listState, resetKey = resetKey)

    when (stableState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                SchoolLoadingState(message = loadingMessage)
            }
        }
        is UiState.Error -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                ErrorStateCard(stableState.message)
            }
        }
        is UiState.Success -> {
            if (stableState.data.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    EmptyStateCard(icon = emptyIcon, message = emptyMessage)
                }
            } else {
                content(stableState.data, listState)
            }
        }
    }
}

@Composable
private fun StudentAttendanceContent(
    className: String,
    state: UiState<List<AttendanceRecord>>
) {
    val listState = rememberLazyListState()
    ScrollSafeSectionBody(
        state = state,
        listState = listState,
        resetKey = className,
        loadingMessage = "Loading Class $className attendance...",
        emptyIcon = LucideIcons.UserCheck,
        emptyMessage = stringResource(id = R.string.attendance_not_uploaded)
    ) { records, activeListState ->
        LazyColumn(
            state = activeListState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(records, key = { it.id }, contentType = { "attendance" }) { record ->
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
                            Text(
                                text = "Class $className",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SuccessGreenContainer
                            ) {
                                Text(
                                    text = record.date,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpiryCountdownBadge(
                            expiresAt = record.expiresAt,
                            expiryDays = record.expiryDays
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Absent Students (${record.absentStudents.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (record.absentStudents.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SuccessGreenContainer
                            ) {
                                Text(
                                    text = "All students present on this date.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SuccessGreen,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                record.absentStudents.forEachIndexed { index, studentName ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = SoftSurfaceTint
                                    ) {
                                        Text(
                                            text = "${index + 1}. $studentName",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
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
}

@Composable
private fun StudentDiaryContent(
    className: String,
    state: UiState<List<DiaryEntry>>,
    onImageClick: (DiaryEntry) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var savingEntryId by remember { mutableStateOf<String?>(null) }
    var pendingSaveEntry by remember { mutableStateOf<DiaryEntry?>(null) }
    var pendingAutoSaveList by remember { mutableStateOf<List<DiaryEntry>?>(null) }
    var askedLegacyStoragePermission by rememberSaveable { mutableStateOf(false) }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            val manualEntry = pendingSaveEntry
            val autoList = pendingAutoSaveList
            pendingSaveEntry = null
            pendingAutoSaveList = null
            if (!granted) {
                Toast.makeText(
                    context,
                    "Storage permission needed to save diary into Gallery.",
                    Toast.LENGTH_LONG
                ).show()
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                if (manualEntry != null) {
                    savingEntryId = manualEntry.id
                    DiaryDownloadUtils.saveDiaryToGallery(context, manualEntry)
                        .onSuccess {
                            Toast.makeText(
                                context,
                                "Saved to Gallery (Pictures/Saqib School Diary)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(
                                context,
                                err.localizedMessage ?: "Failed to save diary to Gallery.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    savingEntryId = null
                } else if (!autoList.isNullOrEmpty()) {
                    val savedCount = DiaryDownloadUtils.autoSaveNewDiariesToGallery(context, autoList)
                    if (savedCount > 0) {
                        Toast.makeText(
                            context,
                            "Saved diary to Gallery (Pictures/Saqib School Diary)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    )

    val loadedEntries = (state as? UiState.Success)?.data
    LaunchedEffect(loadedEntries) {
        val entries = loadedEntries ?: return@LaunchedEffect
        if (entries.isEmpty()) return@LaunchedEffect

        if (DiaryDownloadUtils.hasGalleryWriteAccess(context)) {
            val savedCount = DiaryDownloadUtils.autoSaveNewDiariesToGallery(context, entries)
            if (savedCount > 0) {
                Toast.makeText(
                    context,
                    "Saved diary to Gallery (Pictures/Saqib School Diary)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else if (!askedLegacyStoragePermission) {
            askedLegacyStoragePermission = true
            pendingAutoSaveList = entries
            legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }

    ScrollSafeSectionBody(
        state = state,
        listState = listState,
        resetKey = className,
        loadingMessage = "Loading Class $className diary...",
        emptyIcon = LucideIcons.NotebookPen,
        emptyMessage = stringResource(id = R.string.no_diary_available)
    ) { entries, activeListState ->
        LazyColumn(
            state = activeListState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(entries, key = { it.id }, contentType = { "diary" }) { entry ->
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
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DiaryTealContainer
                            ) {
                                Text(
                                    text = entry.date,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DiaryTeal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpiryCountdownBadge(
                            expiresAt = entry.expiresAt,
                            expiryDays = entry.expiryDays
                        )

                        if (entry.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = entry.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                        }

                        val imageUrl = entry.imageUrl
                        if (!imageUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            var imageRetrySeed by remember(entry.id, imageUrl) { mutableIntStateOf(0) }
                            val imageRequest = remember(imageUrl, imageRetrySeed, context) {
                                ImageRequest.Builder(context)
                                    .data(imageUrl)
                                    .memoryCachePolicy(
                                        if (imageRetrySeed == 0) CachePolicy.ENABLED else CachePolicy.WRITE_ONLY
                                    )
                                    .crossfade(false)
                                    .precision(Precision.INEXACT)
                                    .size(960, 640)
                                    .build()
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 180.dp, max = 260.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SoftSurfaceTint)
                            ) {
                                SubcomposeAsyncImage(
                                    model = imageRequest,
                                    contentDescription = "Diary image for ${entry.title}",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 180.dp, max = 260.dp)
                                        .clickable { onImageClick(entry) },
                                    contentScale = ContentScale.Crop,
                                    loading = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(190.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                CircularProgressIndicator(
                                                    color = DiaryTeal,
                                                    strokeWidth = 2.5.dp,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                                Text(
                                                    text = "Loading diary image...",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    },
                                    error = {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(180.dp)
                                                .clickable { imageRetrySeed += 1 },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.padding(16.dp)
                                            ) {
                                                Icon(
                                                    imageVector = LucideIcons.RefreshCw,
                                                    contentDescription = "Retry diary image",
                                                    tint = DiaryTeal,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                                Text(
                                                    text = "Could not load diary image. Tap to retry.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .clickable { onImageClick(entry) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = NavyPrimary.copy(alpha = 0.85f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.ZoomIn,
                                            contentDescription = "Tap to view full image",
                                            modifier = Modifier.size(16.dp),
                                            tint = CardWhite
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Tap to zoom",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CardWhite
                                        )
                                    }
                                }
                            }
                        }

                        val pdfUrl = entry.pdfUrl
                        if (!pdfUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            PdfAttachmentCard(
                                fileName = entry.pdfFileName ?: "${entry.title}.pdf",
                                subtitle = "Open online or download PDF to device",
                                accentColor = DiaryTeal,
                                onOpenPdf = { PdfUriUtils.openPdfUrl(context, pdfUrl) },
                                onDownloadPdf = {
                                    PdfUriUtils.downloadPdfUrl(
                                        context,
                                        pdfUrl,
                                        entry.pdfFileName ?: "${entry.title}.pdf"
                                    )
                                }
                            )
                        }

                        if (entry.additionalNotes.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = SoftSurfaceTint,
                                border = BorderStroke(1.dp, BorderSlate)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Homework / Additional Notes",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = DiaryTeal
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = entry.additionalNotes,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        if (DiaryType.fromRaw(entry.diaryType) != DiaryType.PDF || !imageUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val isSavingThis = savingEntryId == entry.id
                            OutlinedButton(
                                onClick = {
                                    if (!DiaryDownloadUtils.hasGalleryWriteAccess(context)) {
                                        pendingSaveEntry = entry
                                        legacyStoragePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    } else {
                                        scope.launch {
                                            savingEntryId = entry.id
                                            DiaryDownloadUtils.saveDiaryToGallery(context, entry)
                                                .onSuccess {
                                                    Toast.makeText(
                                                        context,
                                                        "Saved to Gallery (Pictures/Saqib School Diary)",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(
                                                        context,
                                                        err.localizedMessage ?: "Failed to save diary to Gallery.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            savingEntryId = null
                                        }
                                    }
                                },
                                enabled = !isSavingThis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("download_diary_button_${entry.id}"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DiaryTeal),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = DiaryTeal)
                            ) {
                                if (isSavingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = DiaryTeal,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Saving to Gallery...")
                                } else {
                                    Icon(
                                        imageVector = LucideIcons.Download,
                                        contentDescription = null,
                                        tint = DiaryTeal,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Download Diary (Save to Gallery)")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentTestSchedulesContent(
    className: String,
    state: UiState<List<TestSchedule>>
) {
    val listState = rememberLazyListState()
    ScrollSafeSectionBody(
        state = state,
        listState = listState,
        resetKey = className,
        loadingMessage = "Loading test schedules...",
        emptyIcon = LucideIcons.ClipboardList,
        emptyMessage = stringResource(id = R.string.no_test_scheduled)
    ) { tests, activeListState ->
        val today = remember { SchoolDateUtils.todayIso() }
        val (upcoming, previous) = remember(tests, today) {
            tests.filter { it.testDate >= today }.sortedBy { it.testDate } to
                tests.filter { it.testDate < today }.sortedByDescending { it.testDate }
        }

        LazyColumn(
            state = activeListState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (upcoming.isNotEmpty()) {
                item(key = "upcoming_header") {
                    Text(
                        text = "Upcoming Tests",
                        style = MaterialTheme.typography.titleMedium,
                        color = ExamsIndigo
                    )
                }
                items(upcoming, key = { "up_${it.id}" }, contentType = { "test" }) { test ->
                    TestScheduleCard(test, isUpcoming = true)
                }
            }
            if (previous.isNotEmpty()) {
                item(key = "previous_header") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Previous Test Schedules",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextSecondary
                    )
                }
                items(previous, key = { "prev_${it.id}" }, contentType = { "test" }) { test ->
                    TestScheduleCard(test, isUpcoming = false)
                }
            }
        }
    }
}

@Composable
private fun TestScheduleCard(test: TestSchedule, isUpcoming: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (isUpcoming) CardWhite else SoftSurfaceTint),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = test.subjectName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isUpcoming) ExamsIndigoContainer else BorderSlate.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = test.testDate,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUpcoming) ExamsIndigo else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Syllabus",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = test.syllabus,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun StudentSyllabusContent(
    className: String,
    state: UiState<List<SyllabusEntry>>
) {
    val listState = rememberLazyListState()
    ScrollSafeSectionBody(
        state = state,
        listState = listState,
        resetKey = className,
        loadingMessage = "Loading class syllabus...",
        emptyIcon = LucideIcons.BookOpen,
        emptyMessage = stringResource(id = R.string.no_syllabus_available)
    ) { itemsList, activeListState ->
        LazyColumn(
            state = activeListState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(itemsList, key = { it.id }, contentType = { "syllabus" }) { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, BorderSlate)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LightBlue
                        ) {
                            Text(
                                text = item.subjectName,
                                style = MaterialTheme.typography.labelMedium,
                                color = RoyalBlue,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentResultsContent(
    className: String,
    state: UiState<List<ResultRecord>>,
    pdfsState: UiState<List<ResultPdfEntry>>
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val stableRecordsState = rememberScrollSafeState(state, listState, resetKey = className)
    val stablePdfsState = rememberScrollSafeState(pdfsState, listState, resetKey = className)

    val records = (stableRecordsState as? UiState.Success)?.data.orEmpty()
    val pdfs = (stablePdfsState as? UiState.Success)?.data.orEmpty()
    val combinedError = (stableRecordsState as? UiState.Error)?.message
        ?: (stablePdfsState as? UiState.Error)?.message
    val isLoadingInitial = records.isEmpty() && pdfs.isEmpty() &&
        (stableRecordsState is UiState.Loading || stablePdfsState is UiState.Loading)

    when {
        isLoadingInitial -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                SchoolLoadingState(message = "Loading published results...")
            }
        }
        records.isEmpty() && pdfs.isEmpty() && combinedError != null -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                ErrorStateCard(combinedError)
            }
        }
        records.isEmpty() && pdfs.isEmpty() -> {
            Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                EmptyStateCard(
                    icon = LucideIcons.BarChart3,
                    message = stringResource(id = R.string.no_results_available)
                )
            }
        }
        else -> {
            val groupedBySubject = remember(records) { records.groupBy { it.subjectName } }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (pdfs.isNotEmpty()) {
                    item(key = "result_pdfs_header") {
                        Text(
                            text = "Published Result Sheets (PDF)",
                            style = MaterialTheme.typography.titleLarge,
                            color = ResultsViolet
                        )
                    }
                    items(pdfs, key = { "student_rpdf_${it.id}" }, contentType = { "result_pdf" }) { pdfItem ->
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
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = ResultsVioletContainer
                                    ) {
                                        Text(
                                            text = pdfItem.subjectName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = ResultsViolet,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Text(
                                        text = pdfItem.examDate,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = pdfItem.examName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                PdfAttachmentCard(
                                    fileName = pdfItem.pdfFileName,
                                    subtitle = "Open online or download Result PDF",
                                    accentColor = ResultsViolet,
                                    onOpenPdf = { PdfUriUtils.openPdfUrl(context, pdfItem.pdfUrl) },
                                    onDownloadPdf = {
                                        PdfUriUtils.downloadPdfUrl(context, pdfItem.pdfUrl, pdfItem.pdfFileName)
                                    }
                                )
                            }
                        }
                    }
                }

                groupedBySubject.forEach { (subject, subjectRecords) ->
                    item(key = "subject_header_$subject", contentType = "result_subject_header") {
                        Text(
                            text = subject,
                            style = MaterialTheme.typography.titleLarge,
                            color = ResultsViolet
                        )
                    }
                    val byExam = subjectRecords.groupBy { "${it.examName} (${it.examDate})" }
                    byExam.forEach { (examLabel, rows) ->
                        val sortedRows = rows.sortedByDescending { it.obtainedMarks }
                        item(key = "exam_header_${subject}_$examLabel", contentType = "result_exam_header") {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = ResultsVioletContainer,
                                border = BorderStroke(1.dp, BorderSlate)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        text = examLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Student Name",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary,
                                            modifier = Modifier.weight(1.4f)
                                        )
                                        Text(
                                            text = "Marks",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary,
                                            modifier = Modifier.weight(0.9f)
                                        )
                                        Text(
                                            text = "%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                        items(
                            items = sortedRows,
                            key = { "res_row_${it.id}" },
                            contentType = { "result_row" }
                        ) { row ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = CardWhite,
                                border = BorderStroke(1.dp, BorderSlate)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = row.studentName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1.4f)
                                    )
                                    Text(
                                        text = "${formatMarks(row.obtainedMarks)} / ${formatMarks(row.maximumMarks)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = ResultsVioletContainer
                                    ) {
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f", row.percentage)}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ResultsViolet,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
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
}

@Composable
private fun StudentNotesContent(
    className: String,
    state: UiState<List<NoteEntry>>
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var pendingExportNote by remember { mutableStateOf<NoteEntry?>(null) }

    val createNotePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf"),
        onResult = { uri ->
            val targetNote = pendingExportNote
            pendingExportNote = null
            if (uri != null && targetNote != null) {
                val ok = runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        NoteDownloadUtils.writeNotePdfToStream(stream, targetNote)
                    } ?: error("Output stream unavailable")
                    true
                }.getOrElse { false }
                Toast.makeText(
                    context,
                    if (ok) "Saved ${NoteDownloadUtils.suggestedNotePdfName(targetNote)}"
                    else "Failed to save note PDF.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    )

    ScrollSafeSectionBody(
        state = state,
        listState = listState,
        resetKey = className,
        loadingMessage = "Loading study notes...",
        emptyIcon = LucideIcons.FileText,
        emptyMessage = stringResource(id = R.string.no_notes_available)
    ) { notesList, activeListState ->
        LazyColumn(
            state = activeListState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(notesList, key = { it.id }, contentType = { "note" }) { note ->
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
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = LightBlue
                            ) {
                                Text(
                                    text = note.subjectName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NavyPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = note.date,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = note.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        if (note.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = note.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        val pdfUrl = note.pdfUrl
                        if (!pdfUrl.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            PdfAttachmentCard(
                                fileName = note.pdfFileName ?: "${note.title}.pdf",
                                subtitle = "Open online or download Notes PDF",
                                accentColor = NavyPrimary,
                                onOpenPdf = { PdfUriUtils.openPdfUrl(context, pdfUrl) },
                                onDownloadPdf = {
                                    PdfUriUtils.downloadPdfUrl(
                                        context,
                                        pdfUrl,
                                        note.pdfFileName ?: NoteDownloadUtils.suggestedNotePdfName(note)
                                    )
                                },
                                testTag = "student_note_pdf_${note.id}"
                            )
                        }
                        if (note.content.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = {
                                    if (!NoteDownloadUtils.saveTextNoteAsPdfToDownloads(context, note)) {
                                        pendingExportNote = note
                                        createNotePdfLauncher.launch(NoteDownloadUtils.suggestedNotePdfName(note))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("download_note_button_${note.id}"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, NavyPrimary)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.Download,
                                    contentDescription = null,
                                    tint = NavyPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (!pdfUrl.isNullOrBlank()) "Save Text Notes as PDF" else "Download Note PDF",
                                    color = NavyPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatMarks(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.1f", value)
