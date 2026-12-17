package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.UserPreferencesDataStore
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.SituationalSnapshot
import com.example.domain.model.ThreatSeverity
import com.example.domain.model.UserPreferences
import com.example.domain.util.ThreatAssessor
import com.example.domain.util.UnitFormatter
import com.example.service.VigilMonitorService
import org.json.JSONObject

sealed interface NotificationLaunchAction {
    data class OpenHazardDetail(
        val hazardId: String?,
        val hazard: HazardEvent?
    ) : NotificationLaunchAction

    data object OpenMonitorBrief : NotificationLaunchAction
    data object OpenSirenDiagnostics : NotificationLaunchAction
}

object VigilNotificationManager {

    const val CHANNEL_PERSISTENT = "vigil_persistent_status"
    const val CHANNEL_SIREN = "vigil_siren_alerts_v1"

    const val PERSISTENT_NOTIFICATION_ID = 1001
    private const val SIREN_TEST_NOTIFICATION_ID = 2999

    const val EXTRA_NOTIFICATION_TARGET = "vigil_notification_target"
    const val EXTRA_HAZARD_ID = "vigil_hazard_id"
    const val EXTRA_HAZARD_JSON = "vigil_hazard_json"

    const val TARGET_HAZARD_DETAIL = "hazard_detail"
    const val TARGET_PERSISTENT_BRIEF = "persistent_brief"
    const val TARGET_SIREN_TEST_DETAIL = "siren_test_detail"

