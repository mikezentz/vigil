package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.domain.model.CounterTrackingState
import com.example.domain.model.DetectedTrackerSignal
import com.example.domain.model.HazardEvent
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatDomain
import com.example.domain.model.TrackerTrustStatus
import com.example.domain.util.UnitFormatter
import com.example.ui.components.ComprehensiveSafetyTelemetryDeck
import com.example.ui.components.CoordinatesAndSunCard
import com.example.ui.components.CounterTrackingAlertCard
import com.example.ui.components.HazardCard
import com.example.ui.components.ThreatDomainMatrixCard
import com.example.ui.components.ThreatRadarCard
import com.example.ui.components.ThreatStatusHeroCard
import com.example.ui.components.WeatherForecastStripCard

@Composable
fun OverviewRadarScreen(
    snapshot: SituationalSnapshot,
    useImperial: Boolean,
    syncIntervalMinutes: Int,
    isRefreshing: Boolean,
    counterTrackingState: CounterTrackingState,
    onRefreshClick: () -> Unit,
    onLocationClick: () -> Unit,
    onHazardClick: (HazardEvent) -> Unit,
    onDomainClick: (ThreatDomain) -> Unit,
    onViewAllHazards: () -> Unit,
    onOpenOfflineMap: () -> Unit,
    onOpenFullEnvironment: () -> Unit,
    onWhitelistTracker: (DetectedTrackerSignal) -> Unit,
    onBlacklistTracker: (DetectedTrackerSignal) -> Unit,
    modifier: Modifier = Modifier
) {
    val surfacedTrackers = counterTrackingState.trackers.filter {
        it.isSuspectedTracking && it.trustStatus != TrackerTrustStatus.WHITELISTED
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        if (isExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        ThreatStatusHeroCard(
                            snapshot = snapshot,
                            syncIntervalMinutes = syncIntervalMinutes,
                            useImperial = useImperial,
                            isRefreshing = isRefreshing,
                            onRefreshClick = onRefreshClick,
                            onLocationClick = onLocationClick
                        )
                    }
                    item {
                        CoordinatesAndSunCard(
                            location = snapshot.location,
                            conditions = snapshot.conditions,
                            useImperial = useImperial,
                            onOpenMap = onOpenOfflineMap
                        )
                    }
                    if (surfacedTrackers.isNotEmpty()) {
                        item {
                            CounterTrackingAlertCard(
                                surfacedTrackers = surfacedTrackers,
                                onWhitelistTracker = onWhitelistTracker,
                                onBlacklistTracker = onBlacklistTracker
                            )
                        }
                    }
                    item {
                        ThreatDomainMatrixCard(
                            summaries = snapshot.domainSummaries,
                            onDomainClick = onDomainClick
                        )
                    }
                    item {
                        ThreatRadarCard(
                            hazards = snapshot.hazards,
                            radiusKm = snapshot.radiusKm,
                            useImperial = useImperial,
                            onHazardClick = onHazardClick
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    snapshot.conditions?.let { cond ->
                        item {
                            ComprehensiveSafetyTelemetryDeck(
                                conditions = cond,
                                useImperial = useImperial,
                                onOpenFullEnvironment = onOpenFullEnvironment
                            )
                        }
                        item {
                            WeatherForecastStripCard(
                                hourly = cond.hourlyForecast,
                                daily = cond.dailyForecast,
                                useImperial = useImperial
                            )
                        }
                    }
                    item {
                        PriorityHazardsHeader(
                            count = snapshot.hazards.size,
                            onViewAll = onViewAllHazards
                        )
                    }
                    if (snapshot.hazards.isEmpty()) {
                        item { ClearSectorBanner(radiusKm = snapshot.radiusKm, useImperial = useImperial) }
                    } else {
                        items(snapshot.hazards.take(6), key = { it.id }) { hazard ->
                            HazardCard(
                                hazard = hazard,
                                useImperial = useImperial,
                                onClick = { onHazardClick(hazard) }
                            )
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 620.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        ThreatStatusHeroCard(
                            snapshot = snapshot,
                            syncIntervalMinutes = syncIntervalMinutes,
                            useImperial = useImperial,
                            isRefreshing = isRefreshing,
                            onRefreshClick = onRefreshClick,
                            onLocationClick = onLocationClick
                        )
                    }

                    item {
                        CoordinatesAndSunCard(
                            location = snapshot.location,
                            conditions = snapshot.conditions,
                            useImperial = useImperial,
                            onOpenMap = onOpenOfflineMap
                        )
                    }

                    snapshot.conditions?.let { cond ->
                        item {
                            ComprehensiveSafetyTelemetryDeck(
                                conditions = cond,
                                useImperial = useImperial,
                                onOpenFullEnvironment = onOpenFullEnvironment
                            )
                        }
                        item {
                            WeatherForecastStripCard(
                                hourly = cond.hourlyForecast,
                                daily = cond.dailyForecast,
                                useImperial = useImperial
                            )
                        }
                    }

                    if (surfacedTrackers.isNotEmpty()) {
                        item {
                            CounterTrackingAlertCard(
                                surfacedTrackers = surfacedTrackers,
                                onWhitelistTracker = onWhitelistTracker,
                                onBlacklistTracker = onBlacklistTracker
                            )
                        }
                    }

                    item {
                        ThreatDomainMatrixCard(
                            summaries = snapshot.domainSummaries,
                            onDomainClick = onDomainClick
                        )
                    }

                    item {
                        ThreatRadarCard(
                            hazards = snapshot.hazards,
                            radiusKm = snapshot.radiusKm,
                            useImperial = useImperial,
                            onHazardClick = onHazardClick
                        )
                    }

                    item {
                        PriorityHazardsHeader(
                            count = snapshot.hazards.size,
                            onViewAll = onViewAllHazards
                        )
                    }

                    if (snapshot.hazards.isEmpty()) {
                        item { ClearSectorBanner(radiusKm = snapshot.radiusKm, useImperial = useImperial) }
                    } else {
                        items(snapshot.hazards.take(5), key = { it.id }) { hazard ->
                            HazardCard(
                                hazard = hazard,
                                useImperial = useImperial,
                                onClick = { onHazardClick(hazard) }
                            )
                        }
                    }

                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun PriorityHazardsHeader(
    count: Int,
    onViewAll: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "PRIORITY SIGNALS ($count)",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        TextButton(
            onClick = onViewAll,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Text("All Feeds")
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "View all hazards",
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
private fun ClearSectorBanner(radiusKm: Int, useImperial: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.medium,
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
                imageVector = Icons.Rounded.CheckCircleOutline,
                contentDescription = "All clear",
                tint = MaterialTheme.colorScheme.secondary
            )
            Column {
                Text(
                    text = "Sector Clear",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "No active hazards, seismic events, space weather storms, or outages within ${UnitFormatter.formatDistanceKm(radiusKm.toDouble(), useImperial)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
