package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.LocationPoint
import com.example.domain.model.OfflineMapSectorStatus
import com.example.domain.model.OfflineMapSummary
import com.example.domain.util.GeoMath
import com.example.domain.util.SlippyTileMath
import com.example.domain.util.UnitFormatter
import com.example.ui.components.formatRelativeTime
import com.example.ui.theme.TelemetryMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun OfflineTerrainMapScreen(
    location: LocationPoint,
    elevationMeters: Double?,
    useImperial: Boolean,
    mapSummary: OfflineMapSummary,
    loadTileBitmap: suspend (Int, Int, Int) -> Bitmap?,
    onDownloadNow: () -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by remember { mutableIntStateOf(9) }
    var viewLat by remember(location.latitude) { mutableDoubleStateOf(location.latitude) }
    var viewLon by remember(location.longitude) { mutableDoubleStateOf(location.longitude) }
    var waypoint by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val tileCache = remember { mutableStateMapOf<String, Bitmap?>() }

    val activeSector = remember(mapSummary.coveredSectors, location) {
        mapSummary.coveredSectors.minByOrNull {
            GeoMath.haversineDistanceKm(it.centerLat, it.centerLon, location.latitude, location.longitude)
        }
    }
    val elevationPoints = remember(activeSector?.elevationGridCsv) {
        activeSector?.elevationGridCsv
            ?.split(",")
            ?.mapNotNull { it.trim().toDoubleOrNull() }
            .orEmpty()
    }

    // Load visible tiles from disk asynchronously whenever center/zoom changes
    val (centerTileX, centerTileY) = remember(viewLat, viewLon, zoom) {
        SlippyTileMath.latLonToTileFractional(viewLat, viewLon, zoom)
    }
    LaunchedEffect(zoom, floor(centerTileX).toInt(), floor(centerTileY).toInt(), mapSummary.totalTiles) {
        val baseX = floor(centerTileX).toInt()
        val baseY = floor(centerTileY).toInt()
        val n = 1 shl zoom
        withContext(Dispatchers.IO) {
            for (dx in -2..2) {
                for (dy in -2..2) {
                    val tx = ((baseX + dx) % n + n) % n
                    val ty = (baseY + dy).coerceIn(0, n - 1)
                    val key = "$zoom/$tx/$ty"
                    if (!tileCache.containsKey(key) || tileCache[key] == null) {
                        val bmp = loadTileBitmap(zoom, tx, ty)
                        if (bmp != null) {
                            tileCache[key] = bmp
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .testTag("offline_map_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    val rangeTitle = if (useImperial) "100-MILE OFFLINE NAVIGATION" else "161-KM OFFLINE NAVIGATION"
                    Text(
                        text = rangeTitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Terrain Map & Dead Reckoning",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                MaterialTheme.shapes.large
                            )
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${location.displayName} • Z$zoom",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = SlippyTileMath.formatDms(location.latitude, location.longitude),
                                    style = TelemetryMonoStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilledTonalIconButton(
                                    onClick = { zoom = (zoom - 1).coerceAtLeast(7) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
                                }
                                FilledTonalIconButton(
                                    onClick = { zoom = (zoom + 1).coerceAtMost(13) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
                                }
                                FilledTonalIconButton(
                                    onClick = {
                                        viewLat = location.latitude
                                        viewLon = location.longitude
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.GpsFixed, contentDescription = "Recenter on current position")
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .clip(MaterialTheme.shapes.medium)
                                .background(Color(0xFF0A121B))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                    MaterialTheme.shapes.medium
                                )
                                .pointerInput(zoom) {
                                    detectTransformGestures { _, pan, gestureZoom, _ ->
                                        val tilePx = 256f
                                        val (cx, cy) = SlippyTileMath.latLonToTileFractional(viewLat, viewLon, zoom)
                                        val nextX = cx - (pan.x / tilePx)
                                        val nextY = cy - (pan.y / tilePx)
                                        val (nLat, nLon) = SlippyTileMath.tileFractionalToLatLon(nextX, nextY, zoom)
                                        viewLat = nLat.coerceIn(-82.0, 82.0)
                                        viewLon = ((nLon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
                                        if (gestureZoom > 1.25f) zoom = (zoom + 1).coerceAtMost(13)
                                        else if (gestureZoom < 0.78f) zoom = (zoom - 1).coerceAtLeast(7)
                                    }
                                }
                                .pointerInput(zoom, viewLat, viewLon) {
                                    detectTapGestures { tapOffset ->
                                        val tilePx = 256.0
                                        val (cx, cy) = SlippyTileMath.latLonToTileFractional(viewLat, viewLon, zoom)
                                        val dxTiles = (tapOffset.x - size.width / 2.0) / tilePx
                                        val dyTiles = (tapOffset.y - size.height / 2.0) / tilePx
                                        val (tapLat, tapLon) = SlippyTileMath.tileFractionalToLatLon(
                                            cx + dxTiles,
                                            cy + dyTiles,
                                            zoom
                                        )
                                        waypoint = tapLat to tapLon
                                    }
                                }
                                .testTag("offline_terrain_canvas")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val tilePx = 256f
                                val n = 1 shl zoom
                                val (fracX, fracY) = SlippyTileMath.latLonToTileFractional(viewLat, viewLon, zoom)
                                val baseX = floor(fracX).toInt()
                                val baseY = floor(fracY).toInt()
                                val centerCanvasX = size.width / 2f
                                val centerCanvasY = size.height / 2f

                                // Draw cached terrain PNG tiles
                                for (dx in -2..2) {
                                    for (dy in -2..2) {
                                        val tx = ((baseX + dx) % n + n) % n
                                        val ty = (baseY + dy).coerceIn(0, n - 1)
                                        val screenX = centerCanvasX + ((baseX + dx - fracX) * tilePx).toFloat()
                                        val screenY = centerCanvasY + ((baseY + dy - fracY) * tilePx).toFloat()
                                        if (screenX + tilePx < 0 || screenX > size.width || screenY + tilePx < 0 || screenY > size.height) {
                                            continue
                                        }
                                        val key = "$zoom/$tx/$ty"
                                        val bmp = tileCache[key]
                                        if (bmp != null) {
                                            drawImage(
                                                image = bmp.asImageBitmap(),
                                                dstOffset = IntOffset(screenX.roundToInt(), screenY.roundToInt()),
                                                dstSize = IntSize(tilePx.roundToInt() + 1, tilePx.roundToInt() + 1)
                                            )
                                        } else {
                                            // Fallback vector topo grid cell when tile isn't cached yet
                                            drawRect(
                                                color = Color(0xFF101C28),
                                                topLeft = Offset(screenX, screenY),
                                                size = androidx.compose.ui.geometry.Size(tilePx, tilePx)
                                            )
                                            drawRect(
                                                color = Color(0xFF1E3245),
                                                topLeft = Offset(screenX, screenY),
                                                size = androidx.compose.ui.geometry.Size(tilePx, tilePx),
                                                style = Stroke(width = 1f)
                                            )
                                        }
                                    }
                                }

                                // Draw elevation contour grid nodes if available
                                if (elevationPoints.size == 25 && activeSector != null) {
                                    val minEl = elevationPoints.minOrNull() ?: 0.0
                                    val maxEl = (elevationPoints.maxOrNull() ?: 1.0).coerceAtLeast(minEl + 1.0)
                                    val dLat = SlippyTileMath.ONE_HUNDRED_MILES_KM / 111.32
                                    val cosLat = cos(Math.toRadians(activeSector.centerLat)).coerceAtLeast(0.15)
                                    val dLon = SlippyTileMath.ONE_HUNDRED_MILES_KM / (111.32 * cosLat)
                                    var idx = 0
                                    for (row in -2..2) {
                                        for (col in -2..2) {
                                            val el = elevationPoints[idx++]
                                            val pLat = activeSector.centerLat + (row / 2.0) * dLat
                                            val pLon = activeSector.centerLon + (col / 2.0) * dLon
                                            val (pxTile, pyTile) = SlippyTileMath.latLonToTileFractional(pLat, pLon, zoom)
                                            val sx = centerCanvasX + ((pxTile - fracX) * tilePx).toFloat()
                                            val sy = centerCanvasY + ((pyTile - fracY) * tilePx).toFloat()
                                            val norm = ((el - minEl) / (maxEl - minEl)).toFloat().coerceIn(0f, 1f)
                                            drawCircle(
                                                color = Color(0xFF26C6DA).copy(alpha = 0.14f + norm * 0.2f),
                                                radius = 22f,
                                                center = Offset(sx, sy)
                                            )
                                        }
                                    }
                                }

                                // User GPS position marker & 25/50/100-mile offline range rings
                                val (userTileX, userTileY) = SlippyTileMath.latLonToTileFractional(
                                    location.latitude,
                                    location.longitude,
                                    zoom
                                )
                                val ux = centerCanvasX + ((userTileX - fracX) * tilePx).toFloat()
                                val uy = centerCanvasY + ((userTileY - fracY) * tilePx).toFloat()

                                val metersPerPixel =
                                    156543.03392 * cos(Math.toRadians(location.latitude)) / (1 shl zoom).toDouble()
                                listOf(40_233.6, 80_467.2, 160_934.0).forEachIndexed { idx, meters ->
                                    val radiusPx = (meters / metersPerPixel).toFloat()
                                    if (radiusPx in 14f..2200f) {
                                        drawCircle(
                                            color = if (idx == 2) Color(0xFF26C6DA).copy(alpha = 0.65f)
                                            else Color(0xFF26C6DA).copy(alpha = 0.35f),
                                            radius = radiusPx,
                                            center = Offset(ux, uy),
                                            style = Stroke(
                                                width = if (idx == 2) 2.5f else 1.5f,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                            )
                                        )
                                    }
                                }

                                // Draw bearing line to active offline waypoint
                                waypoint?.let { (wLat, wLon) ->
                                    val (wxTile, wyTile) = SlippyTileMath.latLonToTileFractional(wLat, wLon, zoom)
                                    val wx = centerCanvasX + ((wxTile - fracX) * tilePx).toFloat()
                                    val wy = centerCanvasY + ((wyTile - fracY) * tilePx).toFloat()
                                    drawLine(
                                        color = Color(0xFFFFB300),
                                        start = Offset(ux, uy),
                                        end = Offset(wx, wy),
                                        strokeWidth = 3f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 6f), 0f)
                                    )
                                    drawCircle(
                                        color = Color(0xFFFFB300),
                                        radius = 10f,
                                        center = Offset(wx, wy)
                                    )
                                    drawCircle(
                                        color = Color(0xFF0A121B),
                                        radius = 4f,
                                        center = Offset(wx, wy)
                                    )
                                }

                                // User beacon
                                drawCircle(
                                    color = Color(0xFF26C6DA).copy(alpha = 0.28f),
                                    radius = 18f,
                                    center = Offset(ux, uy)
                                )
                                drawCircle(
                                    color = Color(0xFF26C6DA),
                                    radius = 8f,
                                    center = Offset(ux, uy)
                                )
                            }

                            // North badge overlay
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xCC0D1721),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Explore,
                                        contentDescription = "True North up",
                                        tint = Color(0xFF26C6DA),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (useImperial) "N ↑ • 25 / 50 / 100 MI RINGS" else "N ↑ • 40 / 80 / 161 KM RINGS",
                                        style = TelemetryMonoStyle.copy(fontSize = 10.sp),
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val currentElevText = elevationMeters?.let {
                            UnitFormatter.formatElevation(it, useImperial)
                        } ?: "Elevation sampling..."

                        Text(
                            text = "Tap map to set offline waypoint bearing • Elev: $currentElevText",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        waypoint?.let { (wLat, wLon) ->
                            Spacer(Modifier.height(8.dp))
                            val distKm = GeoMath.haversineDistanceKm(location.latitude, location.longitude, wLat, wLon)
                            val bearing = GeoMath.bearingDegrees(location.latitude, location.longitude, wLat, wLon)
                            val cardinal = GeoMath.compassCardinal(bearing)
                            val hikeHours = distKm / 4.2
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "OFFLINE WAYPOINT BEARING",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "%.0f° %s • %s • ~%.1fh walk",
                                                bearing,
                                                cardinal,
                                                UnitFormatter.formatDistanceKm(distKm, useImperial, decimals = 1),
                                                hikeHours
                                            ),
                                            style = TelemetryMonoStyle.copy(
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Text(
                                            text = GeoMath.formatCoordinates(wLat, wLon),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { waypoint = null },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Text("Clear")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                OfflineSectorCacheCard(
                    mapSummary = mapSummary,
                    onDownloadNow = onDownloadNow,
                    onClearCache = onClearCache
                )
            }

            if (mapSummary.coveredSectors.isNotEmpty()) {
                item {
                    val sectorHeader = if (useImperial) "STORED 100-MILE TERRAIN SECTORS" else "STORED 161-KM TERRAIN SECTORS"
                    Text(
                        text = sectorHeader,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(mapSummary.coveredSectors, key = { it.sectorId }) { sector ->
                    SectorItemCard(
                        sector = sector,
                        useImperial = useImperial,
                        onCenter = {
                            viewLat = sector.centerLat
                            viewLon = sector.centerLon
                            zoom = 9
                        }
                    )
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun OfflineSectorCacheCard(
    mapSummary: OfflineMapSummary,
    onDownloadNow: () -> Unit,
    onClearCache: () -> Unit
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = "Offline terrain status",
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "AUTOMATIC 100-MILE TERRAIN CACHE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(Modifier.height(6.dp))

            val sizeMb = mapSummary.totalBytes / (1024.0 * 1024.0)
            Text(
                text = String.format(
                    Locale.US,
                    "%d topographic tiles cached (%.1f MB) • %s",
                    mapSummary.totalTiles,
                    sizeMb,
                    mapSummary.statusNote
                ),
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "Auto-downloads OpenTopoMap/OSM terrain contours and elevation grids across a 100-mile radius whenever you enter a new sector.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (mapSummary.isDownloading) {
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { mapSummary.progressFraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDownloadNow,
                    enabled = !mapSummary.isDownloading,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("download_100mi_map_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadForOffline,
                        contentDescription = "Download 100-mile offline map",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (mapSummary.isDownloading) "Downloading..." else "Cache 100-Mi Now")
                }

                if (mapSummary.totalTiles > 0) {
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = !mapSummary.isDownloading,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear offline map cache",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectorItemCard(
    sector: OfflineMapSectorStatus,
    useImperial: Boolean,
    onCenter: () -> Unit
) {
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
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val radiusLabel = if (useImperial) {
                    "${sector.radiusMiles} mi"
                } else {
                    "${(sector.radiusMiles / UnitFormatter.KM_TO_MILES).roundToInt()} km"
                }
                Text(
                    text = "${sector.displayName} ($radiusLabel)",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${sector.tileCount} tiles • ${formatRelativeTime(sector.downloadedAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = onCenter,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("View")
            }
        }
    }
}
