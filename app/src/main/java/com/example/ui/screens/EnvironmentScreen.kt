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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.lightning.LightningMonitor
import com.example.domain.model.FacilityType
import com.example.domain.model.FeedStatus
import com.example.domain.model.NearbyFacility
import com.example.domain.model.SituationalSnapshot
import com.example.domain.util.GeoMath
import com.example.domain.util.UnitFormatter
import com.example.domain.util.WmoWeatherMapper
import com.example.ui.components.AtmosphericSummaryGrid
import com.example.ui.components.HourlyForecastSparklineCard
import com.example.ui.components.formatTemp
import com.example.ui.theme.SeverityClear
import com.example.ui.theme.SeverityHigh
import com.example.ui.theme.TelemetryMonoStyle

@Composable
fun EnvironmentScreen(
    snapshot: SituationalSnapshot,
    useImperial: Boolean,
    lightningState: LightningMonitor.LightningState? = null,
    modifier: Modifier = Modifier
) {
    val conditions = snapshot.conditions

    Box(
        modifier = modifier.fillMaxSize(),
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
                Column {
                    Text(
                        text = "ATMOSPHERIC & SENSOR READINGS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = snapshot.location.displayName,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            if (conditions != null) {
                item {
                    AtmosphericSummaryGrid(
                        conditions = conditions,
                        useImperial = useImperial
                    )
                }

                item {
                    HourlyForecastSparklineCard(
                        points = conditions.hourlyForecast,
                        useImperial = useImperial
                    )
                }

                item {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "DETAILED PARTICULATE & SURFACE METRICS",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            MetricRow(
                                "Feels Like",
                                formatTemp(conditions.apparentTemperatureC, useImperial)
                            )
                            MetricRow(
                                "Sky Condition",
                                "${WmoWeatherMapper.describe(conditions.weatherCode)} (${conditions.cloudCoverPercent}% cloud)"
                            )
                            MetricRow("Relative Humidity", "${conditions.humidityPercent}%")
                            MetricRow("Barometric Pressure", UnitFormatter.formatPressure(conditions.pressureHpa, useImperial))
                            MetricRow("Precipitation", UnitFormatter.formatPrecipitation(conditions.precipitationMm, useImperial))
                            conditions.elevationMeters?.let { elev ->
                                MetricRow("Elevation", UnitFormatter.formatElevation(elev, useImperial))
                            }
                            MetricRow(
                                "Geomagnetic Kp Index",
                                conditions.kpIndex?.let {
                                    val level = when {
                                        it >= 7.0 -> "Severe Storm"
                                        it >= 5.0 -> "Geomagnetic Storm"
                                        it >= 4.0 -> "Active"
                                        else -> "Quiet"
                                    }
                                    "${"%.1f".format(it)} ($level)"
                                } ?: "—"
                            )
                            MetricRow(
                                "UV Index",
                                conditions.uvIndex?.let { "%.1f".format(it) } ?: "—"
                            )
                            MetricRow(
                                "PM 2.5 / PM 10",
                                "${conditions.pm25?.let { "%.1f".format(it) } ?: "—"} / ${conditions.pm10?.let { "%.1f".format(it) } ?: "—"} µg/m³"
                            )
                            MetricRow(
                                "Ozone (O₃)",
                                conditions.ozone?.let { "%.1f µg/m³".format(it) } ?: "—"
                            )
                            MetricRow(
                                "Carbon Monoxide",
                                conditions.carbonMonoxide?.let { "%.0f µg/m³".format(it) } ?: "—"
                            )
                            MetricRow(
                                "Mineral Dust",
                                conditions.dust?.let { "%.1f µg/m³".format(it) } ?: "—"
                            )
                        }
                    }
                }
            } else {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WaterDrop,
                                contentDescription = "No sensor data",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Live atmospheric readings unavailable offline. Connect to refresh Open-Meteo sensors.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            if (lightningState != null) {
                item {
                    LightningWatchCard(lightningState, useImperial)
                }
            }

            if (snapshot.nearbyFacilities.isNotEmpty()) {
                item {
                    NearbyHelpCard(
                        facilities = snapshot.nearbyFacilities,
                        useImperial = useImperial
                    )
                }
            }

            if (snapshot.feedStatuses.isNotEmpty()) {
                item {
                    Text(
                        text = "OPEN-SOURCE FEED HEALTH",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(snapshot.feedStatuses) { feed ->
                    FeedHealthRow(feed)
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun LightningWatchCard(
    state: LightningMonitor.LightningState,
    useImperial: Boolean
) {
    val detail = when {
        !state.isEnabled -> "Lightning watch off"
        state.nearestKm != null && state.nearestStrikeEpochMs != null -> {
            val minutesAgo = ((System.currentTimeMillis() - state.nearestStrikeEpochMs) / 60_000L)
                .coerceAtLeast(0L)
            val cardinal = state.nearestBearingDeg
                ?.let { GeoMath.compassCardinal(it) }
                ?: "—"
            "${UnitFormatter.formatDistanceKm(state.nearestKm, useImperial)} $cardinal • ${minutesAgo} min ago"
        }
        else -> "No strikes within 100 km (30 min)"
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("lightning_watch_card")
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    MaterialTheme.shapes.medium
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Thunderstorm,
                contentDescription = "Lightning watch",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE LIGHTNING (BLITZORTUNG)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (state.isEnabled && !state.isConnected) {
                    Text(
                        text = state.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun NearbyHelpCard(
    facilities: List<NearbyFacility>,
    useImperial: Boolean
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nearest_help_card")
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
                text = "NEAREST HELP",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            facilities.forEach { facility ->
                FacilityRow(facility, useImperial)
            }
        }
    }
}

@Composable
private fun FacilityRow(facility: NearbyFacility, useImperial: Boolean) {
    val typeLabel = if (facility.type == FacilityType.HOSPITAL) "Hospital" else "Police"
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = facility.name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = typeLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "${UnitFormatter.formatDistanceKm(facility.distanceKm, useImperial)} ${GeoMath.compassCardinal(facility.bearingDegrees)}",
            style = TelemetryMonoStyle
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryMonoStyle
        )
    }
}

@Composable
private fun FeedHealthRow(feed: FeedStatus) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    MaterialTheme.shapes.medium
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (feed.isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = if (feed.isHealthy) "Feed online" else "Feed offline",
                tint = if (feed.isHealthy) SeverityClear else SeverityHigh,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = feed.source, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = feed.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Rounded.WbSunny,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(1.dp)
            )
        }
    }
}
