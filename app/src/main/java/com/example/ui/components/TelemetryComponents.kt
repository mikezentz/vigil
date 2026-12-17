package com.example.ui.components

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Cyclone
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Flood
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Volcano
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.HourlyConditionPoint
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatDomain
import com.example.domain.model.ThreatDomainSummary
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.GeoMath
import com.example.domain.util.UnitFormatter
import com.example.domain.util.WmoWeatherMapper
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.accentColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun HazardCategory.icon(): ImageVector = when (this) {
    HazardCategory.WEATHER_ALERT -> Icons.Rounded.Thunderstorm
    HazardCategory.SEISMIC -> Icons.Rounded.Sensors
    HazardCategory.WILDFIRE -> Icons.Rounded.LocalFireDepartment
    HazardCategory.STORM -> Icons.Rounded.Cyclone
    HazardCategory.FLOOD -> Icons.Rounded.Flood
    HazardCategory.AIR_QUALITY -> Icons.Rounded.Masks
    HazardCategory.VOLCANO_GEOPHYSICAL -> Icons.Rounded.Volcano
    HazardCategory.CBRN_HAZMAT -> Icons.Rounded.Science
    HazardCategory.PUBLIC_SAFETY -> Icons.Rounded.Campaign
    HazardCategory.CONFLICT_UNREST -> Icons.Rounded.Public
    HazardCategory.SPACE_WEATHER -> Icons.Rounded.WbSunny
    HazardCategory.CYBER_OUTAGE -> Icons.Rounded.Security
    HazardCategory.COUNTER_TRACKING -> Icons.Rounded.BluetoothSearching
    HazardCategory.AIRSPACE -> Icons.Rounded.Flight
    HazardCategory.AGI_FRONTIER -> Icons.Rounded.Psychology
    HazardCategory.OTHER -> Icons.Rounded.WarningAmber
}

fun ThreatDomain.icon(): ImageVector = when (this) {
    ThreatDomain.WEATHER_DISASTERS -> Icons.Rounded.Thunderstorm
    ThreatDomain.SEISMIC_FIRE -> Icons.Rounded.LocalFireDepartment
    ThreatDomain.CBRN_AIR -> Icons.Rounded.Science
    ThreatDomain.PUBLIC_SAFETY -> Icons.Rounded.Campaign
    ThreatDomain.CONFLICT_UNREST -> Icons.Rounded.Public
    ThreatDomain.SPACE_WEATHER -> Icons.Rounded.WbSunny
    ThreatDomain.CYBER_OUTAGES -> Icons.Rounded.Security
    ThreatDomain.COUNTER_SURVEILLANCE -> Icons.Rounded.BluetoothSearching
    ThreatDomain.AGI_SI -> Icons.Rounded.Psychology
}

fun formatTemp(tempC: Double, useImperial: Boolean): String {
    return UnitFormatter.formatTemperature(tempC, useImperial)
}

fun formatRelativeTime(epochMs: Long): String {
    val diff = System.currentTimeMillis() - epochMs
    return if (diff < 60_000L) {
        "Just now"
    } else {
        DateUtils.getRelativeTimeSpanString(
            epochMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS
        ).toString()
    }
}

