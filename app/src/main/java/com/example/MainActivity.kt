package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.VigilApp
import com.example.ui.theme.VigilTheme
import com.example.ui.viewmodel.SituationalViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SituationalViewModel by viewModels {
        val app = application as VigilApplication
        SituationalViewModel.Factory(
            appContext = app.applicationContext,
            repository = app.repository,
            preferencesDataStore = app.preferencesDataStore,
            locationProvider = app.locationProvider,
            terrainMapManager = app.terrainMapManager,
            counterTrackingMonitor = app.counterTrackingMonitor,
            garminWatchBridge = app.garminWatchBridge,
            lightningMonitor = app.lightningMonitor
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            viewModel.handleNotificationIntent(intent)
        }
        setContent {
            VigilTheme {
                VigilApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleNotificationIntent(intent)
    }
}
