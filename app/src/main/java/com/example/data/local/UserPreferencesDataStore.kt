package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.LocationPoint
import com.example.domain.model.TrackerRule
import com.example.domain.model.UserPreferences
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "vigil_prefs")

@JsonClass(generateAdapter = true)
data class StoredLocationDto(
    val latitude: Double,
    val longitude: Double,
    val displayName: String,
    val adminArea: String = "",
    val countryCode: String = "",
    val isDeviceGps: Boolean = false
)

@JsonClass(generateAdapter = true)
data class StoredTrackerRuleDto(
    val trackerId: String,
    val macAddress: String,
    val vendorLabel: String,
    val isBlacklisted: Boolean,
    val addedAtEpochMs: Long
)

class UserPreferencesDataStore(private val context: Context) {

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val listType = Types.newParameterizedType(List::class.java, StoredLocationDto::class.java)
    private val listAdapter = moshi.adapter<List<StoredLocationDto>>(listType)
    private val singleAdapter = moshi.adapter(StoredLocationDto::class.java)

    private val rulesListType = Types.newParameterizedType(List::class.java, StoredTrackerRuleDto::class.java)
    private val rulesAdapter = moshi.adapter<List<StoredTrackerRuleDto>>(rulesListType)

    private object Keys {
        val RADIUS_KM = intPreferencesKey("radius_km")
        val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
        val USE_IMPERIAL = booleanPreferencesKey("use_imperial")
        val MIN_MAGNITUDE = doublePreferencesKey("min_magnitude")
        val SYNC_INTERVAL_MINUTES = intPreferencesKey("sync_interval_minutes")
        val PERSISTENT_MONITOR_ENABLED = booleanPreferencesKey("persistent_monitor_enabled")
        val SIREN_ALERTS_ENABLED = booleanPreferencesKey("siren_alerts_enabled")
        val SIREN_MIN_THREAT_VALUE = intPreferencesKey("siren_min_threat_value")
        val AUTO_DOWNLOAD_OFFLINE_MAPS = booleanPreferencesKey("auto_download_offline_maps")
        val COUNTER_TRACKING_ENABLED = booleanPreferencesKey("counter_tracking_enabled")
        val GARMIN_BRIDGE_ENABLED = booleanPreferencesKey("garmin_bridge_enabled")
        val GARMIN_BRIDGE_PORT = intPreferencesKey("garmin_bridge_port")
        val LIGHTNING_ENABLED = booleanPreferencesKey("lightning_enabled")
        val MANUAL_LOCATION_JSON = stringPreferencesKey("manual_location_json")
        val PINNED_LOCATIONS_JSON = stringPreferencesKey("pinned_locations_json")
        val SEEN_HAZARD_IDS = stringSetPreferencesKey("seen_hazard_ids")
        val TRACKER_RULES_JSON = stringPreferencesKey("tracker_rules_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val manual = prefs[Keys.MANUAL_LOCATION_JSON]?.let { json ->
            runCatching { singleAdapter.fromJson(json) }.getOrNull()?.toDomain()
        }
        val pinned = prefs[Keys.PINNED_LOCATIONS_JSON]?.let { json ->
            runCatching { listAdapter.fromJson(json) }.getOrNull()?.map { it.toDomain() }
        }.orEmpty()
        val rules = prefs[Keys.TRACKER_RULES_JSON]?.let { json ->
            runCatching { rulesAdapter.fromJson(json) }.getOrNull()?.map { it.toDomain() }
        }.orEmpty()

        UserPreferences(
            radiusKm = prefs[Keys.RADIUS_KM] ?: 150,
            useImperial = prefs[Keys.USE_IMPERIAL] ?: prefs[Keys.USE_FAHRENHEIT] ?: false,
            minMagnitude = prefs[Keys.MIN_MAGNITUDE] ?: 2.5,
            syncIntervalMinutes = prefs[Keys.SYNC_INTERVAL_MINUTES] ?: 15,
            persistentMonitorEnabled = prefs[Keys.PERSISTENT_MONITOR_ENABLED] ?: false,
            sirenAlertsEnabled = prefs[Keys.SIREN_ALERTS_ENABLED] ?: true,
            sirenMinThreatValue = prefs[Keys.SIREN_MIN_THREAT_VALUE] ?: 45,
            autoDownloadOfflineMaps = prefs[Keys.AUTO_DOWNLOAD_OFFLINE_MAPS] ?: true,
            counterTrackingEnabled = prefs[Keys.COUNTER_TRACKING_ENABLED] ?: true,
            lightningEnabled = prefs[Keys.LIGHTNING_ENABLED] ?: true,
            garminBridgeEnabled = prefs[Keys.GARMIN_BRIDGE_ENABLED] ?: false,
            garminBridgePort = prefs[Keys.GARMIN_BRIDGE_PORT] ?: 8765,
            manualLocation = manual,
            pinnedLocations = pinned,
            seenHazardIds = prefs[Keys.SEEN_HAZARD_IDS] ?: emptySet(),
            trackerRules = rules
        )
    }

