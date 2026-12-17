package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.GarminWatchBridgeState
import com.example.domain.model.SituationalSnapshot
import com.example.domain.util.SunEventHelper
import com.example.domain.util.UnitFormatter
import com.example.ui.theme.SeverityClear
import com.example.ui.theme.TelemetryMonoStyle
import com.example.ui.theme.accentColor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private enum class FenixPreviewMode(val label: String) {
    AMOLED("AMOLED"),
    AOD("AOD Sleep"),
    SOLAR("Solar MIP")
}

@Composable
fun GarminFenix8BridgeCard(
    snapshot: SituationalSnapshot?,
    useImperial: Boolean,
    suspectedTrackerCount: Int,
    bridgeEnabled: Boolean,
    bridgeState: GarminWatchBridgeState,
    onSetBridgeEnabled: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var previewMode by remember { mutableStateOf(FenixPreviewMode.AMOLED) }
    var copiedNotice by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("garmin_fenix8_bridge_card")
    ) {
        Column(
            modifier = Modifier
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    MaterialTheme.shapes.large
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Watch,
                        contentDescription = "Garmin Fenix 8 watch face",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "GARMIN FENIX 8 WATCH FACE & BRIDGE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val liveColor = if (bridgeState.isRunning) SeverityClear else MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    text = if (bridgeState.isRunning) "LIVE" else "OFF",
                    style = TelemetryMonoStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                    color = liveColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(liveColor.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Live circular Fenix 8 watch preview reflecting actual Vigil snapshot
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Fenix8InteractiveWatchPreview(
                    snapshot = snapshot,
                    useImperial = useImperial,
                    suspectedTrackerCount = suspectedTrackerCount,
                    mode = previewMode
                )
            }

            // Mode selector: AMOLED / AOD Sleep / Solar MIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FenixPreviewMode.entries.forEach { mode ->
                    FilterChip(
                        selected = previewMode == mode,
                        onClick = { previewMode = mode },
                        label = { Text(mode.label) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("fenix_preview_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }

            // Local Loopback Bridge Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Local Phone-to-Watch Bridge",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Serves Vigil JSON strictly on 127.0.0.1:${bridgeState.port} (loopback only, zero cloud or Google traffic)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = bridgeEnabled,
                    onCheckedChange = onSetBridgeEnabled,
                    modifier = Modifier.testTag("garmin_bridge_switch")
                )
            }

            // Status readout & copy endpoint button
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = bridgeState.endpointUrl,
                        style = TelemetryMonoStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val syncSummary = buildString {
                        append(bridgeState.statusNote)
                        if (bridgeState.servedRequestCount > 0) {
                            append(" • ")
                            append(bridgeState.servedRequestCount)
                            append(" syncs")
                            bridgeState.lastServedEpochMs?.let {
                                append(" (")
                                append(formatRelativeTime(it))
                                append(")")
                            }
                        }
                    }
                    Text(
                        text = syncSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(bridgeState.endpointUrl))
                    copiedNotice = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("copy_garmin_endpoint_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Copy local bridge endpoint",
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (copiedNotice) "Copied Local Endpoint URL" else "Copy Bridge Endpoint URL")
            }

            Text(
                text = "Connect IQ Setup: Export this project, open the garmin-fenix8-watchface folder in VS Code with Garmin Monkey C, build for fenix843mm / fenix847mm / fenix8solar47mm / fenix8solar51mm, and sideload to GARMIN/APPS/. Enable Persistent Status Notification above if you want the bridge active while your screen is locked.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Fenix8InteractiveWatchPreview(
    snapshot: SituationalSnapshot?,
    useImperial: Boolean,
    suspectedTrackerCount: Int,
    mode: FenixPreviewMode
) {
    val score = snapshot?.threatScore ?: 0
    val level = snapshot?.overallThreatLevel
    val accent = level?.accentColor() ?: SeverityClear
    val isAod = mode == FenixPreviewMode.AOD
    val isSolar = mode == FenixPreviewMode.SOLAR

    val faceBg = when (mode) {
        FenixPreviewMode.AMOLED -> Color(0xFF05080D)
        FenixPreviewMode.AOD -> Color(0xFF000000)
        FenixPreviewMode.SOLAR -> Color(0xFF10161B)
    }
    val bezelOuter = Color(0xFF2B323B)
    val bezelInner = Color(0xFF171C23)
    val primaryText = if (isAod) Color(0xFF94A3B8) else Color(0xFFF1F5F9)
    val secondaryText = if (isAod) Color(0xFF475569) else Color(0xFF94A3B8)
    val activeAccent = if (isAod) accent.copy(alpha = 0.55f) else accent

    val now = remember { Date() }
    val timeStr = remember(now) { SimpleDateFormat("HH:mm", Locale.US).format(now) }
    val secStr = remember(now) { SimpleDateFormat("ss", Locale.US).format(now) }
    val dateStr = remember(now) { SimpleDateFormat("EEE dd MMM", Locale.US).format(now).uppercase(Locale.US) }

    val cond = snapshot?.conditions
    val tempStr = cond?.let { UnitFormatter.formatTemperature(it.temperatureC, useImperial) } ?: "--"
    val windStr = cond?.let { UnitFormatter.formatWindSpeed(it.windSpeedKmh, useImperial) } ?: "--"
    val aqiStr = cond?.usAqi?.let { "AQI $it" } ?: "AQI --"
    val nextSun = cond?.let { SunEventHelper.computeNextSunEvent(it) }
    val topAlert = snapshot?.hazards?.firstOrNull()?.title
    val footerLine = when {
        suspectedTrackerCount > 0 -> "BLE TRACKER ALERT ($suspectedTrackerCount)"
        !topAlert.isNullOrBlank() && score >= 45 -> topAlert
        nextSun != null -> "${nextSun.label.uppercase(Locale.US)} ${nextSun.localTimeFormatted} (${nextSun.remainingFormatted.removePrefix("Sunrise in ").removePrefix("Sunset in ")})"
        else -> snapshot?.location?.displayName ?: "READY"
    }

    Box(
        modifier = Modifier
            .size(236.dp)
            .clip(CircleShape)
            .background(bezelOuter)
            .padding(9.dp)
            .clip(CircleShape)
            .background(bezelInner)
            .padding(4.dp)
            .clip(CircleShape)
            .background(faceBg),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = if (isSolar) 5.dp.toPx() else 6.dp.toPx()
            val inset = 8.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            // Outer bezel tick marks (60 tactical minute markers)
            if (!isAod) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val outerR = size.minDimension / 2f - 1.5.dp.toPx()
                for (i in 0 until 60) {
                    val angleRad = Math.toRadians((i * 6 - 90).toDouble())
                    val isMajor = i % 5 == 0
                    val innerR = outerR - if (isMajor) 5.dp.toPx() else 2.5.dp.toPx()
                    drawLine(
                        color = if (isMajor) Color(0xFF475569) else Color(0xFF1E293B),
                        start = Offset(
                            cx + (innerR * cos(angleRad)).toFloat(),
                            cy + (innerR * sin(angleRad)).toFloat()
                        ),
                        end = Offset(
                            cx + (outerR * cos(angleRad)).toFloat(),
                            cy + (outerR * sin(angleRad)).toFloat()
                        ),
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.8.dp.toPx()
                    )
                }
            }

            // Threat arc track (270 degrees bottom-open or top-centered)
            if (!isAod) {
                drawArc(
                    color = Color(0xFF1E293B),
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
            val sweep = 270f * (score.coerceIn(0, 100) / 100f).coerceAtLeast(0.04f)
            drawArc(
                color = activeAccent,
                startAngle = 135f,
                sweepAngle = if (isAod) 24f else sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = if (isAod) 2.5.dp.toPx() else strokePx, cap = StrokeCap.Round)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top threat badge
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (isAod) "VIGIL • $score" else "${(level?.label ?: "CLEAR").uppercase(Locale.US)} • $score",
                    color = activeAccent,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp
                )
                if (!isAod) {
                    Text(
                        text = snapshot?.location?.displayName?.uppercase(Locale.US) ?: "FENIX 8",
                        color = secondaryText,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Hero Time + Date
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeStr,
                        color = primaryText,
                        fontSize = if (isAod) 36.sp else 38.sp,
                        fontWeight = if (isAod) FontWeight.Light else FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                    if (!isAod) {
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = secStr,
                            color = activeAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                }
                Text(
                    text = dateStr,
                    color = secondaryText,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.6.sp
                )
            }

            // Tactical data strip + bottom alert/sun ticker
            if (!isAod) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "$tempStr  •  $windStr  •  $aqiStr",
                        color = primaryText,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = footerLine,
                        color = if (suspectedTrackerCount > 0 || score >= 65) activeAccent else secondaryText,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Text(
                    text = "${snapshot?.hazards?.size ?: 0} SIG • $tempStr",
                    color = secondaryText,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
