package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.NotificationsActive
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.Announcement
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.UiState
import com.example.notifications.NotificationHelper
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.theme.SchoolBlueBorder
import com.example.ui.theme.SchoolBlueSoftContainer
import com.example.ui.viewmodel.StudentViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDashboardScreen(
    viewModel: StudentViewModel,
    onBack: () -> Unit,
    onOpenClassSection: (SchoolSection, String) -> Unit
) {
    val context = LocalContext.current
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val announcementFilter by viewModel.selectedAnnouncementFilter.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val newlyArrivedAnnouncement by viewModel.newlyArrivedAnnouncement.collectAsStateWithLifecycle()

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var promptedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasNotificationPermission = granted
            if (granted) {
                NotificationHelper.subscribeToAllStudentTopics()
            }
        }
    )

    LaunchedEffect(Unit) {
        NotificationHelper.subscribeToAllStudentTopics()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission &&
            !promptedPermissionOnce
        ) {
            promptedPermissionOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(newlyArrivedAnnouncement?.id) {
        val fresh = newlyArrivedAnnouncement ?: return@LaunchedEffect
        NotificationHelper.showAnnouncementNotification(
            context = context,
            title = fresh.title,
            body = fresh.message,
            targetClass = fresh.targetClass,
            announcementId = fresh.id
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(id = R.string.student_panel),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).testTag("student_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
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
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (!isOnline || hasPendingWrites || isFromCache) {
                    item(key = "connectivity_banner") {
                        ConnectivitySyncBanner(
                            isOnline = isOnline,
                            hasPendingWrites = hasPendingWrites,
                            isFromCache = isFromCache,
                            isTeacherMode = false
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                    item(key = "notification_permission_banner") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("notification_permission_banner"),
                            shape = RoundedCornerShape(12.dp),
                            color = SchoolBlueSoftContainer,
                            border = BorderStroke(1.dp, SchoolBlueBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Announcement Alerts Disabled",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Allow notifications to receive instant push alerts for new school notices.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("enable_notifications_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Enable")
                                }
                            }
                        }
                    }
                }

                newlyArrivedAnnouncement?.let { fresh ->
                    item(key = "new_announcement_alert_${fresh.id}") {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("new_announcement_alert_banner"),
                            shape = RoundedCornerShape(12.dp),
                            color = SchoolBlueSoftContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "New Announcement • ${fresh.targetClass}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = fresh.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = viewModel::dismissNewAnnouncementAlert,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss announcement alert",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                // 1. ANNOUNCEMENTS (At Top)
                item(key = "section_announcements") {
                    StudentAnnouncementsSection(
                        state = announcementsState,
                        selectedFilter = announcementFilter,
                        onSelectFilter = viewModel::selectAnnouncementFilter
                    )
                }

                // 2. ATTENDANCE (Directly below Announcements)
                item(key = "section_attendance") {
                    ClassSectionBlock(
                        number = 2,
                        title = "Attendance",
                        subtitle = "Select your class to view daily absent student updates.",
                        icon = Icons.Default.HowToReg,
                        tagPrefix = "student_attendance_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.ATTENDANCE, cls) }
                    )
                }

                // 3. DIARY
                item(key = "section_diary") {
                    ClassSectionBlock(
                        number = 3,
                        title = "Diary",
                        subtitle = "Select your class to view daily homework and class diary.",
                        icon = Icons.Default.EditNote,
                        tagPrefix = "student_diary_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.DIARY, cls) }
                    )
                }

                // 4. TEST SCHEDULES
                item(key = "section_tests") {
                    ClassSectionBlock(
                        number = 4,
                        title = "Test Schedules",
                        subtitle = "Select your class to view upcoming and previous test dates.",
                        icon = Icons.Default.EventNote,
                        tagPrefix = "student_test_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.TEST_SCHEDULES, cls) }
                    )
                }

                // 5. SYLLABUS
                item(key = "section_syllabus") {
                    ClassSectionBlock(
                        number = 5,
                        title = "Syllabus",
                        subtitle = "Select your class to read subject-wise syllabus.",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        tagPrefix = "student_syllabus_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.SYLLABUS, cls) }
                    )
                }

                // 6. RESULTS
                item(key = "section_results") {
                    ClassSectionBlock(
                        number = 6,
                        title = "Results",
                        subtitle = "Select your class to view published exam marks and percentages.",
                        icon = Icons.Default.Assessment,
                        tagPrefix = "student_results_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.RESULTS, cls) }
                    )
                }

                // 7. NOTES (At Bottom)
                item(key = "section_notes") {
                    ClassSectionBlock(
                        number = 7,
                        title = "Notes",
                        subtitle = "Select your class to read subject study notes.",
                        icon = Icons.Default.Description,
                        tagPrefix = "student_notes_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.NOTES, cls) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StudentAnnouncementsSection(
    state: UiState<List<Announcement>>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "1. Announcements",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Live school-wide & class notices",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SchoolClasses.announcementTargets) { target ->
                    val selected = target == selectedFilter
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(target) },
                        label = { Text(target) },
                        shape = RoundedCornerShape(8.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (state) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    ErrorStateCard(message = state.message)
                }
                is UiState.Success -> {
                    val filtered = if (selectedFilter == SchoolClasses.ALL_CLASSES) {
                        state.data
                    } else {
                        state.data.filter {
                            it.targetClass == SchoolClasses.ALL_CLASSES || it.targetClass == selectedFilter
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStateCard(
                            icon = Icons.Default.Campaign,
                            message = stringResource(id = R.string.no_announcement_available)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filtered.forEach { item ->
                                AnnouncementCard(item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementCard(item: Announcement) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = item.targetClass,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = item.date,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ClassSectionBlock(
    number: Int,
    title: String,
    subtitle: String,
    icon: ImageVector,
    tagPrefix: String,
    onClassClick: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "$number. $title",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            ClassSelectorGrid(
                selectedClass = null,
                onClassSelected = onClassClick,
                tagPrefix = tagPrefix
            )
        }
    }
}
