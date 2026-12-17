package com.example.data.lightning

import com.example.data.remote.NetworkModule
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.LocationPoint
import com.example.domain.model.ThreatSeverity
import com.example.domain.util.GeoMath
import com.example.domain.util.ThreatAssessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Live Blitzortung lightning strike stream for the phone app.
 *
 * Connects to the free public Blitzortung WebSocket servers (no auth, nothing is
 * sent upstream except the {"a":111} subscribe frame — no location leaves the device).
 * Reconnect loop mirrors the proven Aware implementation, including the closed /
 * socket-ownership guards that prevent leaking sockets on shutdown.
 */
class LightningMonitor {

    data class LightningState(
        val isEnabled: Boolean = false,
        val isConnected: Boolean = false,
        val nearestKm: Double? = null,
        val nearestBearingDeg: Double? = null,
        val nearestStrikeEpochMs: Long? = null,
        val strikesWithin40Km: Int = 0,
        val statusNote: String = "Lightning watch off"
    )

    private val tracker = LightningTracker()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(LightningState())
    val state: StateFlow<LightningState> = _state.asStateFlow()

    @Volatile
    private var enabled = false

    @Volatile
    private var hasLocation = false

    private val urlIdx = AtomicReference(0)
    private val currentWs = AtomicReference<WebSocket?>(null)
    private val closed = AtomicBoolean(false)
    private val tickerStarted = AtomicBoolean(false)

