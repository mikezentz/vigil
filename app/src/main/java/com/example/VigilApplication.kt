package com.example

import android.app.Application
import com.example.data.bluetooth.CounterTrackingMonitor
import com.example.data.lightning.LightningMonitor
import com.example.data.local.UserPreferencesDataStore
import com.example.data.local.VigilDatabase
import com.example.data.location.DeviceLocationProvider
import com.example.data.maps.OfflineTerrainMapManager
import com.example.data.repository.FacilityRepository
import com.example.data.repository.SituationalRepository
import com.example.data.watch.GarminWatchBridgeServer
import java.io.File

class VigilApplication : Application() {

    val database: VigilDatabase by lazy { VigilDatabase.getInstance(this) }
    val preferencesDataStore: UserPreferencesDataStore by lazy { UserPreferencesDataStore(this) }
    val locationProvider: DeviceLocationProvider by lazy { DeviceLocationProvider(this) }
    val facilityRepository: FacilityRepository by lazy {
        FacilityRepository(File(filesDir, "nearby_facilities.json"))
    }
    val repository: SituationalRepository by lazy {
        SituationalRepository(database.situationalCacheDao(), facilityRepository)
    }
    val terrainMapManager: OfflineTerrainMapManager by lazy {
        OfflineTerrainMapManager(this, database.situationalCacheDao())
    }
    val counterTrackingMonitor: CounterTrackingMonitor by lazy {
        CounterTrackingMonitor(this)
    }
    val lightningMonitor: LightningMonitor by lazy {
        LightningMonitor()
    }
    val garminWatchBridge: GarminWatchBridgeServer by lazy {
        GarminWatchBridgeServer().also { bridge ->
            bridge.lightningProvider = { lightningMonitor.currentSummary() }
        }
    }
}
