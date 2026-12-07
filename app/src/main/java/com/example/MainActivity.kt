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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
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
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.core.designsystem.SalahSlTheme
import com.example.feature.SalahSlViewModel
import com.example.feature.location.LocationPickerSheet
import com.example.feature.monthly.MonthlyScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.today.TodayScreen

private const val ROUTE_TODAY = "today"
private const val ROUTE_MONTHLY = "monthly"
private const val ROUTE_SETTINGS = "settings"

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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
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
                )
            }
        }
    }
}

@Composable
private fun SalahSlAppShell(
    viewModel: SalahSlViewModel,
    container: AppContainer,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = SalahSlTheme.colors

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val todayState by viewModel.todayUiState.collectAsStateWithLifecycle()
    val monthlyState by viewModel.monthlyUiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsUiState.collectAsStateWithLifecycle()
    val locations by viewModel.locations.collectAsStateWithLifecycle()

    var showLocationPicker by rememberSaveable { mutableStateOf(false) }
    var firstLaunchGpsDispatched by rememberSaveable { mutableStateOf(false) }

    // Foreground coarse location permission launcher
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.detectLocationWithGps()
        } else {
            viewModel.onGpsPermissionDenied()
        }
    }

    // Android 13+ notification permission launcher
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshSystemNotificationCapabilities()
        if (granted) {
            viewModel.setNotificationsMasterEnabled(true)
        } else {
            viewModel.setNotificationsMasterEnabled(false)
        }
    }

    // Prompt GPS detection immediately once on very first launch (never nags on subsequent launches)
    LaunchedEffect(todayState.userPrefs.hasPromptedInitialGps) {
        if (!todayState.userPrefs.hasPromptedInitialGps && !firstLaunchGpsDispatched) {
            firstLaunchGpsDispatched = true
            if (container.locationHelper.hasCoarseLocationPermission()) {
                viewModel.detectLocationWithGps()
            } else {
                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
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
        if (container.locationHelper.hasCoarseLocationPermission()) {
            viewModel.detectLocationWithGps()
        } else {
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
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
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    Box {
                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                        NavigationBar(
                            containerColor = colors.card,
                            contentColor = colors.foreground,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars,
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
                                        Text(text = stringResource(dest.labelRes))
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
                                label = { Text(stringResource(dest.labelRes)) },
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
                            onRetrySync = { viewModel.refreshToday(force = true) },
                            onBrowseMonthlyArchive = { navigateToTab(ROUTE_MONTHLY) },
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
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.sendTestNotification()
                                }
                            },
                            onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
                            onSyncFullYear = { viewModel.syncFullYearOffline(todayState.todayDate.year) },
                            onRefreshHealth = { viewModel.refreshApiHealth() },
                            onOpenAcjuWeb = { openExternalUrl(context, "https://salahsl.vercel.app/") },
                            canPinWidget = com.example.feature.widget.SalahSlWidgetUpdater.isPinSupported(context),
                            onPinWidget = { com.example.feature.widget.SalahSlWidgetUpdater.requestPinWidget(context) },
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