    private val listener = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            urlIdx.set(0) // healthy connection — next failure starts again from ws1
            webSocket.send(SUBSCRIBE_MSG)
            _state.update {
                it.copy(isConnected = true, statusNote = "Receiving Blitzortung strikes")
            }
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (webSocket !== currentWs.get()) return
            // Only a decoded prefix is needed: parseStrike reads the strike's own
            // fields, which always appear before the large `sig` array.
            val accepted = runCatching {
                BlitzortungDecoder.parseStrike(
                    BlitzortungDecoder.decodeLzw(text, DECODE_PREFIX_CHARS)
                )?.let { tracker.onStrike(it.latitude, it.longitude, it.timeMs) } ?: false
            }.getOrDefault(false)
            if (accepted) refreshState()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            // cancel() on shutdown also lands here; the guard prevents a leaked socket.
            if (closed.get() || webSocket !== currentWs.get()) return
            currentWs.compareAndSet(webSocket, null)
            _state.update { it.copy(isConnected = false, statusNote = "Reconnecting…") }
            scope.launch {
                delay(RECONNECT_DELAY_MS)
                connectNext()
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            if (closed.get() || webSocket !== currentWs.get()) return
            currentWs.compareAndSet(webSocket, null)
            _state.update { it.copy(isConnected = false, statusNote = "Reconnecting…") }
            scope.launch {
                delay(RECONNECT_DELAY_MS)
                connectNext()
            }
        }
    }

    fun ensureRunning(enabled: Boolean) {
        this.enabled = enabled
        if (!enabled) {
            disconnect()
            _state.update {
                it.copy(
                    isEnabled = false,
                    isConnected = false,
                    statusNote = "Lightning watch off"
                )
            }
            return
        }
        closed.set(false)
        _state.update { it.copy(isEnabled = true) }
        ensureTicker()
        if (!hasLocation) {
            _state.update { it.copy(statusNote = "Waiting for location fix") }
            return
        }
        connectNext()
    }

    fun updateLocation(location: LocationPoint) {
        tracker.updateLocation(location.latitude, location.longitude)
        hasLocation = true
        refreshState()
        if (enabled && !closed.get()) {
            connectNext()
        }
    }

    /** Cheap, non-blocking summary for the watch bridge payload. */
    fun currentSummary(): LightningTracker.LightningSummary {
        return tracker.summary(System.currentTimeMillis())
    }

    /**
     * A live lightning hazard when the nearest strike is within 40 km.
     * Severity tiers: <= 8 km HIGH, <= 16 km MODERATE, otherwise ADVISORY.
     */
    fun currentHazard(nowMs: Long = System.currentTimeMillis()): HazardEvent? =
        buildLightningHazard(tracker.summary(nowMs), nowMs)

    companion object {
        /**
         * Pure hazard builder from a tracker summary — kept separate so unit tests
         * can exercise the tiers/id bucket without a websocket or location.
         */
        fun buildLightningHazard(
            summary: LightningTracker.LightningSummary,
            nowMs: Long
        ): HazardEvent? {
            val nearestKm = summary.nearestKm ?: return null
            if (nearestKm > 40.0) return null
            val strikeMs = summary.nearestStrikeEpochMs ?: return null
            // Tolerate up to 5 min of phone-clock skew: a slightly-future strike is fresh.
            if (nowMs - strikeMs > 30 * 60_000L || nowMs - strikeMs < -5 * 60_000L) return null
            val severity = when {
                nearestKm <= 8.0 -> ThreatSeverity.HIGH
                nearestKm <= 16.0 -> ThreatSeverity.MODERATE
                else -> ThreatSeverity.ADVISORY
            }
            val minutesAgo = ((nowMs - strikeMs) / 60_000L).coerceAtLeast(0L)
            val distLabel = "${"%.1f".format(nearestKm)} km"
            val cardinal = summary.nearestBearingDeg
                ?.let { GeoMath.compassCardinal(it) }
                ?: "—"
            val base = HazardEvent(
                id = "lightning_${strikeMs / 1_800_000L}",
                title = "Lightning $distLabel $cardinal",
                headline = "Strike ${minutesAgo} min ago • ${summary.strikesWithin40Km} within 40 km",
                description = "Blitzortung community lightning network reports a strike " +
                    "$distLabel ${GeoMath.compassCardinal(summary.nearestBearingDeg ?: 0.0)} of your location.",
                instruction = "If you can hear thunder, seek sturdy indoor shelter immediately and " +
                    "stay inside for 30 minutes after the last strike.",
                category = HazardCategory.WEATHER_ALERT,
                severity = severity,
                sourceName = "Blitzortung",
                sourceUrl = "https://www.blitzortung.org/",
                latitude = null,
                longitude = null,
                distanceKm = nearestKm,
                bearingDegrees = summary.nearestBearingDeg,
                magnitudeOrMetric = distLabel,
                issuedAtEpochMs = strikeMs,
                expiresAtEpochMs = strikeMs + 30 * 60_000L
            )
            return base.copy(threatValue = ThreatAssessor.computeHazardThreatValue(base))
        }

        // ws4–ws8 fail TLS hostname verification, so only ws1–ws3 are used.
        private val WS_URLS = listOf(
            "wss://ws1.blitzortung.org/",
            "wss://ws2.blitzortung.org/",
            "wss://ws3.blitzortung.org/"
        )
        private const val SUBSCRIBE_MSG = """{"a":111}"""
        private const val DECODE_PREFIX_CHARS = 256
        private const val RECONNECT_DELAY_MS = 5_000L
        private const val ALL_SERVERS_EXHAUSTED_DELAY_MS = 60_000L
        private const val STATE_REFRESH_INTERVAL_MS = 60_000L
    }

    private fun connectNext() {
        if (closed.get() || !enabled) return
        // A socket already exists (connecting, open, or awaiting its reconnect delay).
        if (currentWs.get() != null) return
        if (!hasLocation) {
            scope.launch {
                delay(RECONNECT_DELAY_MS)
                connectNext()
            }
            return
        }
        val idx = urlIdx.get()
        if (idx >= WS_URLS.size) {
            urlIdx.set(0)
            scope.launch {
                delay(ALL_SERVERS_EXHAUSTED_DELAY_MS)
                connectNext()
            }
            return
        }
        val request = Request.Builder().url(WS_URLS[idx]).build()
        urlIdx.set(idx + 1)
        currentWs.set(NetworkModule.privacyOkHttpClient.newWebSocket(request, listener))
    }

    private fun disconnect() {
        closed.set(true)
        currentWs.getAndSet(null)?.cancel()
        _state.update { it.copy(isConnected = false) }
    }

    private fun ensureTicker() {
        if (!tickerStarted.compareAndSet(false, true)) return
        scope.launch {
            while (isActive) {
                delay(STATE_REFRESH_INTERVAL_MS)
                if (enabled) refreshState()
            }
        }
    }

    private fun refreshState() {
        val summary = tracker.summary(System.currentTimeMillis())
        _state.update {
            it.copy(
                nearestKm = summary.nearestKm,
                nearestBearingDeg = summary.nearestBearingDeg,
                nearestStrikeEpochMs = summary.nearestStrikeEpochMs,
                strikesWithin40Km = summary.strikesWithin40Km
            )
        }
    }
}
