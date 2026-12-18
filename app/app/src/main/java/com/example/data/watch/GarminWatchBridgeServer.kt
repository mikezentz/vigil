package com.example.data.watch

import com.example.data.lightning.LightningTracker
import com.example.domain.model.GarminWatchBridgeState
import com.example.domain.model.SituationalSnapshot
import com.example.domain.util.OutlookInputs
import com.example.domain.util.SunEventHelper
import com.example.domain.util.UnitFormatter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Formats Vigil's latest situational snapshot into a compact, flat JSON payload (<450 bytes)
 * optimized for Garmin Fenix 8 Connect IQ Background.exit() memory limits.
 */
object GarminWatchPayloadBuilder {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    fun buildPayloadJson(
        snapshot: SituationalSnapshot?,
        useImperial: Boolean,
        suspectedTrackerCount: Int,
        nowMs: Long = System.currentTimeMillis(),
        lightning: LightningTracker.LightningSummary? = null
    ): String {
        val map = linkedMapOf<String, Any>()
        map["v"] = 1
        map["ts"] = ((snapshot?.lastSyncedEpochMs ?: nowMs) / 1000L)
        map["imp"] = if (useImperial) 1 else 0
        map["ble"] = suspectedTrackerCount.coerceAtLeast(0)

        // Nearest strike within 40 km and <= 30 min old -> metres + epoch seconds.
        val strikeMs = lightning?.nearestStrikeEpochMs
        val nearestStrikeKm = lightning?.nearestKm
        // Tolerate up to 5 min of phone-clock skew: a slightly-future strike is fresh.
        val strikeFresh = strikeMs != null && nearestStrikeKm != null &&
            nearestStrikeKm <= 40.0 &&
            (nowMs - strikeMs) in (-5 * 60_000L)..(30 * 60_000L)
        map["ltM"] = if (strikeFresh) {
            (nearestStrikeKm * 1000.0).roundToInt()
        } else {
            -1
        }
        map["ltTs"] = if (strikeFresh) strikeMs / 1000L else 0L

        // Storm approach for the watch's outlook: nearest strike (km, up to 100 km,
        // <= 30 min old) and closing speed (km/h, positive = approaching).
        val stormTracked = strikeMs != null && nearestStrikeKm != null &&
            (nowMs - strikeMs) in (-5 * 60_000L)..(30 * 60_000L)
        map["ltK"] = if (stormTracked) (nearestStrikeKm * 10.0).roundToInt() / 10.0 else -1.0
        map["ltV"] = if (stormTracked) {
            ((lightning?.closingKmH ?: 0.0) * 10.0).roundToInt() / 10.0
        } else {
            0.0
        }

        if (snapshot == null) {
            map["sec"] = "NO SECTOR"
            map["score"] = 0
            map["lvl"] = "STANDBY"
            map["rank"] = 0
            map["cnt"] = 0
            map["top"] = "Open Vigil on phone to sync"
            map["topTv"] = 0
            map["temp"] = "--"
            map["wind"] = "--"
            map["pres"] = "--"
            map["aqi"] = -1
            map["kp"] = -1.0
            map["sunLbl"] = ""
            map["sunIn"] = ""
            map["sunAt"] = ""
            return mapAdapter.toJson(map)
        }

        val cond = snapshot.conditions
        val topHazard = snapshot.hazards.firstOrNull()
        val nextSun = cond?.let { SunEventHelper.computeNextSunEvent(it, nowMs) }

        // Precise coordinates go only to the loopback watch — never to any feed.
        map["sec"] = if (snapshot.location.isDeviceGps) {
            String.format(
                Locale.US,
                "%.5f,%.5f",
                snapshot.location.latitude,
                snapshot.location.longitude
            )
        } else {
            snapshot.location.displayName.take(22)
        }
        map["score"] = snapshot.threatScore.coerceIn(0, 100)
        map["lvl"] = snapshot.overallThreatLevel.label.uppercase(Locale.US)
        map["rank"] = snapshot.overallThreatLevel.rank
        map["cnt"] = snapshot.hazards.size
        map["top"] = (topHazard?.title ?: "Sector clear").take(34)
        map["topTv"] = topHazard?.threatValue ?: 0
        map["temp"] = cond?.let { UnitFormatter.formatTemperature(it.temperatureC, useImperial) } ?: "--"
        map["wind"] = cond?.let {
            UnitFormatter.formatWindSpeedAndGusts(it.windSpeedKmh, it.windGustsKmh, useImperial)
        } ?: "--"
        map["pres"] = cond?.let { UnitFormatter.formatPressure(it.pressureHpa, useImperial) } ?: "--"
        map["aqi"] = cond?.usAqi ?: -1
        map["kp"] = cond?.kpIndex?.let { (it * 10.0).roundToInt() / 10.0 } ?: -1.0
        map["sunLbl"] = nextSun?.label?.uppercase(Locale.US) ?: ""
        map["sunIn"] = nextSun?.remainingFormatted
            ?.removePrefix("Sunrise in ")
            ?.removePrefix("Sunset in ")
            ?: ""
        map["sunAt"] = nextSun?.localTimeFormatted ?: ""
        OutlookInputs.payloadArray(cond, snapshot.location.latitude)?.let {
            map["fx"] = it
            OutlookInputs.weatherCodes(cond)?.let { codes -> map["wc"] = codes }
            OutlookInputs.cloudSeries(cond)?.let { clouds -> map["cc"] = clouds }
        }
        return mapAdapter.toJson(map)
    }
}

