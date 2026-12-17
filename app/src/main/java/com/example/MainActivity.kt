package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.common.ShareCardGenerator
import com.example.core.designsystem.SalahSlTheme
import com.example.core.notifications.PrayerNotificationScheduler
import com.example.core.update.AppUpdateInstallEvent
import com.example.core.update.AppUpdateInstallEventBus
import com.example.core.update.AppUpdateNotifier
import com.example.feature.SalahSlViewModel
import com.example.feature.location.LocationPickerSheet
import com.example.feature.monthly.MonthlyScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.today.TodayScreen
import com.example.feature.tracker.TrackerScreen
import com.example.feature.update.UpdateAvailableSheet
import java.io.File
import java.time.LocalDate

private const val ROUTE_TODAY = "today"
private const val ROUTE_TRACKER = "tracker"
private const val ROUTE_MONTHLY = "monthly"
private const val ROUTE_SETTINGS = "settings"

private enum class NotificationPermissionTarget {
    MASTER,
    POST_ISHA,
    TEST_ALERT,
}

private data class TopLevelDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        route = ROUTE_TODAY,
        labelRes = R.string.nav_today,
        selectedIcon = Icons.Filled.Schedule,
        unselectedIcon = Icons.Outlined.Schedule,
        testTag = "nav_tab_today",
    ),
    TopLevelDestination(
        route = ROUTE_TRACKER,
        labelRes = R.string.nav_tracker,
        selectedIcon = Icons.Filled.CheckCircle,
        unselectedIcon = Icons.Outlined.CheckCircle,
        testTag = "nav_tab_tracker",
    ),
    TopLevelDestination(
        route = ROUTE_MONTHLY,
        labelRes = R.string.nav_monthly,
        selectedIcon = Icons.Filled.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth,
        testTag = "nav_tab_monthly",
    ),
    TopLevelDestination(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
)

class MainActivity : ComponentActivity() {
    private var pendingOpenUpdateSheet by mutableStateOf(false)
    private var pendingOpenTrackerDate by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingOpenUpdateSheet =
            intent?.getBooleanExtra(AppUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false) == true
        if (intent?.getBooleanExtra(PrayerNotificationScheduler.EXTRA_OPEN_TRACKER_TAB, false) == true) {
            pendingOpenTrackerDate = intent?.getStringExtra(PrayerNotificationScheduler.EXTRA_TRACKER_TARGET_DATE)
                ?: ""
        }
        val container = (application as SalahSlApplication).container

        setContent {
            val viewModel: SalahSlViewModel = viewModel(
                factory = SalahSlViewModel.Factory(container),
            )
            val userPrefs by viewModel.userPrefs.collectAsStateWithLifecycle()

            SalahSlTheme(themeMode = userPrefs.themeMode) {
                SalahSlAppShell(
                    viewModel = viewModel,
                    container = container,
                    openUpdateSheetRequested = pendingOpenUpdateSheet,
                    onConsumeOpenUpdateSheet = { pendingOpenUpdateSheet = false },
                    openTrackerTargetDateRequested = pendingOpenTrackerDate,
                    onConsumeOpenTrackerTab = { pendingOpenTrackerDate = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(AppUpdateNotifier.EXTRA_OPEN_UPDATE_SHEET, false)) {
            pendingOpenUpdateSheet = true
        }
        if (intent.getBooleanExtra(PrayerNotificationScheduler.EXTRA_OPEN_TRACKER_TAB, false)) {
            pendingOpenTrackerDate = intent.getStringExtra(PrayerNotificationScheduler.EXTRA_TRACKER_TARGET_DATE)
                ?: ""
        }
    }
}

@Composable
private fun SalahSlAppShell(
    viewModel: SalahSlViewModel,
    container: AppContainer,
    openUpdateSheetRequested: Boolean,
    onConsumeOpenUpdateSheet: () -> Unit,
    openTrackerTargetDateRequested: String?,
    onConsumeOpenTrackerTab: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = SalahSlTheme.colors

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val todayState by viewModel.todayUiState.collectAsStateWithLifecycle()
    val trackerState by viewModel.trackerUiState.collectAsStateWithLifecycle()
    val monthlyState by viewModel.monthlyUiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsUiState.collectAsStateWithLifecycle()
    val updateState by viewModel.appUpdateUiState.collectAsStateWithLifecycle()
    val pendingInstallApkPath by viewModel.pendingInstallApkPath.collectAsStateWithLifecycle()
    val locations by viewModel.locations.collectAsStateWithLifecycle()
    val gpsFeedbackMessage by viewModel.gpsFeedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showLocationPicker by rememberSaveable { mutableStateOf(false) }
    var pendingPermissionTarget by remember { mutableStateOf(NotificationPermissionTarget.MASTER) }

    // Foreground location permission launcher (accepts either Precise or Approximate)
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            container.locationHelper.hasAnyLocationPermission()
        if (granted) {
            viewModel.detectLocationWithGps()
        } else {
            viewModel.onGpsPermissionDenied()
        }
    }

    // Android 13+ notification permission launcher scoped to whichever feature requested it
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshSystemNotificationCapabilities()
        when (pendingPermissionTarget) {
            NotificationPermissionTarget.MASTER -> viewModel.setNotificationsMasterEnabled(granted)
            NotificationPermissionTarget.POST_ISHA -> viewModel.setPostIshaReminderEnabled(granted)
            NotificationPermissionTarget.TEST_ALERT -> viewModel.sendTestNotification()
        }
    }

