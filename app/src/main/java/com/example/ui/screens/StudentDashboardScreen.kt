package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.model.Announcement
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.model.StudentNotificationItem
import com.example.model.UiState
import com.example.notifications.NotificationHelper
import com.example.ui.components.ClassSelectorGrid
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.DevelopedByFooter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.SchoolLoadingState
import com.example.ui.components.rememberScrollSafeState
import com.example.ui.icons.LucideIcons
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.CardWhite
import com.example.ui.theme.DiaryTeal
import com.example.ui.theme.DiaryTealContainer
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.ExamsIndigo
import com.example.ui.theme.ExamsIndigoContainer
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBlueBorder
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

private const val FILTER_MARKED_CLASSES = "__MARKED_CLASSES__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDashboardScreen(
    viewModel: StudentViewModel,
    onBack: () -> Unit,
    onOpenClassSection: (SchoolSection, String) -> Unit
) {
    val context = LocalContext.current
    val isInitialAppLoading by viewModel.isInitialAppLoading.collectAsStateWithLifecycle()
    val isRefreshingSection by viewModel.isRefreshingSection.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val announcementFilter by viewModel.selectedAnnouncementFilter.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val newlyArrivedAnnouncement by viewModel.newlyArrivedAnnouncement.collectAsStateWithLifecycle()
    val latestSectionAlert by viewModel.latestSectionAlert.collectAsStateWithLifecycle()
    val markedClasses by viewModel.markedClasses.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    val scrollSafeAnnouncementsState = rememberScrollSafeState(announcementsState, listState)

    var showNotificationPanel by rememberSaveable { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(NotificationHelper.hasNotificationPermission(context))
    }
    var promptedPermissionOnce by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasNotificationPermission = granted
            if (granted) {
                NotificationHelper.syncMarkedClassTopics(markedClasses)
            }
        }
    )

    LaunchedEffect(Unit) {
        NotificationHelper.syncMarkedClassTopics(markedClasses)
        if (!isInitialAppLoading) {
            viewModel.refreshAnnouncementsOnOpen()
        }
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
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CardWhite
                        )
                        Text(
                            text = if (markedClasses.isEmpty()) {
                                "Student Portal"
                            } else {
                                "Student Portal • ${markedClasses.size} Marked"
                            },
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
                            .testTag("student_back_button")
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
                        onClick = viewModel::refreshAnnouncementsOnOpen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("student_refresh_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.RefreshCw,
                            contentDescription = "Refresh announcements",
                            tint = CardWhite
                        )
                    }
                    IconButton(
                        onClick = { showNotificationPanel = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("student_notification_bell")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(
                                        containerColor = RoyalBlue,
                                        contentColor = CardWhite
                                    ) {
                                        Text(
                                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (unreadCount > 0) LucideIcons.BellRing else LucideIcons.Bell,
                                contentDescription = "Open Notification Panel",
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
            if (isRefreshingSection) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = RoyalBlue,
                    trackColor = LightBlue
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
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
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notification_permission_banner"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = CardWhite),
                            border = BorderStroke(1.dp, LightBlueBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = LightBlue
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.BellRing,
                                        contentDescription = null,
                                        tint = RoyalBlue,
                                        modifier = Modifier.padding(10.dp).size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Announcement Alerts Disabled",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Enable push notifications for instant updates on marked classes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("enable_notifications_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RoyalBlue),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBlue)
                                ) {
                                    Text("Enable")
                                }
                            }
                        }
                    }
                }

                val liveAlertTitle = newlyArrivedAnnouncement?.let { "New Announcement • ${it.targetClass}" }
                    ?: latestSectionAlert?.let { "Class Update • ${it.targetClass} (${it.section.title})" }
                val liveAlertBody = newlyArrivedAnnouncement?.title ?: latestSectionAlert?.title

                if (liveAlertTitle != null && liveAlertBody != null) {
                    item(key = "new_live_alert_banner") {
                        AnimatedVisibility(visible = true) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showNotificationPanel = true }
                                    .testTag("new_announcement_alert_banner"),
                                shape = RoundedCornerShape(16.dp),
                                color = LightBlue,
                                border = BorderStroke(1.5.dp, RoyalBlue)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.BellRing,
                                        contentDescription = null,
                                        tint = RoyalBlue
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = liveAlertTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RoyalBlue
                                        )
                                        Text(
                                            text = liveAlertBody,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::dismissNewAnnouncementAlert,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.X,
                                            contentDescription = "Dismiss alert",
                                            tint = RoyalBlue
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // MARK YOUR CLASSES + NOTIFICATION PANEL ACCESS CARD
                item(key = "mark_classes_card") {
                    MarkClassesCard(
                        markedClasses = markedClasses,
                        unreadCount = unreadCount,
                        totalNotifications = notifications.size,
                        onToggleClass = viewModel::toggleMarkedClass,
                        onOpenNotifications = { showNotificationPanel = true }
                    )
                }

                // 1. ANNOUNCEMENTS
                item(key = "section_announcements") {
                    StudentAnnouncementsSection(
                        state = scrollSafeAnnouncementsState,
                        selectedFilter = announcementFilter,
                        markedClasses = markedClasses,
                        onSelectFilter = viewModel::selectAnnouncementFilter
                    )
                }

                // 2. ATTENDANCE
                item(key = "section_attendance") {
                    ClassSectionBlock(
                        number = 2,
                        title = "Attendance",
                        subtitle = "Select your class to view daily absent student updates.",
                        icon = LucideIcons.UserCheck,
                        accentColor = SuccessGreen,
                        accentContainer = SuccessGreenContainer,
                        markedClasses = markedClasses,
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
                        icon = LucideIcons.NotebookPen,
                        accentColor = DiaryTeal,
                        accentContainer = DiaryTealContainer,
                        markedClasses = markedClasses,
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
                        icon = LucideIcons.ClipboardList,
                        accentColor = ExamsIndigo,
                        accentContainer = ExamsIndigoContainer,
                        markedClasses = markedClasses,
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
                        icon = LucideIcons.BookOpen,
                        accentColor = RoyalBlue,
                        accentContainer = LightBlue,
                        markedClasses = markedClasses,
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
                        icon = LucideIcons.BarChart3,
                        accentColor = ResultsViolet,
                        accentContainer = ResultsVioletContainer,
                        markedClasses = markedClasses,
                        tagPrefix = "student_results_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.RESULTS, cls) }
                    )
                }

                // 7. NOTES
                item(key = "section_notes") {
                    ClassSectionBlock(
                        number = 7,
                        title = "Notes",
                        subtitle = "Select your class to read subject study notes.",
                        icon = LucideIcons.FileText,
                        accentColor = NavyPrimary,
                        accentContainer = LightBlue,
                        markedClasses = markedClasses,
                        tagPrefix = "student_notes_class",
                        onClassClick = { cls -> onOpenClassSection(SchoolSection.NOTES, cls) }
                    )
                }

                item(key = "developed_by_footer") {
                    DevelopedByFooter()
                }
            }
        }
    }

    if (showNotificationPanel) {
        StudentNotificationPanelSheet(
            notifications = notifications,
            markedClasses = markedClasses,
            onDismiss = { showNotificationPanel = false },
            onMarkAllRead = viewModel::markAllNotificationsRead,
            onClearAll = viewModel::clearNotifications,
            onNotificationClick = { item ->
                viewModel.markNotificationRead(item.id)
                showNotificationPanel = false
                if (item.section != SchoolSection.ANNOUNCEMENTS && item.targetClass in SchoolClasses.classes) {
                    onOpenClassSection(item.section, item.targetClass)
                } else if (item.targetClass in SchoolClasses.announcementTargets) {
                    viewModel.selectAnnouncementFilter(item.targetClass)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarkClassesCard(
    markedClasses: Set<String>,
    unreadCount: Int,
    totalNotifications: Int,
    onToggleClass: (String) -> Unit,
    onOpenNotifications: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mark_classes_card"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightBlue
                ) {
                    Icon(
                        imageVector = LucideIcons.BookmarkCheck,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mark Your Classes",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (markedClasses.isEmpty()) {
                            "Tap your classes below to get all their updates in your Notification Panel."
                        } else {
                            "Receiving live notifications for ${markedClasses.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SchoolClasses.classes.forEach { cls ->
                    val isMarked = cls in markedClasses
                    OutlinedButton(
                        onClick = { onToggleClass(cls) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mark_class_${cls.lowercase().replace("-", "_")}"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isMarked) RoyalBlue else SoftSurfaceTint,
                            contentColor = if (isMarked) CardWhite else TextPrimary
                        ),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isMarked) RoyalBlue else BorderSlate
                        )
                    ) {
                        Icon(
                            imageVector = if (isMarked) LucideIcons.BookmarkCheck else LucideIcons.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = cls, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = BorderSlate)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        unreadCount > 0 -> "$unreadCount unread class notifications"
                        totalNotifications > 0 -> "$totalNotifications notifications saved"
                        else -> "No notifications yet"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (unreadCount > 0) RoyalBlue else TextSecondary
                )
                OutlinedButton(
                    onClick = onOpenNotifications,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("open_notification_panel_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RoyalBlue),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = LightBlue,
                        contentColor = RoyalBlue
                    )
                ) {
                    Icon(
                        imageVector = LucideIcons.Bell,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Notification Panel")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentNotificationPanelSheet(
    notifications: List<StudentNotificationItem>,
    markedClasses: Set<String>,
    onDismiss: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    onNotificationClick: (StudentNotificationItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var onlyMarkedFilter by rememberSaveable(markedClasses) {
        mutableStateOf(markedClasses.isNotEmpty())
    }

    val displayed = remember(notifications, markedClasses, onlyMarkedFilter) {
        if (onlyMarkedFilter && markedClasses.isNotEmpty()) {
            notifications.filter {
                it.targetClass in markedClasses || it.targetClass == SchoolClasses.ALL_CLASSES
            }
        } else {
            notifications
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppBackground,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 600.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .testTag("student_notification_panel")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Student Notification Panel",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = if (markedClasses.isEmpty()) {
                            "Showing school-wide alerts • Mark a class to track all its updates"
                        } else {
                            "Marked: ${markedClasses.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = LucideIcons.X,
                        contentDescription = "Close notifications",
                        tint = TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (markedClasses.isNotEmpty()) {
                        FilterChip(
                            selected = onlyMarkedFilter,
                            onClick = { onlyMarkedFilter = true },
                            label = { Text("Marked Classes") },
                            shape = RoundedCornerShape(10.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RoyalBlue,
                                selectedLabelColor = CardWhite
                            )
                        )
                    }
                    FilterChip(
                        selected = !onlyMarkedFilter || markedClasses.isEmpty(),
                        onClick = { onlyMarkedFilter = false },
                        label = { Text("All") },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NavyPrimary,
                            selectedLabelColor = CardWhite
                        )
                    )
                }

                Row {
                    if (notifications.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Text("Mark Read", color = RoyalBlue)
                        }
                    }
                    if (notifications.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text("Clear", color = ErrorRed)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (displayed.isEmpty()) {
                EmptyStateCard(
                    icon = LucideIcons.Bell,
                    message = if (markedClasses.isEmpty()) {
                        "No notifications yet. Mark your class above to receive notifications for notices, diary, tests, attendance, syllabus, notes & results."
                    } else {
                        "No updates received yet for ${markedClasses.joinToString(", ")}. New teacher updates will appear here in real time."
                    }
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(displayed, key = { it.id }) { item ->
                        NotificationItemCard(
                            item = item,
                            onClick = { onNotificationClick(item) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationItemCard(
    item: StudentNotificationItem,
    onClick: () -> Unit
) {
    val (accent, container, icon) = sectionStyle(item.section)

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (item.isRead) CardWhite else LightBlue.copy(alpha = 0.55f)
        ),
        border = BorderStroke(
            width = if (item.isRead) 1.dp else 1.5.dp,
            color = if (item.isRead) BorderSlate else RoyalBlue.copy(alpha = 0.55f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.Top
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = container
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(10.dp).size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = container
                        ) {
                            Text(
                                text = "${item.targetClass} • ${item.section.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        if (!item.isRead) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(RoyalBlue)
                            )
                        }
                    }
                    if (item.date.isNotBlank()) {
                        Text(
                            text = item.date,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                if (item.message.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun sectionStyle(section: SchoolSection): Triple<Color, Color, ImageVector> =
    when (section) {
        SchoolSection.ANNOUNCEMENTS -> Triple(RoyalBlue, LightBlue, LucideIcons.Megaphone)
        SchoolSection.ATTENDANCE -> Triple(SuccessGreen, SuccessGreenContainer, LucideIcons.UserCheck)
        SchoolSection.DIARY -> Triple(DiaryTeal, DiaryTealContainer, LucideIcons.NotebookPen)
        SchoolSection.TEST_SCHEDULES -> Triple(ExamsIndigo, ExamsIndigoContainer, LucideIcons.ClipboardList)
        SchoolSection.SYLLABUS -> Triple(RoyalBlue, LightBlue, LucideIcons.BookOpen)
        SchoolSection.RESULTS -> Triple(ResultsViolet, ResultsVioletContainer, LucideIcons.BarChart3)
        SchoolSection.NOTES -> Triple(NavyPrimary, LightBlue, LucideIcons.FileText)
    }

@Composable
private fun StudentAnnouncementsSection(
    state: UiState<List<Announcement>>,
    selectedFilter: String,
    markedClasses: Set<String>,
    onSelectFilter: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LightBlue
                ) {
                    Icon(
                        imageVector = LucideIcons.Megaphone,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "1. Announcements",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Live school-wide & class notices",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val filterTargets = remember(markedClasses) {
                if (markedClasses.isNotEmpty()) {
                    listOf(FILTER_MARKED_CLASSES) + SchoolClasses.announcementTargets
                } else {
                    SchoolClasses.announcementTargets
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filterTargets) { target ->
                    val selected = target == selectedFilter
                    val label = if (target == FILTER_MARKED_CLASSES) "My Marked Classes" else target
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectFilter(target) },
                        label = { Text(label) },
                        shape = RoundedCornerShape(10.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RoyalBlue,
                            selectedLabelColor = CardWhite
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (state) {
                is UiState.Loading -> {
                    SchoolLoadingState(message = "Loading announcements...")
                }
                is UiState.Error -> {
                    ErrorStateCard(message = state.message)
                }
                is UiState.Success -> {
                    val filtered = remember(state.data, selectedFilter, markedClasses) {
                        when {
                            selectedFilter == FILTER_MARKED_CLASSES && markedClasses.isNotEmpty() ->
                                state.data.filter {
                                    it.targetClass == SchoolClasses.ALL_CLASSES || it.targetClass in markedClasses
                                }
                            selectedFilter == SchoolClasses.ALL_CLASSES || selectedFilter == FILTER_MARKED_CLASSES ->
                                state.data
                            else ->
                                state.data.filter {
                                    it.targetClass == SchoolClasses.ALL_CLASSES || it.targetClass == selectedFilter
                                }
                        }
                    }

                    if (filtered.isEmpty()) {
                        EmptyStateCard(
                            icon = LucideIcons.Megaphone,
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
        shape = RoundedCornerShape(14.dp),
        color = SoftSurfaceTint,
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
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
                        text = item.targetClass,
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalBlue,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = item.date,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = item.message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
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
    accentColor: Color,
    accentContainer: Color,
    markedClasses: Set<String>,
    tagPrefix: String,
    onClassClick: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accentContainer
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.padding(10.dp).size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "$number. $title",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            ClassSelectorGrid(
                selectedClass = null,
                onClassSelected = onClassClick,
                markedClasses = markedClasses,
                accentColor = accentColor,
                tagPrefix = tagPrefix
            )
        }
    }
}