/**
 * Strictly local-only loopback HTTP server (127.0.0.1) so a Garmin Fenix 8 watch face can pull
 * live Vigil data via Garmin Connect Mobile's phone proxy with zero cloud servers or Google traffic.
 *
 * Security & Privacy invariants:
 * - Binds exclusively to 127.0.0.1 (never exposed to LAN, Wi-Fi, or internet).
 * - Strictly read-only (GET / HEAD only; all other HTTP methods return 405).
 * - Serves only /vigil.json and /health with Cache-Control: no-store.
 */
class GarminWatchBridgeServer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var acceptJob: Job? = null

    @Volatile
    private var latestSnapshot: SituationalSnapshot? = null

    @Volatile
    private var latestUseImperial: Boolean = false

    @Volatile
    private var latestSuspectedTrackerCount: Int = 0

    /** Cheap, non-blocking provider for the latest lightning summary (set by the app). */
    var lightningProvider: (() -> LightningTracker.LightningSummary?)? = null

    private val _state = MutableStateFlow(GarminWatchBridgeState())
    val state: StateFlow<GarminWatchBridgeState> = _state.asStateFlow()

    private fun buildCurrentPayloadJson(nowMs: Long = System.currentTimeMillis()): String =
        GarminWatchPayloadBuilder.buildPayloadJson(
            snapshot = latestSnapshot,
            useImperial = latestUseImperial,
            suspectedTrackerCount = latestSuspectedTrackerCount,
            nowMs = nowMs,
            lightning = runCatching { lightningProvider?.invoke() }.getOrNull()
        )

    fun updatePayload(
        snapshot: SituationalSnapshot?,
        useImperial: Boolean,
        suspectedTrackerCount: Int
    ) {
        latestSnapshot = snapshot
        latestUseImperial = useImperial
        latestSuspectedTrackerCount = suspectedTrackerCount
        val json = buildCurrentPayloadJson()
        _state.update { it.copy(lastPayloadBytes = json.toByteArray(StandardCharsets.UTF_8).size) }
    }

    fun setEnabled(enabled: Boolean, port: Int = DEFAULT_PORT) {
        if (enabled) {
            start(port)
        } else {
            stop()
        }
    }

    fun start(port: Int = DEFAULT_PORT) {
        val safePort = port.coerceIn(1024, 65535)
        synchronized(lock) {
            if (serverSocket?.isClosed == false && _state.value.port == safePort) {
                return
            }
            stopLocked()
            val bindResult = runCatching {
                val loopback = InetAddress.getByName("127.0.0.1")
                ServerSocket(safePort, 8, loopback).apply {
                    reuseAddress = true
                }
            }
            bindResult.onSuccess { sock ->
                serverSocket = sock
                val endpoint = "http://127.0.0.1:$safePort/vigil.json"
                _state.update {
                    it.copy(
                        isEnabled = true,
                        isRunning = true,
                        port = safePort,
                        endpointUrl = endpoint,
                        statusNote = "Listening locally on 127.0.0.1:$safePort (loopback only)"
                    )
                }
                acceptJob = scope.launch {
                    while (isActive && !sock.isClosed) {
                        val client = runCatching { sock.accept() }.getOrNull() ?: break
                        launch { handleClient(client) }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isEnabled = true,
                        isRunning = false,
                        port = safePort,
                        endpointUrl = "http://127.0.0.1:$safePort/vigil.json",
                        statusNote = "Port $safePort busy: ${err.localizedMessage ?: "unable to bind"}"
                    )
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked()
            _state.update {
                it.copy(
                    isEnabled = false,
                    isRunning = false,
                    statusNote = "Watch bridge stopped (off)"
                )
            }
        }
    }

    private fun stopLocked() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 3_000
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                val requestLine = reader.readLine() ?: return
                // Drain headers bounded to avoid abuse
                var headerCount = 0
                while (headerCount < 40) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    headerCount++
                }

                val parts = requestLine.trim().split(" ")
                val method = parts.getOrNull(0)?.uppercase(Locale.US).orEmpty()
                val rawPath = parts.getOrNull(1)?.substringBefore("?").orEmpty()

                if (method != "GET" && method != "HEAD") {
                    writeHttpResponse(
                        socket = client,
                        statusLine = "405 Method Not Allowed",
                        body = """{"error":"read_only_get_only"}""",
                        includeBody = method != "HEAD"
                    )
                    return
                }

                when (rawPath) {
                    "/vigil.json", "/" -> {
                        // Built per request so sun countdown and lightning stay current.
                        val body = buildCurrentPayloadJson()
                        writeHttpResponse(
                            socket = client,
                            statusLine = "200 OK",
                            body = body,
                            includeBody = method == "GET"
                        )
                        val now = System.currentTimeMillis()
                        _state.update {
                            it.copy(
                                servedRequestCount = it.servedRequestCount + 1,
                                lastServedEpochMs = now,
                                statusNote = "Serving Fenix 8 on 127.0.0.1:${it.port}"
                            )
                        }
                    }
                    "/health" -> {
                        writeHttpResponse(
                            socket = client,
                            statusLine = "200 OK",
                            body = """{"status":"ok","scope":"loopback_only"}""",
                            includeBody = method == "GET"
                        )
                    }
                    else -> {
                        writeHttpResponse(
                            socket = client,
                            statusLine = "404 Not Found",
                            body = """{"error":"not_found"}""",
                            includeBody = method == "GET"
                        )
                    }
                }
            }
        }
    }

    private fun writeHttpResponse(
        socket: Socket,
        statusLine: String,
        body: String,
        includeBody: Boolean
    ) {
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(statusLine).append("\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (includeBody) {
            out.write(bodyBytes)
        }
        out.flush()
    }

    companion object {
        const val DEFAULT_PORT = 8765
    }
}
