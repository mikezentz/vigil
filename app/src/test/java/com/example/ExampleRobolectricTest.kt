package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.domain.model.HazardCategory
import com.example.domain.model.HazardEvent
import com.example.domain.model.ThreatSeverity
import com.example.notifications.NotificationLaunchAction
import com.example.notifications.VigilNotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Vigil", appName)
  }

  @Test
  fun `notification intent serialization and parsing covers hazard, persistent brief, and test siren`() {
    val hazard = HazardEvent(
      id = "nws_severe_1",
      title = "Flash Flood Warning",
      headline = "Immediate danger along Example River",
      description = "Excessive rainfall causing rapid river rise.",
      instruction = "Move to higher ground immediately.",
      category = HazardCategory.FLOOD,
      severity = ThreatSeverity.CRITICAL,
      sourceName = "NOAA / NWS",
      sourceUrl = "https://alerts.weather.gov/",
      latitude = 47.5949,
      longitude = -85.3383,
      distanceKm = 4.2,
      bearingDegrees = 112.0,
      magnitudeOrMetric = "Immediate",
      threatValue = 92,
      issuedAtEpochMs = 1_700_000_000_000L,
      expiresAtEpochMs = 1_700_007_200_000L
    )

    val hazardIntent = Intent().apply {
      putExtra(VigilNotificationManager.EXTRA_NOTIFICATION_TARGET, VigilNotificationManager.TARGET_HAZARD_DETAIL)
      putExtra(VigilNotificationManager.EXTRA_HAZARD_ID, hazard.id)
      putExtra(VigilNotificationManager.EXTRA_HAZARD_JSON, VigilNotificationManager.serializeHazard(hazard))
    }

    val parsedHazardAction = VigilNotificationManager.parseNotificationIntent(hazardIntent)
    assertTrue(parsedHazardAction is NotificationLaunchAction.OpenHazardDetail)
    val detail = parsedHazardAction as NotificationLaunchAction.OpenHazardDetail
    assertEquals(hazard.id, detail.hazardId)
    val resolved = detail.hazard!!
    assertEquals(hazard.title, resolved.title)
    assertEquals(hazard.threatValue, resolved.threatValue)
    assertEquals(hazard.category, resolved.category)
    assertEquals(hazard.distanceKm!!, resolved.distanceKm!!, 0.01)

    val context = ApplicationProvider.getApplicationContext<Context>()
    val persistentNotif = VigilNotificationManager.buildPersistentNotification(
      context = context,
      snapshot = null,
      syncIntervalMinutes = 15
    )
    val savedIntent = shadowOf(persistentNotif.contentIntent).savedIntent
    val parsedBrief = VigilNotificationManager.parseNotificationIntent(savedIntent)
    assertEquals(NotificationLaunchAction.OpenMonitorBrief, parsedBrief)

    val sirenTestIntent = Intent().apply {
      putExtra(VigilNotificationManager.EXTRA_NOTIFICATION_TARGET, VigilNotificationManager.TARGET_SIREN_TEST_DETAIL)
    }
    assertEquals(
      NotificationLaunchAction.OpenSirenDiagnostics,
      VigilNotificationManager.parseNotificationIntent(sirenTestIntent)
    )
  }
}
