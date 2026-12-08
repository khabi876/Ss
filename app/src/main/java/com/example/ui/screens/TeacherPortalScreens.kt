package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.consumePendingGoogleSignInIfAny
import com.example.data.launchGoogleBrowserSignIn
import com.example.data.onGoogleSignInClicked
import com.example.model.SchoolSection
import com.example.ui.components.ConnectivitySyncBanner
import com.example.ui.components.DevelopedByFooter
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
import com.example.ui.theme.SoftSurfaceTint
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.SuccessGreenContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.TeacherViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeacherPasswordScreen(
    currentUser: FirebaseUser?,
    viewModel: TeacherViewModel,
    onUnlocked: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val isPasscodeVerified by viewModel.isPasscodeVerifiedStep.collectAsStateWithLifecycle()
    val isEnrolling by viewModel.isEnrollingTeacher.collectAsStateWithLifecycle()

    var passcode by remember { mutableStateOf("") }
    var showPasscode by remember { mutableStateOf(false) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        consumePendingGoogleSignInIfAny(
            onAuthSuccess = {
                isGoogleSigningIn = false
                viewModel.completeGoogleSignInEnrollment(
                    user = Firebase.auth.currentUser,
                    onEnrolled = onUnlocked,
                    onError = { err -> errorMessage = err }
                )
            },
            onAuthError = { err ->
                isGoogleSigningIn = false
                errorMessage = err
            },
            scope = scope
        )
    }

    val launchGoogleSignIn: () -> Unit = {
        if (!isGoogleSigningIn && !isEnrolling) {
            errorMessage = null
            isGoogleSigningIn = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isGoogleSigningIn = false
                    viewModel.completeGoogleSignInEnrollment(
                        user = Firebase.auth.currentUser,
                        onEnrolled = onUnlocked,
                        onError = { err -> errorMessage = err }
                    )
                },
                onAuthError = { err ->
                    isGoogleSigningIn = false
                    errorMessage = err
                },
                scope = scope,
                onAuthCancelled = {
                    isGoogleSigningIn = false
                    errorMessage = "One-tap Google prompt was cancelled or unavailable. Use 'Sign in via Browser (Any Google Account)' below."
                },
                clearPreviousCredentialState = (currentUser != null)
            )
        }
    }

    val launchBrowserGoogleSignIn: () -> Unit = {
        if (!isGoogleSigningIn && !isEnrolling) {
            errorMessage = null
            isGoogleSigningIn = true
            launchGoogleBrowserSignIn(
                context = context,
                onAuthSuccess = {
                    isGoogleSigningIn = false
                    viewModel.completeGoogleSignInEnrollment(
                        user = Firebase.auth.currentUser,
                        onEnrolled = onUnlocked,
                        onError = { err -> errorMessage = err }
                    )
                },
                onAuthError = { err ->
                    isGoogleSigningIn = false
                    errorMessage = err
                },
                scope = scope,
                onAuthCancelled = {
                    isGoogleSigningIn = false
                    errorMessage = "Google sign-in was cancelled. Select any Google account to continue."
                }
            )
        }
    }

    val attemptVerifyPasscode: () -> Unit = {
        if (!isEnrolling && !isGoogleSigningIn) {
            errorMessage = null
            viewModel.verifyPasscodeStep(
                passcode = passcode,
                currentUser = currentUser,
                onEnrolled = onUnlocked,
                onNeedGoogleSignIn = {},
                onError = { err -> errorMessage = err }
            )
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
                            text = if (!isPasscodeVerified) "Step 1 of 2 • Passcode" else "Step 2 of 2 • Google Account",
                            style = MaterialTheme.typography.bodySmall,
                            color = LightBlue.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.resetPasscodeStep()
                            onBack()
                        },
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
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CardWhite),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                    border = BorderStroke(1.dp, BorderSlate)
                ) {
                    AnimatedContent(
                        targetState = isPasscodeVerified,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                        label = "teacher_auth_step"
                    ) { verifiedStep ->
                        if (!verifiedStep) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = LightBlue
                                ) {
                                    Text(
                                        text = "Step 1 of 2 • Teacher Passcode",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RoyalBlue,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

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
                                    enabled = !isEnrolling,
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
                                    keyboardActions = KeyboardActions(onDone = { attemptVerifyPasscode() }),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showPasscode = !showPasscode },
                                            enabled = !isEnrolling,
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
                                    onClick = attemptVerifyPasscode,
                                    enabled = !isEnrolling,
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
                                    if (isEnrolling) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = CardWhite,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text("Activating Access...")
                                    } else {
                                        Text(
                                            text = stringResource(id = R.string.unlock_teacher_panel),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        } else {
                            val busy = isGoogleSigningIn || isEnrolling
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = SuccessGreenContainer
                                ) {
                                    Text(
                                        text = "Passcode Verified • Step 2 of 2",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SuccessGreen,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = LightBlue
                                ) {
                                    Icon(
                                        imageVector = LucideIcons.ShieldCheck,
                                        contentDescription = null,
                                        tint = RoyalBlue,
                                        modifier = Modifier.padding(14.dp).size(30.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Sign In With Google",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Choose any Google account (no shared account needed). Your cloud write access stays permanently active for this account.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )

                                if (currentUser != null) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = SoftSurfaceTint,
                                        border = BorderStroke(1.dp, BorderSlate)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = currentUser.displayName?.takeIf { it.isNotBlank() } ?: "Google Account",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = TextPrimary
                                            )
                                            if (!currentUser.email.isNullOrBlank()) {
                                                Text(
                                                    text = currentUser.email.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                    }
                                }

                                if (errorMessage != null) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ErrorRed,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                if (currentUser != null) {
                                    Button(
                                        onClick = {
                                            errorMessage = null
                                            viewModel.completeGoogleSignInEnrollment(
                                                user = currentUser,
                                                onEnrolled = onUnlocked,
                                                onError = { err -> errorMessage = err }
                                            )
                                        },
                                        enabled = !busy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("teacher_continue_existing_google_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RoyalBlue,
                                            contentColor = CardWhite
                                        )
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(Modifier.size(20.dp), color = CardWhite, strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("Activating Permanent Access...")
                                        } else {
                                            Text("Continue with This Google Account")
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = launchGoogleSignIn,
                                        enabled = !busy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("teacher_google_signin_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RoyalBlue),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBlue)
                                    ) {
                                        Text("Use a Different Google Account")
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    TextButton(
                                        onClick = launchBrowserGoogleSignIn,
                                        enabled = !busy,
                                        modifier = Modifier.testTag("teacher_google_browser_signin_button")
                                    ) {
                                        Text("Sign in via Browser (Any Google Account)", color = RoyalBlue)
                                    }
                                } else {
                                    Button(
                                        onClick = launchGoogleSignIn,
                                        enabled = !busy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 52.dp)
                                            .testTag("teacher_google_signin_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RoyalBlue,
                                            contentColor = CardWhite
                                        )
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = CardWhite,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(if (isEnrolling) "Saving Permanent Access..." else "Signing in...")
                                        } else {
                                            Text(
                                                text = "Sign in with Google",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedButton(
                                        onClick = launchBrowserGoogleSignIn,
                                        enabled = !busy,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("teacher_google_browser_signin_button"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, RoyalBlue),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RoyalBlue)
                                    ) {
                                        Text(
                                            text = "Sign in via Browser (Any Google Account)",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        errorMessage = null
                                        viewModel.resetPasscodeStep()
                                    },
                                    enabled = !busy
                                ) {
                                    Text("Back to Passcode", color = TextSecondary)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
                DevelopedByFooter()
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
    onSwitchAccount: () -> Unit,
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
                        onClick = onBackToHome,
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

                item(key = "teacher_account_card") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        border = BorderStroke(1.dp, BorderSlate)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = SuccessGreenContainer
                                    ) {
                                        Icon(
                                            imageVector = LucideIcons.ShieldCheck,
                                            contentDescription = null,
                                            tint = SuccessGreen,
                                            modifier = Modifier.padding(8.dp).size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = currentUser?.displayName?.takeIf { it.isNotBlank() }
                                                ?: "Verified Teacher",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!currentUser?.email.isNullOrBlank()) {
                                            Text(
                                                text = currentUser?.email.orEmpty(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SuccessGreenContainer
                                ) {
                                    Text(
                                        text = "Permanent Access",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SuccessGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.switchTeacherAccount(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onComplete = onSwitchAccount
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("switch_teacher_account_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderSlate),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary)
                            ) {
                                Text("Switch Teacher / Sign Out Account")
                            }
                        }
                    }
                }

                syncErrorMessage?.let { syncError ->
                    item(key = "sync_error_banner") {
                        StatusBanner(
                            message = syncError,
                            isError = true,
                            onDismiss = viewModel::clearStatus,
                            showCloudVerifyAction = true,
                            onCloudVerified = {
                                viewModel.ensureSignedInTeacherEnrolled(Firebase.auth.currentUser)
                            }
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

                items(menuOptions, key = { it.section.name }, contentType = { "teacher_option" }) { option ->
                    TeacherOptionCard(
                        option = option,
                        onClick = { onOpenSection(option.section) }
                    )
                }

                item(key = "developed_by_footer") {
                    DevelopedByFooter()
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
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .testTag(option.testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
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