    suspend fun setRadiusKm(radiusKm: Int) {
        context.dataStore.edit { it[Keys.RADIUS_KM] = radiusKm }
    }

    suspend fun setUseImperial(useImperial: Boolean) {
        context.dataStore.edit {
            it[Keys.USE_IMPERIAL] = useImperial
            it[Keys.USE_FAHRENHEIT] = useImperial
        }
    }

    suspend fun setMinMagnitude(minMagnitude: Double) {
        context.dataStore.edit { it[Keys.MIN_MAGNITUDE] = minMagnitude }
    }

    suspend fun setSyncIntervalMinutes(minutes: Int) {
        context.dataStore.edit { it[Keys.SYNC_INTERVAL_MINUTES] = minutes }
    }

    suspend fun setPersistentMonitorEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PERSISTENT_MONITOR_ENABLED] = enabled }
    }

    suspend fun setSirenAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SIREN_ALERTS_ENABLED] = enabled }
    }

    suspend fun setSirenMinThreatValue(minThreatValue: Int) {
        context.dataStore.edit { it[Keys.SIREN_MIN_THREAT_VALUE] = minThreatValue }
    }

    suspend fun setAutoDownloadOfflineMaps(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD_OFFLINE_MAPS] = enabled }
    }

    suspend fun setCounterTrackingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.COUNTER_TRACKING_ENABLED] = enabled }
    }

    suspend fun setLightningEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIGHTNING_ENABLED] = enabled }
    }

    suspend fun setGarminBridgeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.GARMIN_BRIDGE_ENABLED] = enabled }
    }

    suspend fun recordSeenHazardIds(ids: Collection<String>) {
        context.dataStore.edit { prefs ->
            val merged = (prefs[Keys.SEEN_HAZARD_IDS].orEmpty() + ids).toList().takeLast(250).toSet()
            prefs[Keys.SEEN_HAZARD_IDS] = merged
        }
    }

    suspend fun upsertTrackerRule(rule: TrackerRule) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TRACKER_RULES_JSON]?.let { json ->
                runCatching { rulesAdapter.fromJson(json) }.getOrNull()
            }.orEmpty().toMutableList()
            current.removeAll {
                it.trackerId == rule.trackerId || it.macAddress.equals(rule.macAddress, ignoreCase = true)
            }
            current.add(0, rule.toDto())
            prefs[Keys.TRACKER_RULES_JSON] = rulesAdapter.toJson(current.take(100))
        }
    }

    suspend fun removeTrackerRule(trackerId: String, macAddress: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TRACKER_RULES_JSON]?.let { json ->
                runCatching { rulesAdapter.fromJson(json) }.getOrNull()
            }.orEmpty().filterNot {
                it.trackerId == trackerId || it.macAddress.equals(macAddress, ignoreCase = true)
            }
            prefs[Keys.TRACKER_RULES_JSON] = rulesAdapter.toJson(current)
        }
    }

    suspend fun setManualLocation(location: LocationPoint?) {
        context.dataStore.edit { prefs ->
            if (location == null) {
                prefs.remove(Keys.MANUAL_LOCATION_JSON)
            } else {
                prefs[Keys.MANUAL_LOCATION_JSON] = singleAdapter.toJson(location.toDto())
            }
        }
    }

    suspend fun togglePinnedLocation(location: LocationPoint) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_LOCATIONS_JSON]?.let { json ->
                runCatching { listAdapter.fromJson(json) }.getOrNull()
            }.orEmpty().toMutableList()

            val existingIdx = current.indexOfFirst {
                kotlin.math.abs(it.latitude - location.latitude) < 0.02 &&
                    kotlin.math.abs(it.longitude - location.longitude) < 0.02
            }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(0, location.copy(isDeviceGps = false).toDto())
            }
            prefs[Keys.PINNED_LOCATIONS_JSON] = listAdapter.toJson(current.take(8))
        }
    }

    private fun StoredLocationDto.toDomain() = LocationPoint(
        latitude = latitude,
        longitude = longitude,
        displayName = displayName,
        adminArea = adminArea,
        countryCode = countryCode,
        isDeviceGps = isDeviceGps
    )

    private fun LocationPoint.toDto() = StoredLocationDto(
        latitude = latitude,
        longitude = longitude,
        displayName = displayName,
        adminArea = adminArea,
        countryCode = countryCode,
        isDeviceGps = isDeviceGps
    )

    private fun StoredTrackerRuleDto.toDomain() = TrackerRule(
        trackerId = trackerId,
        macAddress = macAddress,
        vendorLabel = vendorLabel,
        isBlacklisted = isBlacklisted,
        addedAtEpochMs = addedAtEpochMs
    )

    private fun TrackerRule.toDto() = StoredTrackerRuleDto(
        trackerId = trackerId,
        macAddress = macAddress,
        vendorLabel = vendorLabel,
        isBlacklisted = isBlacklisted,
        addedAtEpochMs = addedAtEpochMs
    )
}