    @Volatile
    private var activeTestPlayer: MediaPlayer? = null

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun sirenUri(context: Context): Uri {
        return Uri.parse("android.resource://${context.packageName}/${R.raw.air_raid_siren}")
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val persistentChannel = NotificationChannel(
            CHANNEL_PERSISTENT,
            "Persistent Situational Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Ongoing status readout showing active threat posture, sector, and sync cadence."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val sirenChannel = NotificationChannel(
            CHANNEL_SIREN,
            "Air Raid Siren Threat Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority air raid siren alerts for new local hazards requiring immediate attention."
            enableLights(true)
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 600L, 250L, 600L, 250L, 900L)
            setSound(sirenUri(context), alarmAttributes)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(listOf(persistentChannel, sirenChannel))
    }

    fun buildPersistentNotification(
        context: Context,
        snapshot: SituationalSnapshot?,
        syncIntervalMinutes: Int
    ): Notification {
        ensureChannels(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TARGET, TARGET_PERSISTENT_BRIEF)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val refreshIntent = Intent(context, VigilMonitorService::class.java).apply {
            action = VigilMonitorService.ACTION_REFRESH
        }
        val refreshPendingIntent = PendingIntent.getService(
            context,
            101,
            refreshIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(context, VigilMonitorService::class.java).apply {
            action = VigilMonitorService.ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            context,
            102,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cadenceLabel = formatSyncCadence(syncIntervalMinutes)
        val title = if (snapshot != null) {
            "Vigil • ${snapshot.location.displayName}: ${snapshot.overallThreatLevel.label} (${snapshot.threatScore}/100)"
        } else {
            "Vigil • Real-Time Monitor Active"
        }

        val body = if (snapshot != null) {
            val agiPart = snapshot.agiProgress?.let { " • AGI ${it.horizonIndex}/100" }.orEmpty()
            "${snapshot.hazards.size} active signals • Sync $cadenceLabel$agiPart"
        } else {
            "Loading local conditions • Sync $cadenceLabel"
        }

        return NotificationCompat.Builder(context, CHANNEL_PERSISTENT)
            .setSmallIcon(R.drawable.ic_vigil_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Sync Now", refreshPendingIntent)
            .addAction(0, "Pause", stopPendingIntent)
            .build()
    }

    fun updatePersistentNotification(
        context: Context,
        snapshot: SituationalSnapshot?,
        syncIntervalMinutes: Int
    ) {
        if (!hasNotificationPermission(context)) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val notification = buildPersistentNotification(context, snapshot, syncIntervalMinutes)
        manager.notify(PERSISTENT_NOTIFICATION_ID, notification)
    }

    fun postSirenAlert(
        context: Context,
        hazard: HazardEvent,
        useImperial: Boolean = false
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TARGET, TARGET_HAZARD_DETAIL)
            putExtra(EXTRA_HAZARD_ID, hazard.id)
            putExtra(EXTRA_HAZARD_JSON, serializeHazard(hazard))
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            hazard.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val distanceNote = hazard.distanceKm?.let {
            " • ${UnitFormatter.formatDistanceKm(it, useImperial)} away"
        }.orEmpty()
        val bigText = buildString {
            append(hazard.headline)
            append(" (Threat ")
            append(hazard.threatValue)
            append("/100")
            append(distanceNote)
            append(")\n")
            append(hazard.instruction ?: hazard.description)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_SIREN)
            .setSmallIcon(R.drawable.ic_vigil_notif)
            .setContentTitle("SIREN ALERT: ${hazard.title}")
            .setContentText("${hazard.category.label} • Threat ${hazard.threatValue}/100$distanceNote")
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(sirenUri(context))
            .setVibrate(longArrayOf(0L, 600L, 250L, 600L, 250L, 900L))
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val notifId = 2000 + (hazard.id.hashCode() and 0x0FFF)
        manager.notify(notifId, notification)
    }

    fun playTestSiren(context: Context) {
        ensureChannels(context)
        if (hasNotificationPermission(context)) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_NOTIFICATION_TARGET, TARGET_SIREN_TEST_DETAIL)
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                SIREN_TEST_NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val testNotification = NotificationCompat.Builder(context, CHANNEL_SIREN)
                .setSmallIcon(R.drawable.ic_vigil_notif)
                .setContentTitle("SIREN TEST: Immediate Threat Channel Verified")
                .setContentText("Air raid siren alarm active for new immediate local threats.")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setSound(sirenUri(context))
                .setVibrate(longArrayOf(0L, 450L, 200L, 450L))
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .build()
            manager?.notify(SIREN_TEST_NOTIFICATION_ID, testNotification)
        }

        // Play the bundled siren directly on the alarm audio stream so users can verify volume immediately
        runCatching {
            activeTestPlayer?.run {
                if (isPlaying) stop()
                release()
            }
            activeTestPlayer = null

            val player = MediaPlayer()
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            player.setAudioAttributes(attrs)
            player.setDataSource(context, sirenUri(context))
            player.setOnCompletionListener { mp ->
                mp.release()
                if (activeTestPlayer === mp) activeTestPlayer = null
            }
            player.setOnErrorListener { mp, _, _ ->
                mp.release()
                if (activeTestPlayer === mp) activeTestPlayer = null
                true
            }
            player.prepare()
            activeTestPlayer = player
            player.start()
        }
    }

    suspend fun evaluateAndNotifyNewThreats(
        context: Context,
        snapshot: SituationalSnapshot,
        preferences: UserPreferences,
        preferencesDataStore: UserPreferencesDataStore
    ) {
        val currentIds = snapshot.hazards.map { it.id }
        if (currentIds.isEmpty()) return

        val seen = preferences.seenHazardIds
        if (preferences.sirenAlertsEnabled && seen.isNotEmpty()) {
            val newImmediateThreats = snapshot.hazards
                .filter { hazard ->
                    hazard.id !in seen && ThreatAssessor.isImmediateSirenCandidate(
                        event = hazard,
                        minThreatValue = preferences.sirenMinThreatValue,
                        radiusKm = snapshot.radiusKm
                    )
                }
                .take(2)

            newImmediateThreats.forEach { hazard ->
                postSirenAlert(context, hazard, preferences.useImperial)
            }
        }

        preferencesDataStore.recordSeenHazardIds(currentIds)
    }

    fun parseNotificationIntent(intent: Intent?): NotificationLaunchAction? {
        if (intent == null) return null
        return when (intent.getStringExtra(EXTRA_NOTIFICATION_TARGET)) {
            TARGET_HAZARD_DETAIL -> {
                val hazardId = intent.getStringExtra(EXTRA_HAZARD_ID)
                val hazard = deserializeHazard(intent.getStringExtra(EXTRA_HAZARD_JSON))
                if (hazardId == null && hazard == null) null
                else NotificationLaunchAction.OpenHazardDetail(hazardId = hazardId ?: hazard?.id, hazard = hazard)
            }
            TARGET_PERSISTENT_BRIEF -> NotificationLaunchAction.OpenMonitorBrief
            TARGET_SIREN_TEST_DETAIL -> NotificationLaunchAction.OpenSirenDiagnostics
            else -> null
        }
    }

    fun serializeHazard(hazard: HazardEvent): String {
        return JSONObject().apply {
            put("id", hazard.id)
            put("title", hazard.title)
            put("headline", hazard.headline)
            put("description", hazard.description)
            put("instruction", hazard.instruction)
            put("category", hazard.category.name)
            put("severity", hazard.severity.name)
            put("sourceName", hazard.sourceName)
            put("sourceUrl", hazard.sourceUrl)
            put("latitude", hazard.latitude)
            put("longitude", hazard.longitude)
            put("distanceKm", hazard.distanceKm)
            put("bearingDegrees", hazard.bearingDegrees)
            put("magnitudeOrMetric", hazard.magnitudeOrMetric)
            put("threatValue", hazard.threatValue)
            put("issuedAtEpochMs", hazard.issuedAtEpochMs)
            put("expiresAtEpochMs", hazard.expiresAtEpochMs)
        }.toString()
    }

    fun deserializeHazard(raw: String?): HazardEvent? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            HazardEvent(
                id = obj.getString("id"),
                title = obj.getString("title"),
                headline = obj.optString("headline", ""),
                description = obj.optString("description", ""),
                instruction = obj.optString("instruction").takeIf { it.isNotBlank() && it != "null" },
                category = runCatching { HazardCategory.valueOf(obj.getString("category")) }
                    .getOrDefault(HazardCategory.OTHER),
                severity = runCatching { ThreatSeverity.valueOf(obj.getString("severity")) }
                    .getOrDefault(ThreatSeverity.ADVISORY),
                sourceName = obj.optString("sourceName", "Vigil"),
                sourceUrl = obj.optString("sourceUrl").takeIf { it.isNotBlank() && it != "null" },
                latitude = if (obj.isNull("latitude")) null else obj.getDouble("latitude"),
                longitude = if (obj.isNull("longitude")) null else obj.getDouble("longitude"),
                distanceKm = if (obj.isNull("distanceKm")) null else obj.getDouble("distanceKm"),
                bearingDegrees = if (obj.isNull("bearingDegrees")) null else obj.getDouble("bearingDegrees"),
                magnitudeOrMetric = obj.optString("magnitudeOrMetric").takeIf { it.isNotBlank() && it != "null" },
                threatValue = obj.optInt("threatValue", 0),
                issuedAtEpochMs = obj.optLong("issuedAtEpochMs", System.currentTimeMillis()),
                expiresAtEpochMs = if (obj.isNull("expiresAtEpochMs")) null else obj.getLong("expiresAtEpochMs")
            )
        }.getOrNull()
    }

    private fun formatSyncCadence(minutes: Int): String = when {
        minutes <= 0 -> "Manual"
        minutes == 60 -> "1h"
        minutes == 360 -> "6h"
        else -> "${minutes}m"
    }
}
