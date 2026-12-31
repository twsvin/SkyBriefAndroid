package com.skybrief.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.skybrief.app.data.model.PresetCities
import com.skybrief.app.data.repository.WeatherRepository
import com.skybrief.app.launcher.DynamicWeatherIconManager
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

class HongKongWeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        val repository = WeatherRepository(client)
        val locationProvider = com.skybrief.app.location.DeviceLocationProvider(applicationContext, client)
        val targetCity = locationProvider.loadLastSavedGpsCity() ?: PresetCities.HongKong

        return runCatching {
            val report = repository.fetchWeather(targetCity)
            val applyNow = inputData.getBoolean(KEY_APPLY_ICON_IMMEDIATELY, true) &&
                !DynamicWeatherIconManager.isAppInForeground()
            DynamicWeatherIconManager.recordHongKongWeather(
                context = applicationContext,
                report = report,
                applyIconImmediately = applyNow,
            )
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "skybrief_hk_weather_icon_sync"
        private const val IMMEDIATE_WORK_NAME = "skybrief_hk_weather_immediate_sync"
        const val KEY_APPLY_ICON_IMMEDIATELY = "apply_icon_immediately"

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<HongKongWeatherSyncWorker>(30, TimeUnit.MINUTES)
                .setInitialDelay(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueImmediateSync(
            context: Context,
            applyIconImmediately: Boolean,
        ) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val data = androidx.work.Data.Builder()
                .putBoolean(KEY_APPLY_ICON_IMMEDIATELY, applyIconImmediately)
                .build()

            val request = OneTimeWorkRequestBuilder<HongKongWeatherSyncWorker>()
                .setConstraints(constraints)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
