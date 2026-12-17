package com.example.domain.util

import com.example.domain.model.LocalConditions
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class NextSunEvent(
    val isSunriseNext: Boolean,
    val label: String,
    val localTimeFormatted: String,
    val remainingFormatted: String,
    val targetEpochMs: Long,
    val remainingMillis: Long
)

object SunEventHelper {

    fun computeNextSunEvent(
        conditions: LocalConditions?,
        nowMs: Long = System.currentTimeMillis()
    ): NextSunEvent? {
        if (conditions == null) return null
        val offsetMs = (conditions.utcOffsetSeconds ?: 0) * 1000L

        val sunrises = conditions.sunriseScheduleIsos.ifEmpty {
            listOfNotNull(conditions.sunriseIso)
        }
        val sunsets = conditions.sunsetScheduleIsos.ifEmpty {
            listOfNotNull(conditions.sunsetIso)
        }

        val candidates = mutableListOf<Triple<Boolean, String, Long>>()
        sunrises.forEach { iso ->
            parseLocalIsoToEpochMs(iso, offsetMs)?.let { epoch ->
                candidates += Triple(true, iso.substringAfter("T", iso).take(5), epoch)
            }
        }
        sunsets.forEach { iso ->
            parseLocalIsoToEpochMs(iso, offsetMs)?.let { epoch ->
                candidates += Triple(false, iso.substringAfter("T", iso).take(5), epoch)
            }
        }

        val next = candidates
            .filter { it.third > nowMs }
            .minByOrNull { it.third }
            ?: return null

        val remainingMs = (next.third - nowMs).coerceAtLeast(0L)
        val totalMinutes = remainingMs / 60_000L
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        val remainingStr = when {
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }

        val eventName = if (next.first) "Sunrise" else "Sunset"
        return NextSunEvent(
            isSunriseNext = next.first,
            label = eventName,
            localTimeFormatted = next.second,
            remainingFormatted = "$eventName in $remainingStr",
            targetEpochMs = next.third,
            remainingMillis = remainingMs
        )
    }

    private fun parseLocalIsoToEpochMs(iso: String, utcOffsetMs: Long): Long? {
        val cleaned = iso.trim()
        val patterns = listOf("yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd'T'HH:mm:ss")
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(cleaned)
                if (parsed != null) {
                    return parsed.time - utcOffsetMs
                }
            } catch (_: Exception) {
            }
        }
        return null
    }
}
