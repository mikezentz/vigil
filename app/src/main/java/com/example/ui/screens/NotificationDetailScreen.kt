package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.CounterTrackingState
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.NotificationDetailPayload
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatDomain
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.TrackerTrustStatus
import com.example.domain.model.UserPreferences
import com.example.domain.util.GeoMath
import com.example.domain.util.SunEventHelper
import com.example.domain.util.UnitFormatter
import com.example.domain.util.WmoWeatherMapper
import com.example.ui.components.HazardCard
import com.example.ui.components.formatRelativeTime
import com.example.ui.components.formatTemp
import com.example.ui.components.icon
import com.example.ui.theme.SeverityClear
import com.example.ui.theme.SeverityHigh
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.accentColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotificationDetailScreen(
    payload: NotificationDetailPayload,
    snapshot: SituationalSnapshot?,
    preferences: UserPreferences,
    counterTrackingState: CounterTrackingState,
    isRefreshing: Boolean,
    hasNotificationPermission: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit,
    onSelectHazard: (HazardEvent) -> Unit,
    onOpenDomainFeed: (ThreatDomain?) -> Unit,
    onOpenOfflineMap: () -> Unit,
    onOpenEnvironment: () -> Unit,
    onOpenSettings: () -> Unit,
    onTestSirenAlert: () -> Unit,
    onWhitelistTrackerHazard: (HazardEvent) -> Unit,
    onBlacklistTrackerHazard: (HazardEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBackClick)

    val useImperial = preferences.useImperial
    val headerLabel = when (payload) {
        is NotificationDetailPayload.HazardDossier -> "ALERT DOSSIER"
        NotificationDetailPayload.MonitorBrief -> "MONITOR BRIEF"
        NotificationDetailPayload.SirenDiagnostics -> "SIREN CHANNEL DIAGNOSTICS"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("notification_detail_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                NotificationDetailTopBar(
                    eyebrow = headerLabel,
                    title = when (payload) {
                        is NotificationDetailPayload.HazardDossier -> payload.hazard.category.label
                        NotificationDetailPayload.MonitorBrief -> snapshot?.location?.displayName ?: "Active Sector"
                        NotificationDetailPayload.SirenDiagnostics -> "Air Raid Siren Verification"
                    },
                    isRefreshing = isRefreshing,
                    onBackClick = onBackClick,
                    onRefreshClick = onRefreshClick
                )
            }

            when (payload) {
                is NotificationDetailPayload.HazardDossier -> {
                    val hazard = snapshot?.hazards?.firstOrNull { it.id == payload.hazard.id } ?: payload.hazard
                    item {
                        HazardDossierContent(
                            hazard = hazard,
                            snapshot = snapshot,
                            useImperial = useImperial,
                            onOpenDomainFeed = {
                                onOpenDomainFeed(ThreatDomain.forCategory(hazard.category))
                            },
                            onOpenOfflineMap = onOpenOfflineMap,
                            onOpenEnvironment = onOpenEnvironment,
                            onWhitelistTrackerHazard = onWhitelistTrackerHazard,
                            onBlacklistTrackerHazard = onBlacklistTrackerHazard
                        )
                    }
                }

                NotificationDetailPayload.MonitorBrief -> {
                    if (snapshot != null) {
                        item {
                            MonitorBriefHeroCard(
                                snapshot = snapshot,
                                preferences = preferences,
                                onOpenEnvironment = onOpenEnvironment,
                                onOpenOfflineMap = onOpenOfflineMap,
                                onOpenSettings = onOpenSettings
                            )
                        }

                        if (counterTrackingState.suspectedCount > 0) {
                            val tracked = counterTrackingState.trackers.filter {
                                it.isSuspectedTracking && it.trustStatus != TrackerTrustStatus.WHITELISTED
                            }
                            if (tracked.isNotEmpty()) {
                                item {
                                    Surface(
                                        shape = MaterialTheme.shapes.large,
                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                                                    MaterialTheme.shapes.large
                                                )
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.BluetoothSearching,
                                                contentDescription = "Counter tracking alert",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${tracked.size} Suspected BLE Tracker(s)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                                Text(
                                                    text = tracked.first().reason,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            MonitorBriefDomainsCard(
                                snapshot = snapshot,
                                onOpenDomainFeed = onOpenDomainFeed
                            )
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ACTIVE SIGNALS (${snapshot.hazards.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                TextButton(
                                    onClick = { onOpenDomainFeed(null) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Text("Open Feed")
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "Open full threat feed",
                                        modifier = Modifier.padding(start = 4.dp)
                                    )
                                }
                            }
                        }

                        if (snapshot.hazards.isEmpty()) {
                            item {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(18.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Sector clear",
                                            tint = SeverityClear
                                        )
                                        Column {
                                            Text("Sector Clear", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "0 active hazards detected within ${UnitFormatter.formatDistanceKm(snapshot.radiusKm.toDouble(), useImperial)}.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            items(snapshot.hazards.take(8), key = { it.id }) { hazard ->
                                HazardCard(
                                    hazard = hazard,
                                    useImperial = useImperial,
                                    onClick = { onSelectHazard(hazard) }
                                )
                            }
                        }

                        if (snapshot.feedStatuses.isNotEmpty()) {
                            item {
                                MonitorFeedHealthSummary(snapshot)
                            }
                        }
                    } else {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Text(
                                        text = "Synchronizing local conditions and hazard feeds...",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }

                NotificationDetailPayload.SirenDiagnostics -> {
                    item {
                        SirenDiagnosticsContent(
                            preferences = preferences,
                            hasNotificationPermission = hasNotificationPermission,
                            useImperial = useImperial,
                            onTestSirenAlert = onTestSirenAlert,
                            onOpenSettings = onOpenSettings,
                            onOpenDomainFeed = { onOpenDomainFeed(null) }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun NotificationDetailTopBar(
    eyebrow: String,
    title: String,
    isRefreshing: Boolean,
    onBackClick: () -> Unit,
    onRefreshClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("notification_detail_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to monitor"
                )
            }
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onRefreshClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("notification_detail_refresh")
        ) {
            if (isRefreshing) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh feeds",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun HazardDossierContent(
    hazard: HazardEvent,
    snapshot: SituationalSnapshot?,
    useImperial: Boolean,
    onOpenDomainFeed: () -> Unit,
    onOpenOfflineMap: () -> Unit,
    onOpenEnvironment: () -> Unit,
    onWhitelistTrackerHazard: (HazardEvent) -> Unit,
    onBlacklistTrackerHazard: (HazardEvent) -> Unit
) {
    val context = LocalContext.current
    val accent = hazard.severity.accentColor()
    val dateFmt = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Classification & Threat Gauge Hero
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hazard_dossier_hero")
        ) {
            Box(
                modifier = Modifier
                    .background(
                        Brush.linearGradient(
                            listOf(
                                accent.copy(alpha = 0.2f),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(accent.copy(alpha = 0.18f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = hazard.category.icon(),
                                contentDescription = hazard.category.label,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "${hazard.severity.label.uppercase(Locale.US)} • ${hazard.sourceName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                        }

                        hazard.magnitudeOrMetric?.let { metric ->
                            Text(
                                text = metric,
                                style = TelemetryMonoStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = hazard.title,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            if (hazard.headline.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = hazard.headline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        ScoreRing(score = hazard.threatValue, label = "THREAT", accent = accent)
                    }

                    Text(
                        text = "Issued ${formatRelativeTime(hazard.issuedAtEpochMs)} • ${dateFmt.format(Date(hazard.issuedAtEpochMs))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Telemetry & Geospatial Metadata Card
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "SIGNAL & GEOSPATIAL VECTOR",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                DetailRow("Potential Threat Value", "${hazard.threatValue} / 100")
                DetailRow("Category", hazard.category.label)
                DetailRow("Source Feed", hazard.sourceName)
                snapshot?.location?.let { loc ->
                    DetailRow("Monitored Sector", loc.displayName)
                }
                hazard.distanceKm?.let { dist ->
                    val dir = hazard.bearingDegrees?.let {
                        " (${GeoMath.compassCardinal(it)} • ${it.toInt()}°)"
                    }.orEmpty()
                    DetailRow("Distance & Bearing", "${UnitFormatter.formatDistanceKm(dist, useImperial)}$dir")
                }
                if (hazard.latitude != null && hazard.longitude != null) {
                    DetailRow("Coordinates", GeoMath.formatCoordinates(hazard.latitude, hazard.longitude))
                }
                hazard.expiresAtEpochMs?.let { exp ->
                    DetailRow("Bulletin Expires", dateFmt.format(Date(exp)))
                }
            }
        }

        // Full Condition Brief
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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "CONDITION BRIEF",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = hazard.description.ifBlank { "No supplemental bulletin narrative provided by source feed." },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Recommended Action
        if (!hazard.instruction.isNullOrBlank()) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = accent.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .border(1.dp, accent.copy(alpha = 0.4f), MaterialTheme.shapes.large)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Recommended emergency guidance",
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "RECOMMENDED ACTION",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                    }
                    Text(
                        text = hazard.instruction,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        // Counter-tracking Whitelist / Blacklist actions when applicable
        if (hazard.category == HazardCategory.COUNTER_TRACKING) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onWhitelistTrackerHazard(hazard) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("detail_whitelist_tracker")
                ) {
                    Text("Whitelist Safe")
                }
                FilledTonalButton(
                    onClick = { onBlacklistTrackerHazard(hazard) },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("detail_blacklist_tracker")
                ) {
                    Text("Blacklist Hostile")
                }
            }
        }

        // Cross-navigation & Official Source Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenOfflineMap,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "Open 100-mile offline map",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Terrain Map")
            }
            OutlinedButton(
                onClick = onOpenEnvironment,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Thermostat,
                    contentDescription = "Open weather and sensor readings",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Environment")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!hazard.sourceUrl.isNullOrBlank() && hazard.sourceUrl.startsWith("http")) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(hazard.sourceUrl)))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("detail_source_bulletin")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open official source bulletin",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Source Bulletin")
                }
            }
            Button(
                onClick = onOpenDomainFeed,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("detail_domain_feed")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radar,
                    contentDescription = "Inspect domain threat feed",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Domain Signals")
            }
        }
    }
}

@Composable
private fun MonitorBriefHeroCard(
    snapshot: SituationalSnapshot,
    preferences: UserPreferences,
    onOpenEnvironment: () -> Unit,
    onOpenOfflineMap: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val accent = snapshot.overallThreatLevel.accentColor()
    val useImperial = preferences.useImperial
    val cond = snapshot.conditions
    val nextSun = cond?.let { SunEventHelper.computeNextSunEvent(it) }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("monitor_brief_hero")
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.16f), MaterialTheme.colorScheme.surface)
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.4f), MaterialTheme.shapes.large)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LIVE SITUATIONAL BRIEF",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = snapshot.overallThreatLevel.label.uppercase(Locale.US),
                        style = MaterialTheme.typography.displaySmall,
                        color = accent
                    )
                    Text(
                        text = "${snapshot.hazards.size} active signals within ${UnitFormatter.formatDistanceKm(snapshot.radiusKm.toDouble(), useImperial)} • Synced ${formatRelativeTime(snapshot.lastSyncedEpochMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(12.dp))
                ScoreRing(score = snapshot.threatScore, label = "RISK", accent = accent)
            }

            if (cond != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                DetailRow(
                    "Conditions",
                    "${formatTemp(cond.temperatureC, useImperial)} (${WmoWeatherMapper.describe(cond.weatherCode)})"
                )
                DetailRow(
                    "Wind / Gusts",
                    "${UnitFormatter.formatWindSpeedAndGusts(cond.windSpeedKmh, cond.windGustsKmh, useImperial)} ${GeoMath.compassCardinal(cond.windDirectionDeg.toDouble())}"
                )
                DetailRow(
                    "Pressure / Humidity",
                    "${UnitFormatter.formatPressure(cond.pressureHpa, useImperial)} • ${cond.humidityPercent}% RH"
                )
                DetailRow(
                    "Air Quality / Solar",
                    "US AQI ${cond.usAqi ?: "—"} • Kp ${cond.kpIndex?.let { "%.1f".format(it) } ?: "—"}"
                )
                nextSun?.let { sun ->
                    DetailRow("Next Sun Event", "${sun.remainingFormatted} (${sun.localTimeFormatted})")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenEnvironment,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Sensors")
                }
                OutlinedButton(
                    onClick = onOpenOfflineMap,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("100-Mi Map")
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Alerts")
                }
            }
        }
    }
}

@Composable
private fun MonitorBriefDomainsCard(
    snapshot: SituationalSnapshot,
    onOpenDomainFeed: (ThreatDomain?) -> Unit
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "DOMAIN BREAKDOWN (TAP TO FILTER)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            snapshot.domainSummaries.forEach { summary ->
                val accent = summary.severity.accentColor()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { onOpenDomainFeed(summary.domain) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = summary.domain.icon(),
                            contentDescription = summary.domain.title,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(summary.domain.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = summary.headline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "TV ${summary.threatValue}",
                        style = TelemetryMonoStyle.copy(fontWeight = FontWeight.Bold),
                        color = accent
                    )
                }
            }
        }
    }
}

@Composable
private fun MonitorFeedHealthSummary(snapshot: SituationalSnapshot) {
    val healthy = snapshot.feedStatuses.count { it.isHealthy }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    MaterialTheme.shapes.large
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "OPEN-SOURCE FEED STATUS ($healthy/${snapshot.feedStatuses.size} ONLINE)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            snapshot.feedStatuses.forEach { feed ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (feed.isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = if (feed.isHealthy) "Online" else "Degraded",
                        tint = if (feed.isHealthy) SeverityClear else SeverityHigh,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = feed.source,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.width(136.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = feed.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SirenDiagnosticsContent(
    preferences: UserPreferences,
    hasNotificationPermission: Boolean,
    useImperial: Boolean,
    onTestSirenAlert: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDomainFeed: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("siren_diagnostics_hero")
        ) {
            Column(
                modifier = Modifier
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        MaterialTheme.shapes.large
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsActive,
                        contentDescription = "Siren channel verified",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Air Raid Siren Alert Channel",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                Text(
                    text = "High-priority alerts bypass normal chime channels using the Alarm audio stream and intense vibration patterns whenever new local threats exceed your configured threshold.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DetailRow(
                    "Notification Permission",
                    if (hasNotificationPermission) "Granted" else "Action Required"
                )
                DetailRow(
                    "Siren Alerts",
                    if (preferences.sirenAlertsEnabled) "Armed" else "Muted"
                )
                DetailRow(
                    "Minimum Threat Trigger",
                    "TV >= ${preferences.sirenMinThreatValue} / 100"
                )
                DetailRow(
                    "Monitored Local Radius",
                    UnitFormatter.formatDistanceKm(preferences.radiusKm.toDouble(), useImperial)
                )
                DetailRow(
                    "Sync Mode",
                    if (preferences.syncIntervalMinutes <= 0) "Manual (On-Demand Only)" else "Every ${preferences.syncIntervalMinutes} min"
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = onTestSirenAlert,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("detail_replay_siren")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = "Replay test siren",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Replay Siren")
            }
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Open alert settings",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Alert Settings")
            }
        }

        Button(
            onClick = onOpenDomainFeed,
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
        ) {
            Text("Inspect Live Threat Feed")
        }
    }
}

@Composable
private fun ScoreRing(score: Int, label: String, accent: Color) {
    Box(
        modifier = Modifier.size(76.dp),
        contentAlignment = Alignment.Center
    ) {
        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        Canvas(modifier = Modifier.size(76.dp)) {
            val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = stroke
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * (score.coerceIn(0, 100) / 100f),
                useCenter = false,
                style = stroke
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$score",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 12.sp)
        )
    }
}
