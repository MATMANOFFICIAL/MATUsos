package pl.edu.prz.usos

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import pl.edu.prz.usos.data.local.AppModule
import pl.edu.prz.usos.data.local.ModuleConfig
import pl.edu.prz.usos.data.local.ModulePlacement
import pl.edu.prz.usos.notifications.NotificationHelper
import pl.edu.prz.usos.notifications.UsosSyncWorker
import pl.edu.prz.usos.ui.AppUpdateState
import pl.edu.prz.usos.ui.UsosViewModel
import pl.edu.prz.usos.ui.screens.AccountScreen
import pl.edu.prz.usos.ui.screens.GeneralScheduleScreen
import pl.edu.prz.usos.ui.screens.GradesScreen
import pl.edu.prz.usos.ui.screens.GroupsScreen
import pl.edu.prz.usos.ui.screens.MoreHubScreen
import pl.edu.prz.usos.ui.screens.PersonProfileDialog
import pl.edu.prz.usos.ui.screens.ScheduleScreen
import pl.edu.prz.usos.ui.screens.TestsScreen
import pl.edu.prz.usos.ui.theme.CustomBaseBg
import pl.edu.prz.usos.ui.theme.ThemeMode
import pl.edu.prz.usos.ui.theme.UsosPrzTheme
import pl.edu.prz.usos.wear.WearSyncBridge
import pl.edu.prz.usos.widget.ScheduleWidgetProvider

class MainActivity : ComponentActivity() {