@Composable
fun ThreatStatusHeroCard(
    snapshot: SituationalSnapshot,
    syncIntervalMinutes: Int,
    useImperial: Boolean = false,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    onLocationClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = snapshot.overallThreatLevel.accentColor()
    val loc = snapshot.location

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("threat_hero_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.16f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .border(1.dp, accent.copy(alpha = 0.4f), MaterialTheme.shapes.large)
                .padding(18.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onLocationClick)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("location_selector_pill")
                    ) {
                        Icon(
                            imageVector = if (loc.isDeviceGps) Icons.Rounded.GpsFixed else Icons.Rounded.LocationOn,
                            contentDescription = "Monitored location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = loc.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onRefreshClick,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh live feeds",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SITUATIONAL POSTURE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = snapshot.overallThreatLevel.label.uppercase(Locale.US),
                            style = MaterialTheme.typography.displaySmall,
                            color = accent
                        )
                        Spacer(Modifier.height(4.dp))
                        val radiusLabel = UnitFormatter.formatDistanceKm(snapshot.radiusKm.toDouble(), useImperial)
                        Text(
                            text = if (snapshot.hazards.isEmpty()) {
                                "No active hazards detected within $radiusLabel."
                            } else {
                                "${snapshot.hazards.size} active signal${if (snapshot.hazards.size == 1) "" else "s"} monitored within $radiusLabel."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    ThreatIndexGauge(
                        score = snapshot.threatScore,
                        accent = accent
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = GeoMath.formatCoordinates(loc.latitude, loc.longitude),
                        style = TelemetryMonoStyle.copy(fontSize = 11.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (snapshot.isFromOfflineCache) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CloudOff,
                                contentDescription = "Offline cache",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "CACHED • ${formatRelativeTime(snapshot.lastSyncedEpochMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    } else {
                        val cadenceSuffix = when {
                            syncIntervalMinutes <= 0 -> "MANUAL"
                            syncIntervalMinutes == 60 -> "AUTO 1H"
                            syncIntervalMinutes == 360 -> "AUTO 6H"
                            else -> "AUTO ${syncIntervalMinutes}M"
                        }
                        Text(
                            text = "SYNCED ${formatRelativeTime(snapshot.lastSyncedEpochMs).uppercase(Locale.US)} • $cadenceSuffix",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreatIndexGauge(
    score: Int,
    accent: Color
) {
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
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold
                ),
                color = accent
            )
            Text(
                text = "RISK",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun AtmosphericSummaryGrid(
    conditions: LocalConditions,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMiniTile(
                icon = Icons.Rounded.Thermostat,
                label = "WEATHER",
                value = formatTemp(conditions.temperatureC, useImperial),
                sub = WmoWeatherMapper.describe(conditions.weatherCode),
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            TelemetryMiniTile(
                icon = Icons.Rounded.Masks,
                label = "AIR QUALITY",
                value = conditions.usAqi?.let { "AQI $it" } ?: "—",
                sub = when (val aqi = conditions.usAqi) {
                    null -> "Sampling"
                    in 0..50 -> "Good air"
                    in 51..100 -> "Moderate"
                    in 101..150 -> "Sensitive alert"
                    else -> "Unhealthy"
                },
                accent = when (conditions.usAqi ?: 0) {
                    in 151..Int.MAX_VALUE -> ThreatSeverity.HIGH.accentColor()
                    in 101..150 -> ThreatSeverity.MODERATE.accentColor()
                    else -> ThreatSeverity.NORMAL.accentColor()
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TelemetryMiniTile(
                icon = Icons.Rounded.Air,
                label = "WIND / GUSTS",
                value = UnitFormatter.formatWindPairValue(conditions.windSpeedKmh, conditions.windGustsKmh, useImperial),
                sub = "${UnitFormatter.windUnitLabel(useImperial)} • ${GeoMath.compassCardinal(conditions.windDirectionDeg.toDouble())}",
                accent = if (conditions.windGustsKmh >= 55) ThreatSeverity.MODERATE.accentColor() else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            TelemetryMiniTile(
                icon = Icons.Rounded.Visibility,
                label = "VISIBILITY",
                value = conditions.visibilityMeters?.let {
                    UnitFormatter.formatVisibility(it, useImperial)
                } ?: "—",
                sub = "Pressure ${UnitFormatter.formatPressure(conditions.pressureHpa, useImperial)}",
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun TelemetryMiniTile(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ThreatDomainMatrixCard(
    summaries: List<ThreatDomainSummary>,
    onDomainClick: (ThreatDomain) -> Unit,
    modifier: Modifier = Modifier
) {
    if (summaries.isEmpty()) return
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("threat_domain_matrix"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MULTI-DOMAIN THREAT MATRIX",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Potential Threat Value (0–100)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val rows = summaries.chunked(2)
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { summary ->
                        ThreatDomainTile(
                            summary = summary,
                            onClick = { onDomainClick(summary.domain) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreatDomainTile(
    summary: ThreatDomainSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = summary.severity.accentColor()
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("domain_tile_${summary.domain.name}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    if (summary.activeCount > 0) accent.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    MaterialTheme.shapes.medium
                )
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = summary.domain.icon(),
                        contentDescription = summary.domain.title,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = summary.domain.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "${summary.threatValue}",
                    style = TelemetryMonoStyle.copy(fontWeight = FontWeight.Bold),
                    color = accent
                )
            }

            Spacer(Modifier.height(6.dp))

            // Compact threat bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction = (summary.threatValue / 100f).coerceIn(0.04f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                )
            }

            Spacer(Modifier.height(6.dp))

            Text(
                text = summary.headline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun HazardCard(
    hazard: HazardEvent,
    useImperial: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = hazard.severity.accentColor()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("hazard_card_${hazard.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.medium)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .height(106.dp)
                    .background(accent)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = hazard.category.icon(),
                            contentDescription = hazard.category.label,
                            tint = accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${hazard.severity.label.uppercase(Locale.US)} • ${hazard.sourceName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        hazard.magnitudeOrMetric?.let { metric ->
                            Text(
                                text = metric,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (hazard.threatValue > 0) {
                            Text(
                                text = "TV ${hazard.threatValue}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = hazard.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = hazard.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    val distLabel = hazard.distanceKm?.let { d ->
                        val dir = hazard.bearingDegrees?.let { " ${GeoMath.compassCardinal(it)}" }.orEmpty()
                        "${UnitFormatter.formatDistanceKm(d, useImperial)}$dir"
                    } ?: formatRelativeTime(hazard.issuedAtEpochMs)
                    Text(
                        text = distLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
fun HourlyForecastSparklineCard(
    points: List<HourlyConditionPoint>,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) return
    val lineColor = MaterialTheme.colorScheme.primary
    val rainColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), MaterialTheme.shapes.large)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "12-HOUR OUTLOOK",
                    style = MaterialTheme.typography.labelMedium,
                    color = lineColor
                )
                Text(
                    text = "Temp curve & precip %",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                val temps = points.map { it.temperatureC }
                val minT = (temps.minOrNull() ?: 0.0) - 1.5
                val maxT = (temps.maxOrNull() ?: 10.0) + 1.5
                val span = (maxT - minT).coerceAtLeast(2.0)

                val stepX = size.width / (points.size - 1).coerceAtLeast(1)
                val barWidth = (size.width / points.size) * 0.42f

                // Baseline grid
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height * 0.5f),
                    end = Offset(size.width, size.height * 0.5f),
                    strokeWidth = 1f
                )

                // Precip probability bars
                points.forEachIndexed { idx, pt ->
                    val cx = idx * stepX
                    val barH = (pt.precipitationProbability / 100f) * (size.height * 0.85f)
                    if (barH > 1f) {
                        drawRect(
                            color = rainColor.copy(alpha = 0.28f),
                            topLeft = Offset((cx - barWidth / 2f).coerceAtLeast(0f), size.height - barH),
                            size = Size(barWidth, barH)
                        )
                    }
                }

                // Temperature line
                val path = Path()
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val normY = ((pt.temperatureC - minT) / span).toFloat()
                    val y = size.height - (normY * size.height * 0.8f) - size.height * 0.1f
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                // Points
                points.forEachIndexed { idx, pt ->
                    val x = idx * stepX
                    val normY = ((pt.temperatureC - minT) / span).toFloat()
                    val y = size.height - (normY * size.height * 0.8f) - size.height * 0.1f
                    drawCircle(color = lineColor, radius = 3.5.dp.toPx(), center = Offset(x, y))
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf(points.first(), points[points.size / 2], points.last()).forEach { pt ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = pt.hourLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${formatTemp(pt.temperatureC, useImperial)} • ${pt.precipitationProbability}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HazardDetailSheet(
    hazard: HazardEvent,
    useImperial: Boolean = false,
    onDismiss: () -> Unit,
    onWhitelistTrackerHazard: ((HazardEvent) -> Unit)? = null,
    onBlacklistTrackerHazard: ((HazardEvent) -> Unit)? = null
) {
    val context = LocalContext.current
    val accent = hazard.severity.accentColor()
    val dateFmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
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
                    text = "${hazard.severity.label.uppercase(Locale.US)} • ${hazard.category.label.uppercase(Locale.US)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent
                )
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = hazard.title,
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = hazard.headline,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailMetaRow("Potential Threat Value", "${hazard.threatValue} / 100")
                    DetailMetaRow("Source Feed", hazard.sourceName)
                    DetailMetaRow("Issued", dateFmt.format(Date(hazard.issuedAtEpochMs)))
                    hazard.expiresAtEpochMs?.let {
                        DetailMetaRow("Expires", dateFmt.format(Date(it)))
                    }
                    hazard.distanceKm?.let { d ->
                        val dir = hazard.bearingDegrees?.let { " (${GeoMath.compassCardinal(it)})" }.orEmpty()
                        DetailMetaRow("Proximity", "${UnitFormatter.formatDistanceKm(d, useImperial)}$dir")
                    }
                    if (hazard.latitude != null && hazard.longitude != null) {
                        DetailMetaRow("Coordinates", GeoMath.formatCoordinates(hazard.latitude, hazard.longitude))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "CONDITION BRIEF",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = hazard.description,
                style = MaterialTheme.typography.bodyMedium
            )

            if (!hazard.instruction.isNullOrBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = accent.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Recommended guidance",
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
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = hazard.instruction,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            if (hazard.category == HazardCategory.COUNTER_TRACKING &&
                onWhitelistTrackerHazard != null &&
                onBlacklistTrackerHazard != null
            ) {
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onWhitelistTrackerHazard(hazard)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Whitelist Safe")
                    }
                    FilledTonalButton(
                        onClick = {
                            onBlacklistTrackerHazard(hazard)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                    ) {
                        Text("Blacklist Hostile")
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Open source bulletin",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Source Bulletin")
                    }
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                ) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryMonoStyle.copy(fontSize = 12.sp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerSheet(
    searchQuery: String,
    searchResults: List<LocationPoint>,
    isSearching: Boolean,
    pinnedLocations: List<LocationPoint>,
    currentLocation: LocationPoint?,
    hasLocationPermission: Boolean,
    onQueryChange: (String) -> Unit,
    onUseGps: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onSelectLocation: (LocationPoint) -> Unit,
    onTogglePin: (LocationPoint) -> Unit,
    onDismiss: () -> Unit
) {
    val quickZones = listOf(
        LocationPoint(37.7749, -122.4194, "San Francisco", "California, US", "US"),
        LocationPoint(35.6762, 139.6503, "Tokyo", "Kanto, Japan", "JP"),
        LocationPoint(25.7617, -80.1918, "Miami", "Florida, US", "US"),
        LocationPoint(64.1466, -21.9426, "Reykjavik", "Iceland", "IS")
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Monitored Sector",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Lock onto live GPS or search any city worldwide via Open-Meteo Geocoding.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(14.dp))

            FilledTonalButton(
                onClick = {
                    if (hasLocationPermission) onUseGps() else onRequestLocationPermission()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("use_gps_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.GpsFixed,
                    contentDescription = "Use device GPS",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (hasLocationPermission) "Use Live Device GPS" else "Grant GPS Permission & Lock")
            }

            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Search city or region (e.g., Seattle, Manila)...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search") },
                trailingIcon = {
                    if (isSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("location_search_input")
            )

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (searchResults.isNotEmpty()) {
                    item {
                        Text(
                            text = "SEARCH RESULTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(searchResults) { loc ->
                        LocationRowItem(
                            location = loc,
                            isPinned = pinnedLocations.any {
                                kotlin.math.abs(it.latitude - loc.latitude) < 0.02 &&
                                    kotlin.math.abs(it.longitude - loc.longitude) < 0.02
                            },
                            isSelected = currentLocation?.displayName == loc.displayName && !currentLocation.isDeviceGps,
                            onSelect = { onSelectLocation(loc) },
                            onTogglePin = { onTogglePin(loc) }
                        )
                    }
                } else {
                    if (pinnedLocations.isNotEmpty()) {
                        item {
                            Text(
                                text = "PINNED WATCH ZONES",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(pinnedLocations) { loc ->
                            LocationRowItem(
                                location = loc,
                                isPinned = true,
                                isSelected = currentLocation?.displayName == loc.displayName,
                                onSelect = { onSelectLocation(loc) },
                                onTogglePin = { onTogglePin(loc) }
                            )
                        }
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "GLOBAL SECTORS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    items(quickZones) { loc ->
                        LocationRowItem(
                            location = loc,
                            isPinned = pinnedLocations.any { it.displayName == loc.displayName },
                            isSelected = currentLocation?.displayName == loc.displayName,
                            onSelect = { onSelectLocation(loc) },
                            onTogglePin = { onTogglePin(loc) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LocationRowItem(
    location: LocationPoint,
    isPinned: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTogglePin: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = location.displayName,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = location.displayName,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${location.adminArea.ifEmpty { "Global" }} • ${GeoMath.formatCoordinates(location.latitude, location.longitude)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = if (isPinned) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (isPinned) "Unpin watch zone" else "Pin watch zone",
                    tint = if (isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
