package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.ModelSetupBottomSheet
import com.example.ui.navigation.Routes
import com.example.ui.screens.AddStudentScreen
import com.example.ui.screens.AttendanceLogScreen
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.CameraScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.StudentDetailScreen
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocaleManager
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.theme.FaceTrackTheme
import com.example.viewmodel.StudentViewModel
import com.example.viewmodel.UiMessage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val wrapped = LocaleManager.wrapContext(newBase)
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val activeLanguage = remember { LocaleManager.getSelectedLanguage(context) }
            val layoutDirection = if (activeLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                FaceTrackTheme(languageCode = activeLanguage.code) {
                    FaceTrackApp(
                        activeLanguage = activeLanguage,
                        onLanguageSelected = { newLang ->
                            if (newLang != activeLanguage) {
                                LocaleManager.setSelectedLanguage(this@MainActivity, newLang)
                                recreate()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FaceTrackApp(
    activeLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    viewModel: StudentViewModel = viewModel()
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.STUDENTS
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val selectedAction by viewModel.selectedAction.collectAsStateWithLifecycle()
    val scanOutcome by viewModel.scanOutcome.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showModelGuideSheet by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.uiMessages.collect { message ->
            when (message) {
                is UiMessage.Text -> snackbarHostState.showSnackbar(message.text)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.studentSavedEvent.collect {
            navController.popBackStack(Routes.STUDENTS, inclusive = false)
        }
    }

    val navigatePrimary: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(Routes.STUDENTS) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val showPrimaryChrome = currentRoute == Routes.STUDENTS ||
        currentRoute == Routes.ATTENDANCE_LOG ||
        currentRoute == Routes.REPORTS_ADMIN

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp && showPrimaryChrome

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showPrimaryChrome && !useNavigationRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        NavigationBarItem(
                            selected = currentRoute == Routes.STUDENTS,
                            onClick = { navigatePrimary(Routes.STUDENTS) },
                            icon = { Icon(if (currentRoute == Routes.STUDENTS) Icons.Rounded.Group else Icons.Outlined.Group, contentDescription = stringResource(R.string.nav_students)) },
                            label = { Text(stringResource(R.string.nav_students), maxLines = 1) },
                            modifier = Modifier.testTag("nav_students_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.ATTENDANCE_LOG,
                            onClick = { navigatePrimary(Routes.ATTENDANCE_LOG) },
                            icon = { Icon(if (currentRoute == Routes.ATTENDANCE_LOG) Icons.Rounded.History else Icons.Outlined.History, contentDescription = stringResource(R.string.nav_attendance_log)) },
                            label = { Text(stringResource(R.string.nav_attendance_log), maxLines = 1) },
                            modifier = Modifier.testTag("nav_log_tab")
                        )
                        NavigationBarItem(
                            selected = currentRoute == Routes.REPORTS_ADMIN,
                            onClick = { navigatePrimary(Routes.REPORTS_ADMIN) },
                            icon = { Icon(if (currentRoute == Routes.REPORTS_ADMIN) Icons.Rounded.AdminPanelSettings else Icons.Outlined.AdminPanelSettings, contentDescription = stringResource(R.string.nav_reports_admin)) },
                            label = { Text(stringResource(R.string.nav_reports_admin), maxLines = 1) },
                            modifier = Modifier.testTag("nav_reports_tab")
                        )
                    }
                }
            },
            floatingActionButton = {
                if (currentRoute == Routes.STUDENTS) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            viewModel.clearDraft()
                            navController.navigate(Routes.ADD_STUDENT)
                        },
                        icon = { Icon(Icons.Rounded.PersonAdd, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_add_student)) },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_add_student")
                    )
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.padding(top = innerPadding.calculateTopPadding())
                    ) {
                        NavigationRailItem(
                            selected = currentRoute == Routes.STUDENTS,
                            onClick = { navigatePrimary(Routes.STUDENTS) },
                            icon = { Icon(if (currentRoute == Routes.STUDENTS) Icons.Rounded.Group else Icons.Outlined.Group, contentDescription = stringResource(R.string.nav_students)) },
                            label = { Text(stringResource(R.string.nav_students)) }
                        )
                        NavigationRailItem(
                            selected = currentRoute == Routes.ATTENDANCE_LOG,
                            onClick = { navigatePrimary(Routes.ATTENDANCE_LOG) },
                            icon = { Icon(if (currentRoute == Routes.ATTENDANCE_LOG) Icons.Rounded.History else Icons.Outlined.History, contentDescription = stringResource(R.string.nav_attendance_log)) },
                            label = { Text(stringResource(R.string.nav_attendance_log)) }
                        )
                        NavigationRailItem(
                            selected = currentRoute == Routes.REPORTS_ADMIN,
                            onClick = { navigatePrimary(Routes.REPORTS_ADMIN) },
                            icon = { Icon(if (currentRoute == Routes.REPORTS_ADMIN) Icons.Rounded.AdminPanelSettings else Icons.Outlined.AdminPanelSettings, contentDescription = stringResource(R.string.nav_reports_admin)) },
                            label = { Text(stringResource(R.string.nav_reports_admin)) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.STUDENTS,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(Routes.STUDENTS) {
                            HomeScreen(
                                uiState = uiState,
                                activeLanguage = activeLanguage,
                                onOpenLanguagePicker = { showLanguageDialog = true },
                                onSearchQueryChange = viewModel::updateStudentSearchQuery,
                                onPeriodActionSelected = { period, action ->
                                    viewModel.preparePeriodScan(period, action)
                                    navController.navigate(Routes.LIVE_ATTENDANCE)
                                },
                                onStudentClick = { student ->
                                    navController.navigate("${Routes.STUDENT_DETAIL}/${student.id}")
                                },
                                onDeleteStudent = viewModel::deleteStudent,
                                onOpenModelGuide = { showModelGuideSheet = true },
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                        composable(Routes.ATTENDANCE_LOG) {
                            AttendanceLogScreen(
                                uiState = uiState,
                                onFilterChange = viewModel::updateLogFilter,
                                onSearchChange = viewModel::updateLogSearchQuery,
                                onExportCsvToUri = viewModel::exportAttendanceCsvToUri,
                                onExportMarkdownToUri = viewModel::exportMarkdownToUri,
                                onBuildReportText = viewModel::buildManagerReportText,
                                onBuildReportSubject = viewModel::buildReportSubject,
                                onClearToday = viewModel::clearTodayAttendance,
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                        composable(Routes.REPORTS_ADMIN) {
                            ReportsScreen(
                                uiState = uiState,
                                activeLanguage = activeLanguage,
                                onLanguageSelected = onLanguageSelected,
                                onVerifyPin = viewModel::verifyAndUnlockAdmin,
                                onSetPin = viewModel::setAdminPin,
                                onClearPin = viewModel::clearAdminPin,
                                onLockAdmin = viewModel::lockAdmin,
                                onAddPeriod = viewModel::addPeriod,
                                onUpdatePeriod = viewModel::updatePeriod,
                                onDeletePeriod = viewModel::deletePeriod,
                                onStudentClick = { student ->
                                    navController.navigate("${Routes.STUDENT_DETAIL}/${student.id}")
                                },
                                onBuildReportText = viewModel::buildManagerReportText,
                                onBuildReportSubject = viewModel::buildReportSubject,
                                onCreateShareableCsvUri = viewModel::createShareableCsvUri,
                                onCreateShareableMarkdownUri = viewModel::createShareableMarkdownUri,
                                onExportMarkdownToUri = viewModel::exportMarkdownToUri,
                                onSaveSettings = { updated ->
                                    viewModel.updateAdminSettings(showSavedMessage = true) { updated }
                                },
                                onOpenModelGuide = { showModelGuideSheet = true },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                modifier = Modifier.padding(innerPadding)
                            )
                        }
                        composable(Routes.ADD_STUDENT) {
                            AddStudentScreen(
                                draft = draft,
                                isModelAvailable = uiState.isModelAvailable,
                                onNameChange = viewModel::updateDraftName,
                                onRegNumberChange = viewModel::updateDraftRegNumber,
                                onOpenCamera = { navController.navigate(Routes.CAMERA_ENROLL) },
                                onSaveStudent = viewModel::saveStudent,
                                onOpenModelGuide = { showModelGuideSheet = true },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.CAMERA_ENROLL) {
                            CameraScreen(
                                isModelAvailable = uiState.isModelAvailable,
                                autoCaptureDefault = uiState.adminSettings.autoCaptureEnabled,
                                onExtractEmbedding = viewModel::extractEmbeddingFromFace,
                                onFaceCaptured = { embedding, preview ->
                                    viewModel.setCapturedFace(embedding, preview)
                                    navController.popBackStack()
                                },
                                onOpenModelGuide = { showModelGuideSheet = true },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.LIVE_ATTENDANCE) {
                            AttendanceScreen(
                                period = selectedPeriod,
                                action = selectedAction,
                                students = uiState.students,
                                matchThreshold = uiState.adminSettings.matchThreshold,
                                isModelAvailable = uiState.isModelAvailable,
                                soundEnabled = uiState.adminSettings.feedbackSoundEnabled,
                                soundVolumePercent = uiState.adminSettings.feedbackVolumePercent,
                                hapticsEnabled = uiState.adminSettings.hapticsEnabled,
                                livenessEnabled = uiState.adminSettings.livenessCheckEnabled,
                                scanOutcome = scanOutcome,
                                feedbackEvent = viewModel.feedbackEvent,
                                onExtractEmbedding = viewModel::extractEmbeddingFromFace,
                                onFindBestMatch = viewModel::findBestStudentMatch,
                                onFaceMatched = viewModel::onSingleShotFaceMatched,
                                onSpoofSuspectDetected = viewModel::onSpoofSuspectDetected,
                                onNoMatchDetected = viewModel::onNoFaceMatchDetected,
                                onRetryScan = viewModel::clearScanOutcome,
                                onOpenModelGuide = { showModelGuideSheet = true },
                                onNavigateBack = {
                                    viewModel.clearScanOutcome()
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable(
                            route = "${Routes.STUDENT_DETAIL}/{studentId}",
                            arguments = listOf(navArgument("studentId") { type = NavType.LongType })
                        ) { entry ->
                            val studentId = entry.arguments?.getLong("studentId") ?: return@composable
                            val student = uiState.students.find { it.id == studentId } ?: return@composable
                            val ranking = uiState.studentRankings.find { it.student.id == studentId }
                            val records by remember(studentId) {
                                viewModel.observeAttendanceForStudent(studentId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())

                            StudentDetailScreen(
                                student = student,
                                ranking = ranking,
                                records = records,
                                onExportStudentCsv = { uri ->
                                    viewModel.exportStudentCsvToUri(uri, student, records)
                                },
                                onDeleteStudent = { viewModel.deleteStudent(student) },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showModelGuideSheet) {
        ModelSetupBottomSheet(
            isModelAvailable = uiState.isModelAvailable,
            onDismiss = { showModelGuideSheet = false }
        )
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            currentLanguage = activeLanguage,
            onLanguageSelected = { selected ->
                showLanguageDialog = false
                onLanguageSelected(selected)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }
}