    private val viewModel: UsosViewModel by viewModels()
    private var pendingWidgetPlanOpen by mutableStateOf(false)

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        NotificationHelper.ensureChannels(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !NotificationHelper.hasPermission(this)) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val themePrefs = remember { getSharedPreferences("matusos_theme", Context.MODE_PRIVATE) }
            var themeMode by remember {
                val saved = themePrefs.getString("mode", ThemeMode.SYSTEM.name)
                mutableStateOf(
                    runCatching { ThemeMode.valueOf(saved ?: ThemeMode.SYSTEM.name) }
                        .getOrDefault(ThemeMode.SYSTEM)
                )
            }
            var customBaseBg by remember {
                val saved = themePrefs.getString("custom_bg", CustomBaseBg.DARK.name)
                mutableStateOf(
                    runCatching { CustomBaseBg.valueOf(saved ?: CustomBaseBg.DARK.name) }
                        .getOrDefault(CustomBaseBg.DARK)
                )
            }
            var customHeaderLong by remember {
                mutableLongStateOf(themePrefs.getLong("custom_header", 0xFF0E1D3B))
            }
            var customPrimaryLong by remember {
                mutableLongStateOf(themePrefs.getLong("custom_primary", 0xFFD4A843))
            }
            var customSecondaryLong by remember {
                mutableLongStateOf(themePrefs.getLong("custom_secondary", 0xFF26A69A))
            }
            UsosPrzTheme(
                themeMode = themeMode,
                customBaseBg = customBaseBg,
                customHeader = Color(customHeaderLong),
                customPrimary = Color(customPrimaryLong),
                customSecondary = Color(customSecondaryLong)
            ) {
                val schedule by viewModel.schedule.collectAsState()
                val grades by viewModel.grades.collectAsState()
                val tests by viewModel.tests.collectAsState()
                val unreadGradeIds by viewModel.unreadGradeIds.collectAsState()
                val unreadTestIds by viewModel.unreadTestIds.collectAsState()
                val groups by viewModel.groups.collectAsState()
                val syncInfo by viewModel.syncInfo.collectAsState()
                val isUsosLoggedIn by viewModel.isUsosLoggedIn.collectAsState()
                val selectedDate by viewModel.selectedDate.collectAsState()
                val isSyncing by viewModel.isSyncing.collectAsState()
                val statusMessage by viewModel.statusMessage.collectAsState()
                val selectedGroup by viewModel.selectedGroup.collectAsState()
                val groupDetails by viewModel.groupDetails.collectAsState()
                val isLoadingGroupDetails by viewModel.isLoadingGroupDetails.collectAsState()
                val selectedPersonProfile by viewModel.selectedPersonProfile.collectAsState()
                val isLoadingPersonProfile by viewModel.isLoadingPersonProfile.collectAsState()
                val matchingGeneralTeacher by viewModel.matchingGeneralTeacher.collectAsState()
                val pendingGeneralTeacher by viewModel.pendingGeneralTeacher.collectAsState()
                val gradeDistribution by viewModel.gradeDistribution.collectAsState()
                val isLoadingGradeDistribution by viewModel.isLoadingGradeDistribution.collectAsState()

                val modulesConfig by viewModel.settingsPrefs.modulesConfig.collectAsState()
                val notificationSettings by viewModel.settingsPrefs.notifications.collectAsState()
                val syncSettings by viewModel.settingsPrefs.syncSettings.collectAsState()
                val selectedFaculty by viewModel.settingsPrefs.faculty.collectAsState()
                val lastTestsSyncStatus by viewModel.lastTestsSyncStatus.collectAsState()
                val autoCheckUpdates by viewModel.settingsPrefs.autoCheckUpdates.collectAsState()
                val showUnreadBadges by viewModel.settingsPrefs.showUnreadBadges.collectAsState()
                val hideUngradedTests by viewModel.settingsPrefs.hideUngradedTests.collectAsState()
                val startScreenMode by viewModel.settingsPrefs.startScreenMode.collectAsState()
                val appUpdateState by viewModel.appUpdateState.collectAsState()

                val visibleTabs = remember(modulesConfig) {
                    modulesConfig
                        .filter { it.placement == ModulePlacement.TAB }
                        .map { it.module }
                }
                var activeModule by remember {
                    mutableStateOf(
                        if (pendingWidgetPlanOpen) AppModule.PLAN
                        else viewModel.settingsPrefs.resolveInitialModule(visibleTabs, modulesConfig)
                    )
                }
                LaunchedEffect(pendingWidgetPlanOpen) {
                    if (pendingWidgetPlanOpen) {
                        activeModule = AppModule.PLAN
                        pendingWidgetPlanOpen = false
                    }
                }
                LaunchedEffect(activeModule) {
                    viewModel.settingsPrefs.setLastActiveModule(activeModule)
                }
                LaunchedEffect(visibleTabs) {
                    if (activeModule !in visibleTabs && modulesConfig.none { it.module == activeModule && it.placement == ModulePlacement.TILE }) {
                        activeModule = visibleTabs.firstOrNull() ?: AppModule.ACCOUNT
                    }
                }

                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(statusMessage) {
                    statusMessage?.let { msg ->
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearStatus()
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = activeModule == tab,
                                    onClick = { activeModule = tab },
                                    icon = { Icon(moduleIcon(tab), contentDescription = tab.label) },
                                    alwaysShowLabel = visibleTabs.size <= 5,
                                    label = {
                                        Text(
                                            text = tab.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (activeModule) {
                            AppModule.PLAN -> ScheduleScreen(
                                selectedDate = selectedDate,
                                allEvents = schedule,
                                syncInfo = syncInfo,
                                isRefreshing = isSyncing,
                                onRefresh = viewModel::refreshScheduleOnly,
                                onSelectDate = viewModel::selectDate,
                                onShiftDate = viewModel::shiftDate,
                                onAddManualClass = viewModel::addManualClass,
                                onDeleteEvent = viewModel::deleteScheduleEvent,
                                onOpenGroup = { ev ->
                                    val grp = viewModel.findGroupForEvent(ev)
                                    activeModule = AppModule.GROUPS
                                    if (grp != null) {
                                        viewModel.loadGroupDetails(grp)
                                    } else {
                                        viewModel.notifyGroupNotFound()
                                    }
                                },
                                onOpenLecturer = viewModel::openLecturerProfileByName
                            )
                            AppModule.GENERAL -> GeneralScheduleScreen(
                                selectedFaculty = selectedFaculty,
                                pendingTeacher = pendingGeneralTeacher,
                                onConsumePendingTeacher = viewModel::consumePendingGeneralTeacher,
                                onOpenLecturer = viewModel::openLecturerProfileByName,
                                onImportToSchedule = viewModel::importFromPeiGeneral
                            )
                            AppModule.GROUPS -> GroupsScreen(
                                groups = groups,
                                syncInfo = syncInfo,
                                selectedGroup = selectedGroup,
                                groupDetails = groupDetails,
                                isLoadingDetails = isLoadingGroupDetails,
                                isRefreshing = isSyncing,
                                onRefresh = viewModel::refreshGroupsOnly,
                                onSelectGroup = viewModel::loadGroupDetails,
                                onDismissDetails = viewModel::clearGroupDetails,
                                onSelectPerson = viewModel::loadPersonProfile
                            )
                            AppModule.GRADES -> GradesScreen(
                                grades = grades,
                                syncInfo = syncInfo,
                                gradeDistribution = gradeDistribution,
                                isLoadingDistribution = isLoadingGradeDistribution,
                                isRefreshing = isSyncing,
                                onRefresh = viewModel::refreshGradesOnly,
                                onSelectGrade = viewModel::loadGradeDistribution,
                                onDismissDistribution = viewModel::clearGradeDistribution,
                                unreadGradeIds = unreadGradeIds,
                                showUnreadBadges = showUnreadBadges,
                                onMarkGradesRead = viewModel::markGradesAsRead
                            )
                            AppModule.TESTS -> TestsScreen(
                                tests = tests,
                                syncInfo = syncInfo,
                                isRefreshing = isSyncing,
                                lastSyncDiagnostic = lastTestsSyncStatus,
                                onRefresh = viewModel::refreshTestsOnly,
                                onAddManualTest = viewModel::addManualTest,
                                onDeleteTest = viewModel::deleteTest,
                                unreadTestIds = unreadTestIds,
                                showUnreadBadges = showUnreadBadges,
                                hideUngraded = hideUngradedTests,
                                onToggleHideUngraded = viewModel.settingsPrefs::setHideUngradedTests,
                                onMarkTestsRead = viewModel::markTestsAsRead
                            )
                            AppModule.MORE -> MoreHubScreen(
                                modulesConfig = modulesConfig,
                                authPrefs = viewModel.authPrefs,
                                selectedFaculty = selectedFaculty,
                                repository = viewModel.repository,
                                onSelectPerson = viewModel::loadPersonProfile,
                                onOpenCoreModule = { target -> activeModule = target }
                            )
                            AppModule.ACCOUNT -> AccountScreen(
                                authPrefs = viewModel.authPrefs,
                                isUsosLoggedIn = isUsosLoggedIn,
                                syncInfo = syncInfo,
                                scheduleCount = schedule.size,
                                gradesCount = grades.size,
                                testsCount = tests.size,
                                isSyncing = isSyncing,
                                onStartOAuth = {
                                    viewModel.startOAuth { authUrl ->
                                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                    }
                                },
                                onSyncUsos = viewModel::syncAllFromUsos,
                                onLogoutUsos = viewModel::logoutUsos,
                                onSyncIcal = viewModel::syncFromIcal,
                                onOpenGeneralSchedule = { activeModule = AppModule.GENERAL },
                                onRefreshWidgets = { ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity) },
                                onPinWidget = { pinScheduleWidget() },
                                onClearCache = viewModel::clearLocalCache,
                                themeMode = themeMode,
                                onThemeModeChange = { newMode ->
                                    themeMode = newMode
                                    themePrefs.edit().putString("mode", newMode.name).apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                customBaseBg = customBaseBg,
                                onCustomBaseBgChange = { newBg ->
                                    customBaseBg = newBg
                                    themePrefs.edit().putString("custom_bg", newBg.name).apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                customHeaderLong = customHeaderLong,
                                onCustomHeaderChange = { newColor ->
                                    customHeaderLong = newColor
                                    themePrefs.edit().putLong("custom_header", newColor).apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                customPrimaryLong = customPrimaryLong,
                                onCustomPrimaryChange = { newColor ->
                                    customPrimaryLong = newColor
                                    themePrefs.edit().putLong("custom_primary", newColor).apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                customSecondaryLong = customSecondaryLong,
                                onCustomSecondaryChange = { newColor ->
                                    customSecondaryLong = newColor
                                    themePrefs.edit().putLong("custom_secondary", newColor).apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                onResetCustomColors = {
                                    customBaseBg = CustomBaseBg.DARK
                                    customHeaderLong = 0xFF0E1D3B
                                    customPrimaryLong = 0xFFD4A843
                                    customSecondaryLong = 0xFF26A69A
                                    themePrefs.edit()
                                        .putString("custom_bg", CustomBaseBg.DARK.name)
                                        .putLong("custom_header", 0xFF0E1D3B)
                                        .putLong("custom_primary", 0xFFD4A843)
                                        .putLong("custom_secondary", 0xFF26A69A)
                                        .apply()
                                    ScheduleWidgetProvider.refreshAllWidgets(this@MainActivity)
                                    WearSyncBridge.pushAllToWatch(this@MainActivity)
                                },
                                selectedFaculty = selectedFaculty,
                                onFacultyChange = viewModel.settingsPrefs::setFaculty,
                                modulesConfig = modulesConfig,
                                onSetModulePlacement = viewModel.settingsPrefs::setModulePlacement,
                                onMoveModule = viewModel.settingsPrefs::moveModule,
                                onResetModules = viewModel.settingsPrefs::resetModulesDefault,
                                notificationSettings = notificationSettings,
                                onUpdateNotification = viewModel.settingsPrefs::updateNotification,
                                syncSettings = syncSettings,
                                onUpdateSyncSettings = viewModel::updateSyncSettings,
                                onCheckNotificationsNow = {
                                    UsosSyncWorker.runNow(this@MainActivity)
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Sprawdzanie statusu USOS i zmian w tle...",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                autoCheckUpdates = autoCheckUpdates,
                                onAutoCheckUpdatesChange = viewModel.settingsPrefs::setAutoCheckUpdates,
                                appUpdateState = appUpdateState,
                                onCheckUpdatesNow = { viewModel.checkForAppUpdates(manual = true) },
                                onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                                onRetryInstallUpdate = viewModel::retryInstallDownloadedUpdate,
                                startScreenMode = startScreenMode,
                                onStartScreenModeChange = viewModel.settingsPrefs::setStartScreenMode,
                                showUnreadBadges = showUnreadBadges,
                                onShowUnreadBadgesChange = viewModel.settingsPrefs::setShowUnreadBadges
                            )
                            else -> MoreHubScreen(
                                modulesConfig = listOf(ModuleConfig(activeModule, ModulePlacement.TILE)),
                                authPrefs = viewModel.authPrefs,
                                repository = viewModel.repository,
                                onSelectPerson = viewModel::loadPersonProfile,
                                onOpenCoreModule = { target -> activeModule = target }
                            )
                        }
                    }
                }

                selectedPersonProfile?.let { profile ->
                    PersonProfileDialog(
                        profile = profile,
                        isLoading = isLoadingPersonProfile,
                        matchingGeneralTeacher = matchingGeneralTeacher,
                        onOpenGeneralSchedule = { entry ->
                            viewModel.openTeacherInGeneralSchedule(entry)
                            activeModule = AppModule.GENERAL
                        },
                        onDismiss = viewModel::clearPersonProfile
                    )
                }

                when (val update = appUpdateState) {
                    is AppUpdateState.Available -> if (update.showDialog) {
                        AlertDialog(
                            onDismissRequest = viewModel::dismissUpdateDialog,
                            title = {
                                Text(
                                    "Dostępna aktualizacja ${update.release.tagName}",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            text = {
                                Column(
                                    modifier = Modifier
                                        .heightIn(max = 280.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        update.release.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (update.release.body.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            update.release.body,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            },
                            confirmButton = {
                                Button(onClick = { viewModel.downloadAndInstallUpdate(update.release) }) {
                                    Text("Pobierz i zainstaluj")
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = viewModel::dismissUpdateDialog) {
                                    Text("Później")
                                }
                            }
                        )
                    }
                    else -> Unit
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.reloadFromLocal()
        viewModel.autoSyncOnResume()
        val mode = getSharedPreferences("matusos_theme", Context.MODE_PRIVATE)
            .getString("mode", ThemeMode.SYSTEM.name)
        if (mode == ThemeMode.SYSTEM.name) {
            ScheduleWidgetProvider.refreshAllWidgets(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun pinScheduleWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val provider = ComponentName(this, ScheduleWidgetProvider::class.java)
        if (manager.isRequestPinAppWidgetSupported) {
            manager.requestPinAppWidget(provider, null, null)
        } else {
            Toast.makeText(
                this,
                "Twój launcher nie wspiera automatycznego przypinania — dodaj widżet ręcznie z listy widżetów.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == ScheduleWidgetProvider.ACTION_OPEN_PLAN) {
            pendingWidgetPlanOpen = true
            intent.getStringExtra(ScheduleWidgetProvider.EXTRA_TARGET_DATE_YMD)?.let { ymd ->
                runCatching { java.time.LocalDate.parse(ymd) }.getOrNull()?.let { date ->
                    viewModel.selectDate(date)
                }
            }
            return
        }
        val data = intent.data ?: return
        if (data.scheme == "usosprz" && data.host == "oauth") {
            viewModel.handleOAuthCallback(data)
        }
    }
}

private fun moduleIcon(mod: AppModule) = when (mod) {
    AppModule.PLAN -> Icons.Default.CalendarMonth
    AppModule.GENERAL -> Icons.Default.Groups
    AppModule.GROUPS -> Icons.Default.Class
    AppModule.GRADES -> Icons.Default.Grade
    AppModule.TESTS -> Icons.AutoMirrored.Filled.Assignment
    AppModule.MORE -> Icons.Default.Apps
    AppModule.ACCOUNT -> Icons.Default.Settings
    AppModule.CALENDAR -> Icons.Default.CalendarToday
    AppModule.PAYMENTS -> Icons.Default.Payment
    AppModule.SURVEYS -> Icons.Default.Poll
    AppModule.NEWS -> Icons.Default.Newspaper
    AppModule.COURSES -> Icons.Default.Book
    AppModule.PEOPLE -> Icons.Default.People
    AppModule.BUILDINGS -> Icons.Default.Apartment
    AppModule.BUILDINGS_MAP -> Icons.Default.Map
    AppModule.PROGRAMS -> Icons.Default.School
    AppModule.THESES -> Icons.Default.AccountBalance
}
