package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.HazardEvent
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.UnitFormatter
import com.example.ui.theme.CyanBeacon
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.accentColor
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private data class PlottedBlip(
    val hazard: HazardEvent,
    val center: Offset,
    val color: Color
)

@Composable
fun ThreatRadarCard(
    hazards: List<HazardEvent>,
    radiusKm: Int,
    useImperial: Boolean = false,
    onHazardClick: (HazardEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar_sweep")
    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep_angle"
    )
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blip_pulse"
    )

    val textMeasurer = rememberTextMeasurer()
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    var plottedBlips by remember { mutableStateOf<List<PlottedBlip>>(emptyList()) }

    val spatialHazards = remember(hazards) {
        hazards.filter { it.latitude != null && it.longitude != null }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("threat_radar_card"),
        shape = MaterialTheme.shapes.large,
        color = surfaceColor,
        tonalElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .border(1.dp, outlineColor.copy(alpha = 0.55f), MaterialTheme.shapes.large)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PROXIMITY RADAR",
                        style = MaterialTheme.typography.labelMedium,
                        color = primaryColor
                    )
                    Text(
                        text = "Range ${UnitFormatter.formatDistanceKm(radiusKm.toDouble(), useImperial)} • ${spatialHazards.size} localized / ${hazards.size} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = labelColor
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(primaryColor.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(primaryColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "LIVE SCAN",
                        style = MaterialTheme.typography.labelSmall,
                        color = primaryColor
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.08f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(plottedBlips) {
                            detectTapGestures { tapOffset ->
                                val hit = plottedBlips.minByOrNull {
                                    hypot(it.center.x - tapOffset.x, it.center.y - tapOffset.y)
                                }
                                if (hit != null && hypot(hit.center.x - tapOffset.x, hit.center.y - tapOffset.y) <= 44f) {
                                    onHazardClick(hit.hazard)
                                }
                            }
                        }
                ) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = min(size.width, size.height) * 0.44f
                    val ringStroke = Stroke(
                        width = 1.4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )

                    // Subtle radial background glow
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = 0.10f),
                                primaryColor.copy(alpha = 0.02f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = maxRadius
                        ),
                        radius = maxRadius,
                        center = center
                    )

                    // Concentric range rings
                    val ringFractions = listOf(0.33f, 0.66f, 1.0f)
                    ringFractions.forEachIndexed { idx, frac ->
                        val r = maxRadius * frac
                        drawCircle(
                            color = outlineColor.copy(alpha = if (idx == 2) 0.7f else 0.45f),
                            radius = r,
                            center = center,
                            style = if (idx == 2) Stroke(width = 1.8f) else ringStroke
                        )
                        val ringLabel = UnitFormatter.formatCompactRadarRingKm(radiusKm * frac.toDouble(), useImperial)
                        drawRingLabel(
                            textMeasurer = textMeasurer,
                            label = ringLabel,
                            pos = Offset(center.x + 6f, center.y - r + 4f),
                            color = labelColor.copy(alpha = 0.75f)
                        )
                    }

                    // Crosshair axes
                    drawLine(
                        color = outlineColor.copy(alpha = 0.4f),
                        start = Offset(center.x - maxRadius, center.y),
                        end = Offset(center.x + maxRadius, center.y),
                        strokeWidth = 1.2f
                    )
                    drawLine(
                        color = outlineColor.copy(alpha = 0.4f),
                        start = Offset(center.x, center.y - maxRadius),
                        end = Offset(center.x, center.y + maxRadius),
                        strokeWidth = 1.2f
                    )

                    // Cardinal labels
                    drawRingLabel(textMeasurer, "N", Offset(center.x - 5f, center.y - maxRadius - 22f), primaryColor)
                    drawRingLabel(textMeasurer, "S", Offset(center.x - 5f, center.y + maxRadius + 6f), labelColor)
                    drawRingLabel(textMeasurer, "E", Offset(center.x + maxRadius + 8f, center.y - 8f), labelColor)
                    drawRingLabel(textMeasurer, "W", Offset(center.x - maxRadius - 22f, center.y - 8f), labelColor)

                    // Sweep wedge
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.14f to primaryColor.copy(alpha = 0.24f),
                            0.18f to primaryColor.copy(alpha = 0.0f),
                            1.0f to Color.Transparent,
                            center = center
                        ),
                        startAngle = sweepAngle - 90f,
                        sweepAngle = 62f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = Size(maxRadius * 2f, maxRadius * 2f)
                    )

                    // Sweep leading beam
                    val sweepRad = Math.toRadians((sweepAngle - 90.0))
                    val beamEnd = Offset(
                        center.x + (maxRadius * cos(sweepRad)).toFloat(),
                        center.y + (maxRadius * sin(sweepRad)).toFloat()
                    )
                    drawLine(
                        color = primaryColor.copy(alpha = 0.65f),
                        start = center,
                        end = beamEnd,
                        strokeWidth = 2.0f
                    )

                    // Center user beacon
                    drawCircle(
                        color = CyanBeacon.copy(alpha = 0.24f),
                        radius = 12f,
                        center = center
                    )
                    drawCircle(
                        color = CyanBeacon,
                        radius = 5.5f,
                        center = center
                    )

                    // Plot spatial hazards
                    val newBlips = mutableListOf<PlottedBlip>()
                    val displayHazards = spatialHazards.take(18)
                    displayHazards.forEachIndexed { idx, hazard ->
                        val dist = hazard.distanceKm ?: 0.0
                        val normDist = (dist / radiusKm.toDouble()).coerceIn(0.08, 0.96).toFloat()
                        val angleDeg = hazard.bearingDegrees ?: ((idx * 47.0) % 360.0)
                        val rad = Math.toRadians(angleDeg - 90.0)
                        val bx = center.x + (maxRadius * normDist * cos(rad)).toFloat()
                        val by = center.y + (maxRadius * normDist * sin(rad)).toFloat()
                        val blipCenter = Offset(bx, by)
                        val blipColor = hazard.severity.accentColor()

                        if (hazard.severity.rank >= ThreatSeverity.MODERATE.rank) {
                            drawCircle(
                                color = blipColor.copy(alpha = (0.35f / pulseRadius).coerceIn(0.05f, 0.35f)),
                                radius = 10f * pulseRadius,
                                center = blipCenter
                            )
                        }
                        drawCircle(
                            color = blipColor.copy(alpha = 0.28f),
                            radius = 10f,
                            center = blipCenter
                        )
                        drawCircle(
                            color = blipColor,
                            radius = 5.5f,
                            center = blipCenter
                        )
                        newBlips += PlottedBlip(hazard, blipCenter, blipColor)
                    }
                    plottedBlips = newBlips
                }
            }

            Spacer(Modifier.height(8.dp))

            // Legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                LegendDot("Critical", ThreatSeverity.CRITICAL.accentColor())
                LegendDot("High", ThreatSeverity.HIGH.accentColor())
                LegendDot("Moderate", ThreatSeverity.MODERATE.accentColor())
                LegendDot("Advisory", ThreatSeverity.ADVISORY.accentColor())
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRingLabel(
    textMeasurer: TextMeasurer,
    label: String,
    pos: Offset,
    color: Color
) {
    val result = textMeasurer.measure(
        text = label,
        style = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.5.sp,
            color = color
        )
    )
    drawText(result, topLeft = pos)
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
