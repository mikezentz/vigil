package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.model.NotificationDetailPayload
import com.example.domain.model.ThreatDomain
import com.example.ui.components.HazardDetailSheet
import com.example.ui.components.LocationPickerSheet
import com.example.ui.screens.AgiProgressScreen
import com.example.ui.screens.EnvironmentScreen
import com.example.ui.screens.HazardsFeedScreen
import com.example.ui.screens.LocationSetupScreen
import com.example.ui.screens.NotificationDetailScreen
import com.example.ui.screens.OfflineTerrainMapScreen
import com.example.ui.screens.OverviewRadarScreen
import com.example.ui.screens.ReferenceHubScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.viewmodel.SituationalScreenStatus
import com.example.ui.viewmodel.SituationalViewModel

const val ROUTE_OVERVIEW = "overview"
const val ROUTE_HAZARDS = "hazards"
const val ROUTE_MAPS = "maps"
const val ROUTE_REFERENCE = "reference"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_ENVIRONMENT = "environment"
const val ROUTE_AGI = "agi_watch"
const val ROUTE_NOTIFICATION_DETAIL = "notification_detail"

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopDestinations = listOf(
    NavDestinationItem(ROUTE_OVERVIEW, "Radar", Icons.Rounded.Radar, Icons.Outlined.Radar),
    NavDestinationItem(ROUTE_HAZARDS, "Hazards", Icons.Rounded.WarningAmber, Icons.Outlined.WarningAmber),
    NavDestinationItem(ROUTE_MAPS, "Maps", Icons.Rounded.Map, Icons.Outlined.Map),
    NavDestinationItem(ROUTE_REFERENCE, "Reference", Icons.Rounded.MedicalServices, Icons.Outlined.MedicalServices),
    NavDestinationItem(ROUTE_SETTINGS, "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
)

@Composable
fun VigilApp(viewModel: SituationalViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setAppInForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OVERVIEW

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            grants[Manifest.permission.BLUETOOTH_SCAN] == true
        } else {
            grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        }
        viewModel.onBluetoothPermissionResult(granted)
    }

    val requestLocationPermission = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }

    val requestNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.onNotificationPermissionResult(true)
        }
    }

    val requestBluetoothPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            bluetoothPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            )
        } else {
            requestLocationPermission()
        }
    }

    var askedNotifOnce by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.snapshot != null) {
        if (uiState.snapshot != null && !askedNotifOnce && !uiState.hasNotificationPermission) {
            askedNotifOnce = true
            requestNotificationPermission()
        }
    }

    val navigateTopTab: (String) -> Unit = { route ->
        if (route == ROUTE_REFERENCE && currentRoute == ROUTE_REFERENCE) {
            viewModel.selectReferenceSection(null)
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(uiState.pendingNotificationRouteTrigger, uiState.snapshot != null) {
        if (uiState.pendingNotificationRouteTrigger > 0L &&
            uiState.snapshot != null &&
            uiState.activeNotificationDetail != null
        ) {
            viewModel.consumePendingNotificationNavigation()
            navController.navigate(ROUTE_NOTIFICATION_DETAIL) {
                launchSingleTop = true
            }
        }
    }

    val hazardCount = uiState.snapshot?.hazards?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp && uiState.snapshot != null

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail && uiState.snapshot != null) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopTab(dest.route) },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        hazardCount = hazardCount
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        TopDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopTab(dest.route) },
                                icon = {
                                    DestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        hazardCount = hazardCount
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag("rail_${dest.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    val snapshot = uiState.snapshot
                    val preSnapshotDetail = uiState.activeNotificationDetail
                    when {
                        snapshot == null && preSnapshotDetail != null -> {
                            NotificationDetailScreen(
                                payload = preSnapshotDetail,
                                snapshot = null,
                                preferences = uiState.preferences,
                                counterTrackingState = uiState.counterTrackingState,
                                isRefreshing = uiState.isRefreshing,
                                hasNotificationPermission = uiState.hasNotificationPermission,
                                onBackClick = { viewModel.dismissNotificationDetail() },
                                onRefreshClick = { viewModel.refreshNow() },
                                onSelectHazard = { viewModel.openNotificationHazardDetail(it) },
                                onOpenDomainFeed = { domain ->
                                    viewModel.selectDomain(domain)
                                    viewModel.dismissNotificationDetail()
                                },
                                onOpenOfflineMap = { viewModel.dismissNotificationDetail() },
                                onOpenEnvironment = { viewModel.dismissNotificationDetail() },
                                onOpenSettings = { viewModel.dismissNotificationDetail() },
                                onTestSirenAlert = { viewModel.testSirenAlert() },
                                onWhitelistTrackerHazard = { hazard ->
                                    viewModel.whitelistHazard(hazard)
                                    viewModel.dismissNotificationDetail()
                                },
                                onBlacklistTrackerHazard = { hazard ->
                                    viewModel.blacklistHazard(hazard)
                                }
                            )
                        }
                        uiState.status is SituationalScreenStatus.NeedsLocation && snapshot == null -> {
                            LocationSetupScreen(
                                onRequestLocationPermission = requestLocationPermission,
                                onOpenLocationSearch = { viewModel.setLocationSheetOpen(true) }
                            )
                        }
                        uiState.status is SituationalScreenStatus.Loading && snapshot == null -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = "Loading live conditions & open-source hazard feeds...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        uiState.status is SituationalScreenStatus.Error && snapshot == null -> {
                            val errMsg = (uiState.status as SituationalScreenStatus.Error).message
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "Connection error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = "Live Feeds Unavailable",
                                    style = MaterialTheme.typography.headlineSmall
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = errMsg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(18.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Button(
                                        onClick = { viewModel.refreshNow() },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Retry")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.setLocationSheetOpen(true) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Pick City")
                                    }
                                }
                            }
                        }
                        snapshot != null -> {
                            NavHost(
                                navController = navController,
                                startDestination = ROUTE_OVERVIEW
                            ) {
                                composable(ROUTE_OVERVIEW) {
                                    OverviewRadarScreen(
                                        snapshot = snapshot,
                                        useImperial = uiState.preferences.useImperial,
                                        syncIntervalMinutes = uiState.preferences.syncIntervalMinutes,
                                        isRefreshing = uiState.isRefreshing,
                                        counterTrackingState = uiState.counterTrackingState,
                                        onRefreshClick = { viewModel.refreshNow() },
                                        onLocationClick = { viewModel.setLocationSheetOpen(true) },
                                        onHazardClick = { viewModel.openHazardDetail(it) },
                                        onDomainClick = { domain ->
                                            if (domain == ThreatDomain.AGI_SI) {
                                                navController.navigate(ROUTE_AGI)
                                            } else {
                                                viewModel.selectDomain(domain)
                                                navigateTopTab(ROUTE_HAZARDS)
                                            }
                                        },
                                        onViewAllHazards = {
                                            viewModel.selectDomain(null)
                                            navigateTopTab(ROUTE_HAZARDS)
                                        },
                                        onOpenOfflineMap = { navigateTopTab(ROUTE_MAPS) },
                                        onOpenFullEnvironment = {
                                            navController.navigate(ROUTE_ENVIRONMENT)
                                        },
                                        onWhitelistTracker = { viewModel.whitelistTracker(it) },
                                        onBlacklistTracker = { viewModel.blacklistTracker(it) }
                                    )
                                }
                                composable(ROUTE_HAZARDS) {
                                    HazardsFeedScreen(
                                        snapshot = snapshot,
                                        useImperial = uiState.preferences.useImperial,
                                        selectedCategory = uiState.selectedCategory,
                                        selectedDomain = uiState.selectedDomain,
                                        onSelectCategory = { viewModel.selectCategory(it) },
                                        onSelectDomain = { viewModel.selectDomain(it) },
                                        onHazardClick = { viewModel.openHazardDetail(it) },
                                        onOpenAgiWatch = { navController.navigate(ROUTE_AGI) }
                                    )
                                }
                                composable(ROUTE_AGI) {
                                    AgiProgressScreen(
                                        agiProgress = snapshot.agiProgress,
                                        isRefreshing = uiState.isRefreshing,
                                        onRefreshClick = { viewModel.refreshNow() },
                                        onBackClick = { navController.popBackStack() }
                                    )
                                }
                                composable(ROUTE_MAPS) {
                                    OfflineTerrainMapScreen(
                                        location = snapshot.location,
                                        elevationMeters = snapshot.conditions?.elevationMeters,
                                        useImperial = uiState.preferences.useImperial,
                                        mapSummary = uiState.mapSummary,
                                        loadTileBitmap = { z, x, y -> viewModel.loadTileBitmap(z, x, y) },
                                        onDownloadNow = { viewModel.downloadOfflineMapNow() },
                                        onClearCache = { viewModel.clearOfflineMapCache() }
                                    )
                                }
                                composable(ROUTE_REFERENCE) {
                                    ReferenceHubScreen(
                                        selectedSection = uiState.selectedReferenceSection,
                                        useImperial = uiState.preferences.useImperial,
                                        onSelectSection = { viewModel.selectReferenceSection(it) }
                                    )
                                }
                                composable(ROUTE_ENVIRONMENT) {
                                    EnvironmentScreen(
                                        snapshot = snapshot,
                                        useImperial = uiState.preferences.useImperial,
                                        lightningState = uiState.lightningState
                                    )
                                }
                                composable(ROUTE_SETTINGS) {
                                    SettingsScreen(
                                        preferences = uiState.preferences,
                                        snapshot = snapshot,
                                        currentLocation = snapshot.location,
                                        counterTrackingState = uiState.counterTrackingState,
                                        garminBridgeState = uiState.garminBridgeState,
                                        lightningState = uiState.lightningState,
                                        hasNotificationPermission = uiState.hasNotificationPermission,
                                        hasBluetoothPermission = uiState.hasBluetoothPermission,
                                        onRequestNotificationPermission = requestNotificationPermission,
                                        onRequestBluetoothPermission = requestBluetoothPermission,
                                        onSetRadiusKm = { viewModel.setRadiusKm(it) },
                                        onSetUseImperial = { viewModel.setUseImperial(it) },
                                        onSetMinMagnitude = { viewModel.setMinMagnitude(it) },
                                        onSetSyncIntervalMinutes = { viewModel.setSyncIntervalMinutes(it) },
                                        onSetPersistentMonitorEnabled = { viewModel.setPersistentMonitorEnabled(it) },
                                        onSetSirenAlertsEnabled = { viewModel.setSirenAlertsEnabled(it) },
                                        onSetSirenMinThreatValue = { viewModel.setSirenMinThreatValue(it) },
                                        onTestSirenAlert = { viewModel.testSirenAlert() },
                                        onSetAutoDownloadOfflineMaps = { viewModel.setAutoDownloadOfflineMaps(it) },
                                        onSetCounterTrackingEnabled = { viewModel.setCounterTrackingEnabled(it) },
                                        onSetLightningEnabled = { viewModel.setLightningEnabled(it) },
                                        onSetGarminBridgeEnabled = { viewModel.setGarminBridgeEnabled(it) },
                                        onRemoveTrackerRule = { viewModel.removeTrackerRule(it) },
                                        onClearBleTrackerLog = { viewModel.clearBleTrackerLog() },
                                        onOpenLocationPicker = { viewModel.setLocationSheetOpen(true) }
                                    )
                                }
                                composable(ROUTE_NOTIFICATION_DETAIL) {
                                    NotificationDetailScreen(
                                        payload = uiState.activeNotificationDetail ?: NotificationDetailPayload.MonitorBrief,
                                        snapshot = snapshot,
                                        preferences = uiState.preferences,
                                        counterTrackingState = uiState.counterTrackingState,
                                        isRefreshing = uiState.isRefreshing,
                                        hasNotificationPermission = uiState.hasNotificationPermission,
                                        onBackClick = {
                                            viewModel.dismissNotificationDetail()
                                            if (!navController.popBackStack()) {
                                                navigateTopTab(ROUTE_OVERVIEW)
                                            }
                                        },
                                        onRefreshClick = { viewModel.refreshNow() },
                                        onSelectHazard = { hazard ->
                                            viewModel.openNotificationHazardDetail(hazard)
                                        },
                                        onOpenDomainFeed = { domain ->
                                            viewModel.selectDomain(domain)
                                            navigateTopTab(ROUTE_HAZARDS)
                                        },
                                        onOpenOfflineMap = { navigateTopTab(ROUTE_MAPS) },
                                        onOpenEnvironment = {
                                            navController.navigate(ROUTE_ENVIRONMENT) {
                                                launchSingleTop = true
                                            }
                                        },
                                        onOpenSettings = { navigateTopTab(ROUTE_SETTINGS) },
                                        onTestSirenAlert = { viewModel.testSirenAlert() },
                                        onWhitelistTrackerHazard = { hazard ->
                                            viewModel.whitelistHazard(hazard)
                                            viewModel.dismissNotificationDetail()
                                            if (!navController.popBackStack()) {
                                                navigateTopTab(ROUTE_OVERVIEW)
                                            }
                                        },
                                        onBlacklistTrackerHazard = { hazard ->
                                            viewModel.blacklistHazard(hazard)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    uiState.selectedHazard?.let { hazard ->
        HazardDetailSheet(
            hazard = hazard,
            useImperial = uiState.preferences.useImperial,
            onDismiss = { viewModel.openHazardDetail(null) },
            onWhitelistTrackerHazard = { viewModel.whitelistHazard(it) },
            onBlacklistTrackerHazard = { viewModel.blacklistHazard(it) }
        )
    }

    if (uiState.isLocationSheetOpen) {
        LocationPickerSheet(
            searchQuery = uiState.locationSearchQuery,
            searchResults = uiState.locationSearchResults,
            isSearching = uiState.isSearchingLocations,
            pinnedLocations = uiState.preferences.pinnedLocations,
            currentLocation = uiState.snapshot?.location,
            hasLocationPermission = uiState.hasLocationPermission,
            onQueryChange = { viewModel.updateSearchQuery(it) },
            onUseGps = { viewModel.useDeviceGpsLocation() },
            onRequestLocationPermission = requestLocationPermission,
            onSelectLocation = { viewModel.selectManualLocation(it) },
            onTogglePin = { viewModel.togglePinLocation(it) },
            onDismiss = { viewModel.setLocationSheetOpen(false) }
        )
    }
}

@Composable
private fun DestinationIcon(
    dest: NavDestinationItem,
    selected: Boolean,
    hazardCount: Int
) {
    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.route == ROUTE_HAZARDS && hazardCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (hazardCount > 99) "99+" else "$hazardCount")
                }
            }
        ) {
            Icon(imageVector = iconVector, contentDescription = dest.label)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = dest.label)
    }
}