    // Unknown-sources install permission launcher (API 26+)
    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        viewModel.onUnknownSourcesPermissionReturned()
    }

    // Open in-app update sheet when user taps the system update notification
    LaunchedEffect(openUpdateSheetRequested) {
        if (openUpdateSheetRequested) {
            onConsumeOpenUpdateSheet()
            viewModel.openUpdateSheet()
        }
    }

    // Open Tracker tab on the intended date when user taps the post-Isha reminder notification
    LaunchedEffect(openTrackerTargetDateRequested) {
        val rawDate = openTrackerTargetDateRequested ?: return@LaunchedEffect
        onConsumeOpenTrackerTab()
        runCatching { LocalDate.parse(rawDate) }.getOrNull()?.let { target ->
            viewModel.selectTrackerDate(target)
        }
        navController.navigate(ROUTE_TRACKER) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Surface PackageInstaller session failure events cleanly inside the update sheet
    LaunchedEffect(Unit) {
        AppUpdateInstallEventBus.events.collect { event ->
            when (event) {
                is AppUpdateInstallEvent.Failed -> viewModel.onInstallLaunchFailed(event.message)
                AppUpdateInstallEvent.Cancelled,
                AppUpdateInstallEvent.Succeeded,
                -> Unit
            }
        }
    }

    // Install verified APK via Android's PackageInstaller Session API (prevents third-party apps
    // like SHAREit from hijacking generic ACTION_VIEW intents), falling back to a system-pinned
    // ACTION_INSTALL_PACKAGE intent if needed.
    LaunchedEffect(pendingInstallApkPath) {
        val path = pendingInstallApkPath ?: return@LaunchedEffect
        viewModel.consumePendingInstallApkPath()
        val apkFile = File(path)
        if (!apkFile.exists()) {
            viewModel.onInstallLaunchFailed("Verified APK file is no longer available. Please retry download.")
            return@LaunchedEffect
        }
        val sessionResult = container.appUpdateManager.installApkViaPackageInstaller(apkFile)
        if (sessionResult.isFailure) {
            val fallbackLaunched = runCatching {
                context.startActivity(container.appUpdateManager.buildInstallIntent(apkFile))
            }.isSuccess
            if (!fallbackLaunched) {
                viewModel.onInstallLaunchFailed(
                    sessionResult.exceptionOrNull()?.message
                        ?: "Could not open Android package installer on this device.",
                )
            }
        }
    }

    // Surface GPS detection success confirmation on whichever tab is active
    LaunchedEffect(gpsFeedbackMessage) {
        val msg = gpsFeedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = msg,
            duration = SnackbarDuration.Short,
        )
        viewModel.consumeGpsFeedbackMessage()
    }

    // Surface GPS failure on non-Today tabs (Today tab already displays the rich GpsFailureNoticeBanner)
    val isOnTodayTab = currentDestination?.hierarchy?.any { it.route == ROUTE_TODAY } != false
    LaunchedEffect(todayState.gpsFailure, isOnTodayTab) {
        val failure = todayState.gpsFailure
        if (failure != null && !isOnTodayTab) {
            val result = snackbarHostState.showSnackbar(
                message = "${failure.title}. ${failure.message}",
                actionLabel = "Choose",
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                showLocationPicker = true
            }
        }
    }

    // Refresh rolling 10-day alarms and system permission capabilities whenever returning to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val triggerGpsFlow: () -> Unit = {
        if (container.locationHelper.hasAnyLocationPermission()) {
            viewModel.detectLocationWithGps()
        } else {
            locationPermissionLauncher.launch(container.locationHelper.requiredPermissions())
        }
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
        if (route == ROUTE_MONTHLY) {
            viewModel.ensureCurrentMonthLoadedForTab()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = colors.background,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = colors.popover,
                        contentColor = colors.foreground,
                        actionColor = colors.accent,
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    Column {
                        HorizontalDivider(color = colors.border, thickness = 0.75.dp)
                        NavigationBar(
                            containerColor = colors.card,
                            contentColor = colors.foreground,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                            ),
                        ) {
                            TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(dest.route) },
                                    modifier = Modifier.testTag(dest.testTag),
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.accent,
                                        selectedTextColor = colors.accent,
                                        indicatorColor = colors.accentFill,
                                        unselectedIconColor = colors.mutedForeground,
                                        unselectedTextColor = colors.mutedForeground,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = colors.card,
                        contentColor = colors.foreground,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                modifier = Modifier.testTag(dest.testTag),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(dest.labelRes),
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.accent,
                                    selectedTextColor = colors.accent,
                                    indicatorColor = colors.accentFill,
                                    unselectedIconColor = colors.mutedForeground,
                                    unselectedTextColor = colors.mutedForeground,
                                ),
                            )
                        }
                    }
                    VerticalDivider(color = colors.border, thickness = 1.dp)
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_TODAY,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    composable(ROUTE_TODAY) {
                        TodayScreen(
                            state = todayState,
                            formatter = viewModel.formatter,
                            timeEngine = container.timeEngine,
                            onOpenLocationPicker = { showLocationPicker = true },
                            onRequestGpsDetect = triggerGpsFlow,
                            onDismissGpsFailure = { viewModel.dismissGpsFailure() },
                            onOpenAppSettings = { openAppSettings(context) },
                            onOpenLocationSettings = { openLocationSettings(context) },
                            onToggleTimeFormat = { viewModel.setTimeFormat(it) },
                            onCopyDayTimes = { text -> copyToClipboard(context, text) },
                            onShareDayTimes = { text -> sharePlainText(context, text) },
                            onShareDayCard = { schedule ->
                                ShareCardGenerator.sharePrayerCard(
                                    context = context,
                                    locationName = todayState.userPrefs.displayLocationName,
                                    districtBadge = todayState.userPrefs.resolutionBadge,
                                    schedule = schedule,
                                    format = todayState.userPrefs.timeFormat,
                                    formatter = viewModel.formatter,
                                )
                            },
                            onRetrySync = { viewModel.refreshToday(force = true) },
                            onBrowseMonthlyArchive = { navigateToTab(ROUTE_MONTHLY) },
                            onSetPrayerLogStatus = { slot, status ->
                                viewModel.setPrayerLogStatus(todayState.todayDate, slot, status)
                            },
                            onOpenTrackerTab = { navigateToTab(ROUTE_TRACKER) },
                        )
                    }

                    composable(ROUTE_TRACKER) {
                        TrackerScreen(
                            state = trackerState,
                            formatter = viewModel.formatter,
                            onSetPrayerLogStatus = { date, slot, status ->
                                viewModel.setPrayerLogStatus(date, slot, status)
                            },
                            onSelectDate = { date -> viewModel.selectTrackerDate(date) },
                            onStepDate = { delta -> viewModel.stepTrackerDate(delta) },
                            onJumpToToday = { viewModel.jumpTrackerToToday() },
                            onStepWeek = { delta -> viewModel.stepTrackerWeek(delta) },
                            onStepMonth = { delta -> viewModel.stepTrackerMonth(delta) },
                            onSelectReportTab = { tab -> viewModel.setTrackerReportTab(tab) },
                        )
                    }

                    composable(ROUTE_MONTHLY) {
                        MonthlyScreen(
                            state = monthlyState,
                            formatter = viewModel.formatter,
                            onOpenLocationPicker = { showLocationPicker = true },
                            onSelectMonth = { y, m -> viewModel.selectMonth(y, m) },
                            onStepMonth = { delta -> viewModel.stepMonth(delta) },
                            onJumpToCurrentMonth = { viewModel.jumpToCurrentMonth() },
                            onRetrySync = { viewModel.retryMonthlySync() },
                            onOpenPdf = { url -> openExternalUrl(context, url) },
                            onCopyRowTimes = { text -> copyToClipboard(context, text) },
                            onShareRowCard = { schedule ->
                                ShareCardGenerator.sharePrayerCard(
                                    context = context,
                                    locationName = monthlyState.userPrefs.displayLocationName,
                                    districtBadge = monthlyState.userPrefs.resolutionBadge,
                                    schedule = schedule,
                                    format = monthlyState.userPrefs.timeFormat,
                                    formatter = viewModel.formatter,
                                )
                            },
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        SettingsScreen(
                            state = settingsState,
                            currentYear = todayState.todayDate.year,
                            formatter = viewModel.formatter,
                            onSetTimeFormat = { viewModel.setTimeFormat(it) },
                            onSetThemeMode = { viewModel.setThemeMode(it) },
                            onToggleMasterNotifications = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !container.notificationScheduler.hasNotificationPermission()
                                ) {
                                    pendingPermissionTarget = NotificationPermissionTarget.MASTER
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotificationsMasterEnabled(enable)
                                }
                            },
                            onTogglePrayerSlot = { slot, enabled -> viewModel.togglePrayerAlertSlot(slot, enabled) },
                            onSetPreAlertMinutes = { mins -> viewModel.setPreAlertMinutes(mins) },
                            onSetSoundStyle = { style -> viewModel.setNotificationSoundStyle(style) },
                            onSendTestAlert = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !container.notificationScheduler.hasNotificationPermission()
                                ) {
                                    pendingPermissionTarget = NotificationPermissionTarget.TEST_ALERT
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.sendTestNotification()
                                }
                            },
                            onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
                            onSyncFullYear = { viewModel.syncFullYearOffline(todayState.todayDate.year) },
                            onRefreshHealth = { viewModel.refreshApiHealth() },
                            onOpenAcjuWeb = { openExternalUrl(context, "https://salahsl.vercel.app/") },
                            updateState = updateState,
                            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                            onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                            canPinWidget = com.example.feature.widget.SalahSlWidgetUpdater.isPinSupported(context),
                            onPinWidget = { com.example.feature.widget.SalahSlWidgetUpdater.requestPinWidget(context) },
                            onTogglePostIshaReminder = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !container.notificationScheduler.hasNotificationPermission()
                                ) {
                                    pendingPermissionTarget = NotificationPermissionTarget.POST_ISHA
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setPostIshaReminderEnabled(enable)
                                }
                            },
                            onSetPostIshaDelayMinutes = { mins -> viewModel.setPostIshaReminderDelayMinutes(mins) },
                            onClearPrayerHistory = { viewModel.clearAllPrayerHistory() },
                        )
                    }
                }
            }
        }
    }

    if (showLocationPicker) {
        LocationPickerSheet(
            locations = locations,
            selectedSlug = todayState.userPrefs.slug,
            isGpsDetecting = todayState.isGpsDetecting,
            onSelectLocation = { viewModel.selectLocation(it) },
            onUseGps = triggerGpsFlow,
            onDismiss = { showLocationPicker = false },
        )
    }

    val activeManifest = updateState.activeManifest
    if (updateState.showUpdateSheet && activeManifest != null) {
        UpdateAvailableSheet(
            state = updateState,
            manifest = activeManifest,
            onStartDownload = { viewModel.startUpdateDownload() },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onOpenUnknownSources = {
                runCatching {
                    unknownSourcesLauncher.launch(container.appUpdateManager.buildUnknownSourcesIntent())
                }
            },
            onInstallNow = { viewModel.requestInstallVerifiedApk() },
            onRemindLater = { viewModel.dismissUpdateSheet(rememberDismissal = true) },
            onDismiss = { viewModel.dismissUpdateSheet(rememberDismissal = false) },
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("SalahSL Prayer Times", text))
}

private fun sharePlainText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "SalahSL Sri Lanka Prayer Times")
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, "Share prayer times"))
    }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
    }
    runCatching { context.startActivity(intent) }
}

private fun openLocationSettings(context: Context) {
    runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        runCatching { context.startActivity(intent) }
    }
}
