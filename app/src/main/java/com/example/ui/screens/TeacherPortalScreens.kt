package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.attemptAutoSignIn
import com.example.model.SchoolSection
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.StatusBanner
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
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.ResultsViolet
import com.example.ui.theme.ResultsVioletContainer
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherPasswordScreen(
    viewModel: TeacherViewModel,
    onUnlocked: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val scope = rememberCoroutineScope()
    val isUnlocking by viewModel.isUnlocking.collectAsStateWithLifecycle()
    var passcode by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val attemptUnlock: () -> Unit = {
        if (!isUnlocking) {
            scope.launch {
                val err = viewModel.unlockWithPasscode(passcode)
                if (err == null) {
                    errorMessage = null
                    onUnlocked()
                } else {
                    errorMessage = err
                }
            }
        }
    }

    Scaffold(
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(id = R.string.teacher_panel),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = CardWhite
                        )
                        Text(
                            text = "Passcode Access",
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
                            .testTag("teacher_auth_back_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.ArrowLeft,
                            contentDescription = "Back",
                            tint = CardWhite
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardWhite),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = BorderStroke(1.dp, BorderSlate)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = LightBlue
                    ) {
                        Icon(
                            imageVector = LucideIcons.Lock,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.padding(14.dp).size(30.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = stringResource(id = R.string.teacher_access_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(id = R.string.teacher_access_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    OutlinedTextField(
                        value = passcode,
                        onValueChange = {
                            passcode = it
                            errorMessage = null
                        },
                        enabled = !isUnlocking,
                        label = { Text(stringResource(id = R.string.passcode_label)) },
                        singleLine = true,
                        isError = errorMessage != null,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RoyalBlue,
                            unfocusedBorderColor = BorderSlate
                        ),
                        visualTransformation = if (showPasscode) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { attemptUnlock() }),
                        trailingIcon = {
                            IconButton(
                                onClick = { showPasscode = !showPasscode },
                                enabled = !isUnlocking,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (showPasscode) LucideIcons.EyeOff else LucideIcons.Eye,
                                    contentDescription = if (showPasscode) "Hide passcode" else "Show passcode",
                                    tint = TextSecondary
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("teacher_passcode_input")
                    )

                    if (errorMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorRed,
                            modifier = Modifier.align(Alignment.Start)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = attemptUnlock,
                        enabled = !isUnlocking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("teacher_unlock_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalBlue,
                            contentColor = CardWhite
                        )
                    ) {
                        if (isUnlocking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = CardWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Verifying...",
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Text(
                                text = stringResource(id = R.string.unlock_teacher_panel),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TeacherMenuOption(
    val section: SchoolSection,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val accentContainer: Color,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherDashboardScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onOpenSection: (SchoolSection) -> Unit,
    onBackToHome: () -> Unit
) {
    BackHandler(onBack = onBackToHome)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val hasPendingWrites by viewModel.hasPendingWrites.collectAsStateWithLifecycle()
    val isFromCache by viewModel.isFromCache.collectAsStateWithLifecycle()
    val syncErrorMessage by viewModel.syncErrorMessage.collectAsStateWithLifecycle()
    val hasApiSession by viewModel.hasApiSession.collectAsStateWithLifecycle()
    val unlockNoticeMessage by viewModel.unlockNoticeMessage.collectAsStateWithLifecycle()

    // Silently restore existing Firebase session only when password API session is not active
    LaunchedEffect(hasApiSession) {
        if (!hasApiSession) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { viewModel.notifyAuthChanged() },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val menuOptions = remember {
        listOf(
            TeacherMenuOption(
                SchoolSection.ANNOUNCEMENTS,
                "Manage Announcements",
                "Publish, edit, or remove school & class notices",
                LucideIcons.Megaphone,
                RoyalBlue,
                LightBlue,
                "manage_announcements_button"
            ),
            TeacherMenuOption(
                SchoolSection.ATTENDANCE,
                "Manage Attendance",
                "Mark class-wise absent students by date",
                LucideIcons.UserCheck,
                SuccessGreen,
                SuccessGreenContainer,
                "manage_attendance_button"
            ),
            TeacherMenuOption(
                SchoolSection.DIARY,
                "Manage Diary",
                "Upload text or photo homework diary for any class",
                LucideIcons.NotebookPen,
                DiaryTeal,
                DiaryTealContainer,
                "manage_diary_button"
            ),
            TeacherMenuOption(
                SchoolSection.TEST_SCHEDULES,
                "Manage Test Schedules",
                "Schedule subject tests, dates, and test syllabus",
                LucideIcons.ClipboardList,
                ExamsIndigo,
                ExamsIndigoContainer,
                "manage_test_schedules_button"
            ),
            TeacherMenuOption(
                SchoolSection.SYLLABUS,
                "Manage Syllabus",
                "Publish class & subject-wise academic syllabus",
                LucideIcons.BookOpen,
                RoyalBlue,
                LightBlue,
                "manage_syllabus_button"
            ),
            TeacherMenuOption(
                SchoolSection.RESULTS,
                "Manage Results",
                "Enter student marks, auto-percentage & publish results",
                LucideIcons.BarChart3,
                ResultsViolet,
                ResultsVioletContainer,
                "manage_results_button"
            ),
            TeacherMenuOption(
                SchoolSection.NOTES,
                "Manage Notes",
                "Upload subject study notes for classes",
                LucideIcons.FileText,
                NavyPrimary,
                LightBlue,
                "manage_notes_button"
            )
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
                            text = "Teacher Dashboard",
                            style = MaterialTheme.typography.bodySmall,
                            color = LightBlue.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.lockTeacherPanel()
                            onBackToHome()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("teacher_dashboard_back_button")
                    ) {
                        Icon(
                            imageVector = LucideIcons.ArrowLeft,
                            contentDescription = "Back to home",
                            tint = CardWhite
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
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

                if (hasApiSession) {
                    item(key = "api_session_badge") {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SuccessGreenContainer,
                            border = BorderStroke(1.dp, SuccessGreen.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = LucideIcons.ShieldCheck,
                                    contentDescription = null,
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Passcode Cloud Publishing Active • No Google account required",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SuccessGreen
                                )
                            }
                        }
                    }
                } else if (unlockNoticeMessage != null) {
                    item(key = "unlock_notice_banner") {
                        StatusBanner(
                            message = unlockNoticeMessage.orEmpty(),
                            isError = currentUser == null,
                            onDismiss = viewModel::dismissUnlockNotice,
                            showCloudVerifyAction = currentUser == null,
                            onCloudVerified = {
                                viewModel.notifyAuthChanged()
                                viewModel.dismissUnlockNotice()
                            }
                        )
                    }
                }

                syncErrorMessage?.let { syncError ->
                    item(key = "sync_error_banner") {
                        StatusBanner(
                            message = syncError,
                            isError = true,
                            onDismiss = viewModel::clearStatus
                        )
                    }
                }

                item(key = "teacher_header_summary") {
                    Text(
                        text = "Academic Management Modules",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }

                items(menuOptions, key = { it.section.name }) { option ->
                    TeacherOptionCard(
                        option = option,
                        onClick = { onOpenSection(option.section) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TeacherOptionCard(
    option: TeacherMenuOption,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "teacher_option_scale"
    )

    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .heightIn(min = 76.dp)
            .testTag(option.testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, BorderSlate)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = option.accentContainer
            ) {
                Icon(
                    imageVector = option.icon,
                    contentDescription = null,
                    tint = option.accentColor,
                    modifier = Modifier.padding(11.dp).size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    text = option.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Icon(
                imageVector = LucideIcons.ChevronRight,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
