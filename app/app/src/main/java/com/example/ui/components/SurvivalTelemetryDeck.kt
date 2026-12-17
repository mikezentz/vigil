package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Masks
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.DailyConditionPoint
import com.example.domain.model.DetectedTrackerSignal
import com.example.domain.model.HourlyConditionPoint
import com.example.domain.model.LocalConditions
import com.example.domain.model.LocationPoint
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.TrackerTrustStatus
import com.example.domain.util.GeoMath
import com.example.domain.util.SlippyTileMath
import com.example.domain.util.SunEventHelper
import com.example.domain.util.UnitFormatter
import com.example.domain.util.WmoWeatherMapper
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.accentColor
import java.util.Locale

@Composable
fun CoordinatesAndSunCard(
    location: LocationPoint,
    conditions: LocalConditions?,
    useImperial: Boolean = false,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sunEvent = remember(conditions) {
        SunEventHelper.computeNextSunEvent(conditions)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onOpenMap)
            .testTag("coords_sun_card")
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Explore,
                        contentDescription = "GPS coordinates",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "POSITION, ELEVATION & SOLAR WINDOW",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                conditions?.elevationMeters?.let { elev ->
                    Text(
                        text = UnitFormatter.formatElevation(elev, useImperial),
                        style = TelemetryMonoStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "LAT / LON",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%.4f°, %.4f°",
                            location.latitude,
                            location.longitude
                        ),
                        style = TelemetryMonoStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = SlippyTileMath.formatDms(location.latitude, location.longitude),
                        style = TelemetryMonoStyle.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (sunEvent?.isSunriseNext == true) Icons.Rounded.WbTwilight else Icons.Rounded.NightsStay,
                            contentDescription = "Next sun event",
                            tint = Color(0xFFFFB74D),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "NEXT SUN EVENT",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = sunEvent?.remainingFormatted ?: "Sampling...",
                                style = TelemetryMonoStyle.copy(
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = Color(0xFFFFCC80),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            sunEvent?.let {
                                Text(
                                    text = "${it.label} at ${it.localTimeFormatted} local",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ComprehensiveSafetyTelemetryDeck(
    conditions: LocalConditions,
    useImperial: Boolean,
    onOpenFullEnvironment: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uv = conditions.uvIndex
    val uvLabel = when {
        uv == null -> "—"
        uv >= 11.0 -> "${"%.1f".format(uv)} Extreme"
        uv >= 8.0 -> "${"%.1f".format(uv)} Very High"
        uv >= 6.0 -> "${"%.1f".format(uv)} High"
        uv >= 3.0 -> "${"%.1f".format(uv)} Moderate"
        else -> "${"%.1f".format(uv)} Low"
    }
    val uvAccent = when {
        (uv ?: 0.0) >= 8.0 -> ThreatSeverity.HIGH.accentColor()
        (uv ?: 0.0) >= 6.0 -> ThreatSeverity.MODERATE.accentColor()
        else -> MaterialTheme.colorScheme.primary
    }

    val pressureNote = when {
        conditions.pressureHpa < 1002.0 -> "Low • Storm/drop"
        conditions.pressureHpa > 1022.0 -> "High • Stable"
        useImperial -> "${conditions.pressureHpa.toInt()} hPa"
        else -> String.format(Locale.US, "%.2f inHg", conditions.pressureHpa * UnitFormatter.HPA_TO_INHG)
    }

    val fireSpreadAlert = conditions.humidityPercent <= 25 && conditions.windGustsKmh >= 30.0
    val dewPointStr = conditions.dewPointC?.let { "Dew ${formatTemp(it, useImperial)}" }
        ?: if (fireSpreadAlert) "High Fire Spread" else "RH readings"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SURVIVAL & SAFETY READINGS",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Full View ›",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenFullEnvironment)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        // Row 1: Temp & Humidity
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SafetyMetricTile(
                icon = Icons.Rounded.Thermostat,
                label = "TEMPERATURE",
                value = formatTemp(conditions.temperatureC, useImperial),
                sub = "Feels ${formatTemp(conditions.apparentTemperatureC, useImperial)} • ${WmoWeatherMapper.describe(conditions.weatherCode)}",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            SafetyMetricTile(
                icon = Icons.Rounded.WaterDrop,
                label = "HUMIDITY / DEW",
                value = "${conditions.humidityPercent}%",
                sub = dewPointStr,
                accent = if (fireSpreadAlert) ThreatSeverity.HIGH.accentColor() else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: Barometric Pressure & UV Index
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SafetyMetricTile(
                icon = Icons.Rounded.Compress,
                label = "BAROMETRIC",
                value = UnitFormatter.formatPressure(conditions.pressureHpa, useImperial),
                sub = pressureNote,
                accent = if (conditions.pressureHpa < 1002.0) ThreatSeverity.MODERATE.accentColor() else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            SafetyMetricTile(
                icon = Icons.Rounded.WbSunny,
                label = "UV INDEX",
                value = uvLabel,
                sub = if ((uv ?: 0.0) >= 6.0) "SPF 30+ & eye gear" else "Low solar burn risk",
                accent = uvAccent,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 3: Wind/Gusts & Visibility / Cloud / Precip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SafetyMetricTile(
                icon = Icons.Rounded.Air,
                label = "WIND / GUSTS",
                value = UnitFormatter.formatWindSpeedAndGusts(conditions.windSpeedKmh, conditions.windGustsKmh, useImperial),
                sub = "From ${GeoMath.compassCardinal(conditions.windDirectionDeg.toDouble())} (${conditions.windDirectionDeg}°)",
                accent = if (conditions.windGustsKmh >= 55) ThreatSeverity.MODERATE.accentColor() else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            SafetyMetricTile(
                icon = Icons.Rounded.Visibility,
                label = "VISIBILITY / SKY",
                value = conditions.visibilityMeters?.let {
                    UnitFormatter.formatVisibility(it, useImperial)
                } ?: "—",
                sub = "Clouds ${conditions.cloudCoverPercent}% • Precip ${UnitFormatter.formatPrecipitation(conditions.precipitationMm, useImperial)}",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 4: Air Quality & Space Weather Kp
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SafetyMetricTile(
                icon = Icons.Rounded.Masks,
                label = "AIR / CO TOX",
                value = conditions.usAqi?.let { "AQI $it" } ?: "—",
                sub = buildString {
                    conditions.pm25?.let { append("PM2.5 ${"%.0f".format(it)}") } ?: append("Sampling")
                    conditions.carbonMonoxide?.let { append(" • CO ${it.toInt()}") }
                },
                accent = when (conditions.usAqi ?: 0) {
                    in 151..Int.MAX_VALUE -> ThreatSeverity.HIGH.accentColor()
                    in 101..150 -> ThreatSeverity.MODERATE.accentColor()
                    else -> ThreatSeverity.NORMAL.accentColor()
                },
                modifier = Modifier.weight(1f)
            )
            SafetyMetricTile(
                icon = Icons.Rounded.LocalFireDepartment,
                label = "FIRE & Kp INDEX",
                value = if (fireSpreadAlert) "HIGH FIRE" else "Kp ${conditions.kpIndex?.let { "%.1f".format(it) } ?: "—"}",
                sub = if (fireSpreadAlert) {
                    "RH ${conditions.humidityPercent}% + Gust ${UnitFormatter.formatWindSpeed(conditions.windGustsKmh, useImperial)}"
                } else {
                    "Magnetosphere & WUI"
                },
                accent = if (fireSpreadAlert || (conditions.kpIndex ?: 0.0) >= 5.0) {
                    ThreatSeverity.MODERATE.accentColor()
                } else {
                    MaterialTheme.colorScheme.secondary
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun WeatherForecastStripCard(
    hourly: List<HourlyConditionPoint>,
    daily: List<DailyConditionPoint>,
    useImperial: Boolean,
    modifier: Modifier = Modifier
) {
    if (hourly.isEmpty() && daily.isEmpty()) return

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("weather_forecast_card")
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "12-HOUR & MULTI-DAY FORECAST",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (hourly.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(hourly, key = { it.timeIso }) { pt ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = pt.hourLabel,
                                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = formatTemp(pt.temperatureC, useImperial),
                                    style = TelemetryMonoStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "${pt.precipitationProbability}% rain",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (pt.precipitationProbability >= 45) Color(0xFF4FC3F7)
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = UnitFormatter.formatWindSpeed(pt.windSpeedKmh, useImperial),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (daily.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    daily.take(4).forEach { day ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = day.dayLabel,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.width(54.dp)
                            )
                            Text(
                                text = WmoWeatherMapper.describe(day.weatherCode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${day.precipProbMax}%",
                                style = TelemetryMonoStyle.copy(fontSize = 11.5.sp),
                                color = Color(0xFF4FC3F7),
                                modifier = Modifier.padding(end = 10.dp)
                            )
                            Text(
                                text = "${formatTemp(day.tempMinC, useImperial)} / ${formatTemp(day.tempMaxC, useImperial)}",
                                style = TelemetryMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CounterTrackingAlertCard(
    surfacedTrackers: List<DetectedTrackerSignal>,
    onWhitelistTracker: (DetectedTrackerSignal) -> Unit,
    onBlacklistTracker: (DetectedTrackerSignal) -> Unit,
    modifier: Modifier = Modifier
) {
    if (surfacedTrackers.isEmpty()) return
    val accent = ThreatSeverity.CRITICAL.accentColor()

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("counter_tracking_card")
    ) {
        Column(
            modifier = Modifier
                .border(
                    width = 1.5.dp,
                    color = accent.copy(alpha = 0.85f),
                    shape = MaterialTheme.shapes.large
                )
                .background(accent.copy(alpha = 0.12f))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.BluetoothSearching,
                    contentDescription = "Suspected tracker detected",
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "POSSIBLE TRACKER DETECTED (${surfacedTrackers.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent
                    )
                    Text(
                        text = "Continuous background BLE monitor flagged a following or blacklisted tag.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            surfacedTrackers.forEach { tracker ->
                val isBlacklisted = tracker.trustStatus == TrackerTrustStatus.BLACKLISTED
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .border(
                                1.dp,
                                accent.copy(alpha = 0.4f),
                                MaterialTheme.shapes.medium
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${tracker.vendorLabel} (${tracker.macAddress})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (isBlacklisted) "BLACKLISTED" else "${tracker.rssi} dBm",
                                style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                                color = accent
                            )
                        }
                        Text(
                            text = tracker.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onWhitelistTracker(tracker) },
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("whitelist_tracker_${tracker.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircleOutline,
                                    contentDescription = "Whitelist tracker",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Whitelist")
                            }
                            if (!isBlacklisted) {
                                FilledTonalButton(
                                    onClick = { onBlacklistTracker(tracker) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("blacklist_tracker_${tracker.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Block,
                                        contentDescription = "Blacklist tracker",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Blacklist")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyMetricTile(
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
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.medium
                )
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
