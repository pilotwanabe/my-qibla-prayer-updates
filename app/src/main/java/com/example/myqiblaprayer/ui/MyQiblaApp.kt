package com.example.myqiblaprayer.ui

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myqiblaprayer.ui.events.EventsScreen
import com.example.myqiblaprayer.ui.prayer.PrayerTimesScreen
import com.example.myqiblaprayer.ui.prayer.WeekScheduleScreen
import com.example.myqiblaprayer.ui.qibla.QiblaScreen
import com.example.myqiblaprayer.ui.qibla.QiblaViewModel
import com.example.myqiblaprayer.ui.settings.MethodSheet
import com.example.myqiblaprayer.ui.theme.LocalAppPalette

private enum class HomeTab(val title: String, val navLabel: String) {
    Prayer("Prayer Times", "Times"),
    Week("7-Day Schedule", "7-Day"),
    Qibla("Qibla Compass", "Qibla"),
    Events("Events", "Events"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyQiblaApp(
    prayerViewModel: PrayerViewModel = viewModel(),
    qiblaViewModel: QiblaViewModel = viewModel(),
) {
    val state by prayerViewModel.uiState.collectAsStateWithLifecycle()
    val updateState by prayerViewModel.updateState.collectAsStateWithLifecycle()
    val colors = LocalAppPalette.current
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(HomeTab.Prayer) }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var requestFinished by rememberSaveable { mutableStateOf(false) }
    var testAfterNotification by remember { mutableStateOf(false) }
    val promptBatteryAfterNotification = remember { mutableStateOf(false) }
    val promptBatteryOnResume = remember { mutableStateOf(false) }

    fun promptUnrestrictedBatteryIfNeeded() {
        if (!isBatteryOptimizationIgnored(context)) {
            requestIgnoreBatteryOptimizations(context)
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (testAfterNotification) {
            testAfterNotification = false
            if (granted) prayerViewModel.testAzan()
        }
        if (promptBatteryAfterNotification.value) {
            promptBatteryAfterNotification.value = false
            promptUnrestrictedBatteryIfNeeded()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        requestFinished = true
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) prayerViewModel.refresh()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, prayerViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    prayerViewModel.onResume()
                    if (promptBatteryOnResume.value) {
                        promptBatteryOnResume.value = false
                        promptUnrestrictedBatteryIfNeeded()
                    }
                }
                Lifecycle.Event.ON_PAUSE -> prayerViewModel.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(prayerViewModel) {
        if (!prayerViewModel.hasLocationPermission()) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    LaunchedEffect(state.latitude, state.longitude, state.altitude) {
        val latitude = state.latitude ?: return@LaunchedEffect
        val longitude = state.longitude ?: return@LaunchedEffect
        qiblaViewModel.updateFix(latitude, longitude, state.altitude)
    }

    val activity = context.findActivity()
    val canAskAgain = activity?.let {
        ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION) ||
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_COARSE_LOCATION)
    } == true
    val permanentDeny = requestFinished && !state.permissionGranted && !canAskAgain

    val requestPermission = {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }
    fun notificationsGranted(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requestExactAlarmIfNeeded(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        if (alarmManager.canScheduleExactAlarms()) return false
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    val openSettings = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(tab.title) },
                actions = {
                    IconButton(onClick = { showSheet = true }) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Settings",
                            tint = colors.accent,
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = colors.primaryInk,
                    actionIconContentColor = colors.accent,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = colors.cardSurface) {
                NavigationBarItem(
                    selected = tab == HomeTab.Prayer,
                    onClick = { tab = HomeTab.Prayer },
                    icon = { Icon(Icons.Filled.Schedule, contentDescription = null) },
                    label = { NavLabel(HomeTab.Prayer.navLabel) },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = tab == HomeTab.Week,
                    onClick = { tab = HomeTab.Week },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { NavLabel(HomeTab.Week.navLabel) },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = tab == HomeTab.Qibla,
                    onClick = { tab = HomeTab.Qibla },
                    icon = { Icon(Icons.Filled.Explore, contentDescription = null) },
                    label = { NavLabel(HomeTab.Qibla.navLabel) },
                    colors = navColors(),
                )
                NavigationBarItem(
                    selected = tab == HomeTab.Events,
                    onClick = { tab = HomeTab.Events },
                    icon = { Icon(Icons.Rounded.Event, contentDescription = null) },
                    label = { NavLabel(HomeTab.Events.navLabel) },
                    colors = navColors(),
                )
            }
        },
    ) { innerPadding ->
        when (tab) {
            HomeTab.Prayer -> PrayerTimesScreen(
                state = state,
                permanentDeny = permanentDeny,
                onAllowLocation = requestPermission,
                onOpenSettings = openSettings,
                onRetry = prayerViewModel::refresh,
                modifier = Modifier.padding(innerPadding),
            )
            HomeTab.Week -> WeekScheduleScreen(
                state = state,
                permanentDeny = permanentDeny,
                onAllowLocation = requestPermission,
                onOpenSettings = openSettings,
                onRetry = prayerViewModel::refresh,
                modifier = Modifier.padding(innerPadding),
            )
            HomeTab.Qibla -> QiblaScreen(
                viewModel = qiblaViewModel,
                permissionGranted = state.permissionGranted,
                loading = state.loading,
                permanentDeny = permanentDeny,
                onAllowLocation = requestPermission,
                onOpenSettings = openSettings,
                modifier = Modifier.padding(innerPadding),
            )
            HomeTab.Events -> EventsScreen(
                modifier = Modifier.padding(innerPadding),
            )
        }
    }

    if (showSheet) {
            ModalBottomSheet(
            onDismissRequest = { showSheet = false },
            containerColor = colors.cardSurface,
            contentColor = colors.primaryInk,
        ) {
            MethodSheet(
                overrideMethodId = state.overrideMethodId,
                authorityLabel = state.authorityLabel,
                azanEnabled = state.azanEnabled,
                theme = state.theme,
                updateState = updateState,
                onSelect = { methodId ->
                    showSheet = false
                    prayerViewModel.setMethodOverride(methodId)
                },
                onThemeChange = prayerViewModel::setTheme,
                onAzanChange = { enabled ->
                    prayerViewModel.setAzanEnabled(enabled)
                    if (enabled) {
                        val openedAlarmSettings = requestExactAlarmIfNeeded()
                        if (!notificationsGranted()) {
                            if (openedAlarmSettings) {
                                promptBatteryOnResume.value = true
                            } else {
                                promptBatteryAfterNotification.value = true
                            }
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else if (openedAlarmSettings) {
                            promptBatteryOnResume.value = true
                        } else {
                            promptUnrestrictedBatteryIfNeeded()
                        }
                    }
                },
                onTestAzan = {
                    if (notificationsGranted()) {
                        prayerViewModel.testAzan()
                    } else {
                        testAfterNotification = true
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onCheckForUpdates = prayerViewModel::checkForUpdates,
                onConfirmUpdate = prayerViewModel::confirmUpdate,
                onDismissUpdate = prayerViewModel::dismissUpdate,
                onAllowInstalls = prayerViewModel::allowInstalls,
            )
        }
    }
}

@Composable
private fun NavLabel(text: String) {
    Text(
        text = text,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        fontSize = 11.sp,
    )
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = LocalAppPalette.current.onAccent,
    selectedTextColor = LocalAppPalette.current.accent,
    unselectedIconColor = LocalAppPalette.current.secondary,
    unselectedTextColor = LocalAppPalette.current.secondary,
    indicatorColor = LocalAppPalette.current.accent,
)

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
