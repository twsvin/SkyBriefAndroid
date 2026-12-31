package com.skybrief.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.ui.SkyBriefApp
import com.skybrief.app.ui.theme.SkyBriefTheme
import com.skybrief.app.worker.HongKongWeatherSyncWorker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        HongKongWeatherSyncWorker.schedulePeriodicSync(applicationContext)
        setContent {
            SkyBriefTheme {
                SkyBriefApp()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Apply any pending Hong Kong live weather icon change safely as user returns to home screen
        DynamicWeatherIconManager.applyPendingIconIfNeeded(applicationContext)
    }
}
