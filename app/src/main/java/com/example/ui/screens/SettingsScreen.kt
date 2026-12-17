package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.lightning.LightningMonitor
import com.example.domain.model.CounterTrackingState
import com.example.domain.model.GarminWatchBridgeState
import com.example.domain.model.LocationPoint
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.TrackerRule
import com.example.domain.model.UserPreferences
import com.example.domain.util.UnitFormatter
import com.example.ui.components.GarminFenix8BridgeCard

@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    snapshot: SituationalSnapshot?,
    currentLocation: LocationPoint?,
    counterTrackingState: CounterTrackingState,
    garminBridgeState: GarminWatchBridgeState,
    lightningState: LightningMonitor.LightningState,
    hasNotificationPermission: Boolean,
    hasBluetoothPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onSetRadiusKm: (Int) -> Unit,
    onSetUseImperial: (Boolean) -> Unit,
    onSetMinMagnitude: (Double) -> Unit,
    onSetSyncIntervalMinutes: (Int) -> Unit,
    onSetPersistentMonitorEnabled: (Boolean) -> Unit,
    onSetSirenAlertsEnabled: (Boolean) -> Unit,
    onSetSirenMinThreatValue: (Int) -> Unit,
    onTestSirenAlert: () -> Unit,
    onSetAutoDownloadOfflineMaps: (Boolean) -> Unit,
    onSetCounterTrackingEnabled: (Boolean) -> Unit,
    onSetLightningEnabled: (Boolean) -> Unit,
    onSetGarminBridgeEnabled: (Boolean) -> Unit,
    onRemoveTrackerRule: (TrackerRule) -> Unit,
    onClearBleTrackerLog: () -> Unit,
    onOpenLocationPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val radii = listOf(50, 150, 300, 500)
    val magnitudes = listOf(2.0, 2.5, 4.0)
    val syncIntervals = listOf(
        0 to "Manual",
        5 to "5m",
        15 to "15m",
        60 to "1h",
        360 to "6h"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "MONITORING PARAMETERS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Sensor, Siren & Offline Controls",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            item {
                SettingsSectionCard(title = "ZERO-TELEMETRY & REQUEST-ONLY PRIVACY") {
                    Text(
                        text = "• Read-Only Pulls Only: Network layer allows GET/HEAD requests only and blocks all POST/PUT/DELETE uploads.\n" +
                            "• Zero Google Reporting: No Google Play Services, no Google Location Services, no Firebase, no Analytics, no cookies, no cloud backup, and all Google domains are blocked.\n" +
                            "• Private Location Lookups: Uses direct on-device GNSS/GPS with local-only labeling (no reverse geocoding). Outbound weather/NWS lookups are masked to a ~2 km grid and seismic/terrain lookups to an ~11 km grid.\n" +
                            "• 100% Local Storage: Caches, pinned sectors, and BLE tracker rules remain strictly on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                GarminFenix8BridgeCard(
                    snapshot = snapshot,
                    useImperial = preferences.useImperial,
                    suspectedTrackerCount = counterTrackingState.suspectedCount,
                    bridgeEnabled = preferences.garminBridgeEnabled,
                    bridgeState = garminBridgeState,
                    onSetBridgeEnabled = onSetGarminBridgeEnabled
                )
            }

            item {
                SettingsSectionCard(title = "PERSISTENT MONITOR & AIR RAID SIREN") {
                    if (!hasNotificationPermission) {
                        FilledTonalButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("grant_notification_permission_btn")
                        ) {
                            Text("Grant Notification Permission for Siren & Status Bar")
                        }
                        Spacer(Modifier.height(10.dp))
                    }

                    SettingsSwitchRow(
                        title = "Persistent Status Notification",
                        subtitle = "Keep live threat posture & auto-sync monitor pinned in notification shade",
                        checked = preferences.persistentMonitorEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasNotificationPermission) onRequestNotificationPermission()
                            onSetPersistentMonitorEnabled(enabled)
                        },
                        testTag = "persistent_monitor_switch"
                    )

                    Spacer(Modifier.height(12.dp))

                    SettingsSwitchRow(
                        title = "Air Raid Siren for New Threats",
                        subtitle = "Sound bundled siren alarm when new immediate threats or suspected trackers appear",
                        checked = preferences.sirenAlertsEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasNotificationPermission) onRequestNotificationPermission()
                            onSetSirenAlertsEnabled(enabled)
                        },
                        testTag = "siren_alerts_switch"
                    )

                    Spacer(Modifier.height(12.dp))

                    Text(
                        text = "Siren Trigger Sensitivity",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(45 to "Moderate (45+)", 65 to "High / Crit (65+)").forEach { (thresh, label) ->
                            FilterChip(
                                selected = preferences.sirenMinThreatValue == thresh,
                                onClick = { onSetSirenMinThreatValue(thresh) },
                                label = { Text(label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    OutlinedButton(
                        onClick = {
                            if (!hasNotificationPermission) onRequestNotificationPermission()
                            onTestSirenAlert()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("test_siren_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = "Test air raid siren",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Test Air Raid Siren Notification")
                    }
                }
            }

            item {
                SettingsSectionCard(title = "OFFLINE 100-MILE MAPS & COUNTER-TRACKING") {
                    SettingsSwitchRow(
                        title = "Auto-Download 100-Mi Terrain Maps",
                        subtitle = "Automatically cache OpenTopoMap/OSM terrain & elevation grids wherever you travel",
                        checked = preferences.autoDownloadOfflineMaps,
                        onCheckedChange = onSetAutoDownloadOfflineMaps,
                        testTag = "auto_offline_maps_switch"
                    )

                    Spacer(Modifier.height(12.dp))

                    SettingsSwitchRow(
                        title = "Continuous BLE Counter-Tracking",
                        subtitle = counterTrackingState.statusNote,
                        checked = preferences.counterTrackingEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled && !hasBluetoothPermission) onRequestBluetoothPermission()
                            onSetCounterTrackingEnabled(enabled)
                        },
                        testTag = "counter_tracking_switch"
                    )

                    Spacer(Modifier.height(12.dp))

                    SettingsSwitchRow(
                        title = "Live Lightning Watch (Blitzortung)",
                        subtitle = "Live strikes from Blitzortung. No location is sent; uses extra battery and data. " +
                            lightningState.statusNote,
                        checked = preferences.lightningEnabled,
                        onCheckedChange = onSetLightningEnabled,
                        testTag = "lightning_watch_switch"
                    )

                    if (!hasBluetoothPermission) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onRequestBluetoothPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                        ) {
                            Text("Grant Bluetooth Scan Permission")
                        }
                    }

                    if (preferences.trackerRules.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "WHITELIST & BLACKLIST RULES (${preferences.trackerRules.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        preferences.trackerRules.forEach { rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${if (rule.isBlacklisted) "BLACKLIST" else "WHITELIST"} • ${rule.vendorLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (rule.isBlacklisted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = rule.macAddress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveTrackerRule(rule) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove rule"
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onClearBleTrackerLog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Clear Logged BLE Tracker Sightings")
                    }
                }
            }

            item {
                SettingsSectionCard(title = "SYNC MODE & INTERVAL") {
                    Text(
                        text = "Choose Manual for strictly request-only pulls (zero automatic polling), or select an interval to periodically pull open-source feeds.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        syncIntervals.forEach { (minutes, label) ->
                            FilterChip(
                                selected = preferences.syncIntervalMinutes == minutes,
                                onClick = { onSetSyncIntervalMinutes(minutes) },
                                label = { Text(label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sync_chip_$minutes")
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(title = "SURVEILLANCE RADIUS") {
                    Text(
                        text = "Adjust the geographic radius used to scan USGS seismic activity, NASA EONET events, and proximity radar blips.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        radii.forEach { r ->
                            FilterChip(
                                selected = preferences.radiusKm == r,
                                onClick = { onSetRadiusKm(r) },
                                label = {
                                    Text(UnitFormatter.formatDistanceKm(r.toDouble(), preferences.useImperial))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("radius_chip_$r")
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(title = "SEISMIC SENSITIVITY") {
                    Text(
                        text = "Minimum earthquake magnitude displayed from the USGS Earthquake Hazards feed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        magnitudes.forEach { m ->
                            FilterChip(
                                selected = preferences.minMagnitude == m,
                                onClick = { onSetMinMagnitude(m) },
                                label = { Text("M $m+") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                SettingsSectionCard(title = "UNITS & SECTOR") {
                    SettingsSwitchRow(
                        title = "Imperial Measurements",
                        subtitle = "Display °F, mph, miles, feet, inHg, and inches across readings, radar, and maps",
                        checked = preferences.useImperial,
                        onCheckedChange = onSetUseImperial,
                        testTag = "imperial_units_switch"
                    )

                    Spacer(Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = onOpenLocationPicker,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_change_location_button")
                    ) {
                        Text(
                            text = currentLocation?.let { "Sector: ${it.displayName} (Change)" }
                                ?: "Choose Monitored Sector"
                        )
                    }
                }
            }

            item {
                SettingsSectionCard(title = "OPEN-SOURCE DATA ATTRIBUTION") {
                    Text(
                        text = "• Open-Meteo Forecast, Elevation, Air Quality & Chem (CC BY 4.0)\n" +
                            "• USGS Earthquake Hazards Program GeoJSON Feed\n" +
                            "• NOAA / NWS Public Alerts & EAS/CAP Bulletins\n" +
                            "• NOAA / NWS Station Observations & Regional Alerts (api.weather.gov)\n" +
                            "• FAA Temporary Flight Restrictions (tfr.faa.gov)\n" +
                            "• NASA Earth Observatory Natural Event Tracker (EONET v3)\n" +
                            "• NOAA SWPC Space Weather & Planetary Kp Feed\n" +
                            "• CISA Known Exploited Vulnerabilities (KEV) Catalog\n" +
                            "• Cloudflare & GitHub Public Infrastructure Status Feeds\n" +
                            "• GDELT Project 2.0 Global Conflict & Unrest Stream\n" +
                            "• OpenTopoMap & OpenStreetMap Contributors (ODbL)\n" +
                            "• OpenStreetMap / Overpass API — Hospitals & Police (ODbL)\n" +
                            "• Blitzortung Community Lightning Network\n" +
                            "• Manifold Markets, Hugging Face & arXiv Open Research",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(id = R.string.disclaimer_open_source),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}
