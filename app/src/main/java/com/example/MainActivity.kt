package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.PasscodeTeacherAccessGate
import com.example.data.SchoolRepository
import com.example.data.StudentPreferencesStore
import com.example.data.TeacherSessionStore
import com.example.data.authStateFlow
import com.example.model.SchoolClasses
import com.example.model.SchoolSection
import com.example.notifications.NotificationHelper
import com.example.ui.components.AppUpdateDialog
import com.example.ui.screens.LandingScreen
import com.example.ui.screens.ManageAnnouncementsScreen
import com.example.ui.screens.ManageAttendanceScreen
import com.example.ui.screens.ManageDiaryScreen
import com.example.ui.screens.ManageNotesScreen
import com.example.ui.screens.ManageResultsScreen
import com.example.ui.screens.ManageSyllabusScreen
import com.example.ui.screens.ManageTestSchedulesScreen
import com.example.ui.screens.StudentDashboardScreen
import com.example.ui.screens.StudentSectionDetailScreen
import com.example.ui.screens.TeacherDashboardScreen
import com.example.ui.screens.TeacherPasswordScreen
import com.example.ui.theme.SaqibSchoolTheme
import com.example.ui.viewmodel.StudentViewModel
import com.example.ui.viewmodel.TeacherViewModel
import com.example.ui.viewmodel.UpdateViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

object AppRoutes {
    const val LANDING = "landing"
    const val STUDENT_DASHBOARD = "student_dashboard"
    const val STUDENT_DETAIL = "student_detail/{section}/{className}"
    const val TEACHER_PASSWORD = "teacher_password"
    const val TEACHER_DASHBOARD = "teacher_dashboard"
    const val TEACHER_MANAGE = "teacher_manage/{section}"

    fun studentDetail(section: SchoolSection, className: String): String =
        "student_detail/${section.name}/${Uri.encode(className)}"

    fun teacherManage(section: SchoolSection): String =
        "teacher_manage/${section.name}"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureNotificationChannel(this)
        val openStudentPanel = intent?.getBooleanExtra("open_student_panel", false) == true
        setContent {
            SaqibSchoolTheme {
                SaqibSchoolApp(openStudentPanel = openStudentPanel)
            }
        }
    }
}

@Composable
fun SaqibSchoolApp(openStudentPanel: Boolean = false) {
    val context = LocalContext.current
    val sharedRepository = remember(context.applicationContext) {
        SchoolRepository(context.applicationContext)
    }

    val navController = rememberNavController()
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val studentViewModel: StudentViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                StudentViewModel(
                    repository = sharedRepository,
                    preferencesStore = StudentPreferencesStore(app)
                )
            }
        }
    )

    val teacherViewModel: TeacherViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                TeacherViewModel(
                    repository = sharedRepository,
                    accessGate = PasscodeTeacherAccessGate(),
                    sessionStore = TeacherSessionStore(app)
                )
            }
        }
    )

    val updateViewModel: UpdateViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                UpdateViewModel(app)
            }
        }
    )

    LaunchedEffect(Unit) {
        updateViewModel.checkOnceOnAppLaunch()
    }

    LaunchedEffect(openStudentPanel) {
        if (openStudentPanel) {
            navController.navigate(AppRoutes.STUDENT_DASHBOARD) {
                launchSingleTop = true
            }
        }
    }

    val isInitialAppLoading by studentViewModel.isInitialAppLoading.collectAsStateWithLifecycle()
    val availableRelease by updateViewModel.availableReleaseBanner.collectAsStateWithLifecycle()
    val showUpdateDialog by updateViewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val updateState by updateViewModel.updateState.collectAsStateWithLifecycle()
    val configuredRepo by updateViewModel.configuredRepo.collectAsStateWithLifecycle()

    val enrolledTeacherUid by teacherViewModel.enrolledTeacherUid.collectAsStateWithLifecycle()
    val isTeacherUnlocked = currentUser != null &&
        (enrolledTeacherUid == currentUser?.uid || teacherViewModel.isPermanentlyUnlockedFor(currentUser))

    NavHost(
        navController = navController,
        startDestination = AppRoutes.LANDING
    ) {
        composable(AppRoutes.LANDING) {
            LandingScreen(
                isInitialAppLoading = isInitialAppLoading,
                availableRelease = availableRelease,
                currentVersionLabel = updateViewModel.currentVersionLabel,
                onOpenUpdatesClick = updateViewModel::openUpdateDialogAndCheck,
                onTeacherPanelClick = {
                    if (isTeacherUnlocked) {
                        navController.navigate(AppRoutes.TEACHER_DASHBOARD)
                    } else {
                        navController.navigate(AppRoutes.TEACHER_PASSWORD)
                    }
                },
                onStudentPanelClick = {
                    navController.navigate(AppRoutes.STUDENT_DASHBOARD)
                }
            )
        }

        composable(AppRoutes.STUDENT_DASHBOARD) {
            StudentDashboardScreen(
                viewModel = studentViewModel,
                onBack = { navController.popBackStack() },
                onOpenClassSection = { section, className ->
                    navController.navigate(AppRoutes.studentDetail(section, className))
                }
            )
        }

        composable(
            route = AppRoutes.STUDENT_DETAIL,
            arguments = listOf(
                navArgument("section") { type = NavType.StringType },
                navArgument("className") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val sectionName = backStackEntry.arguments?.getString("section")
            val className = backStackEntry.arguments?.getString("className")?.let(Uri::decode)
                ?: SchoolClasses.classes.first()
            val section = SchoolSection.entries.firstOrNull { it.name == sectionName }
                ?: SchoolSection.ATTENDANCE

            StudentSectionDetailScreen(
                section = section,
                initialClass = className,
                viewModel = studentViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.TEACHER_PASSWORD) {
            TeacherPasswordScreen(
                currentUser = currentUser,
                viewModel = teacherViewModel,
                onUnlocked = {
                    navController.navigate(AppRoutes.TEACHER_DASHBOARD) {
                        popUpTo(AppRoutes.TEACHER_PASSWORD) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(AppRoutes.TEACHER_DASHBOARD) {
            if (!isTeacherUnlocked) {
                TeacherPasswordScreen(
                    currentUser = currentUser,
                    viewModel = teacherViewModel,
                    onUnlocked = {},
                    onBack = { navController.popBackStack() }
                )
            } else {
                TeacherDashboardScreen(
                    currentUser = currentUser,
                    viewModel = teacherViewModel,
                    onOpenSection = { section ->
                        navController.navigate(AppRoutes.teacherManage(section))
                    },
                    onSwitchAccount = {
                        navController.navigate(AppRoutes.TEACHER_PASSWORD) {
                            popUpTo(AppRoutes.TEACHER_DASHBOARD) { inclusive = true }
                        }
                    },
                    onBackToHome = {
                        navController.popBackStack(AppRoutes.LANDING, inclusive = false)
                    }
                )
            }
        }

        composable(
            route = AppRoutes.TEACHER_MANAGE,
            arguments = listOf(navArgument("section") { type = NavType.StringType })
        ) { backStackEntry ->
            val sectionName = backStackEntry.arguments?.getString("section")
            val section = SchoolSection.entries.firstOrNull { it.name == sectionName }
                ?: SchoolSection.ANNOUNCEMENTS
            val onBack: () -> Unit = { navController.popBackStack() }

            if (!isTeacherUnlocked) {
                TeacherPasswordScreen(
                    currentUser = currentUser,
                    viewModel = teacherViewModel,
                    onUnlocked = {},
                    onBack = onBack
                )
            } else {
                when (section) {
                    SchoolSection.ANNOUNCEMENTS ->
                        ManageAnnouncementsScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.ATTENDANCE ->
                        ManageAttendanceScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.DIARY ->
                        ManageDiaryScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.TEST_SCHEDULES ->
                        ManageTestSchedulesScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.SYLLABUS ->
                        ManageSyllabusScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.RESULTS ->
                        ManageResultsScreen(currentUser, teacherViewModel, onBack)
                    SchoolSection.NOTES ->
                        ManageNotesScreen(currentUser, teacherViewModel, onBack)
                }
            }
        }
    }

    if (showUpdateDialog) {
        AppUpdateDialog(
            updateState = updateState,
            configuredRepo = configuredRepo,
            currentVersionLabel = updateViewModel.currentVersionLabel,
            viewModel = updateViewModel,
            onDismiss = updateViewModel::dismissDialog
        )
    }
}
