package com.skybrief.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.skybrief.app.MainActivity
import com.skybrief.app.R
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.launcher.DynamicWeatherIconManager
import com.skybrief.app.launcher.HkWeatherSnapshot
import com.skybrief.app.worker.HongKongWeatherSyncWorker

class HkWeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { appWidgetId ->
            updateWidget(context, appWidgetManager, appWidgetId)
        }
        runCatching {
            HongKongWeatherSyncWorker.schedulePeriodicSync(context)
            HongKongWeatherSyncWorker.enqueueImmediateSync(context, applyIconImmediately = true)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateWidget(context, appWidgetManager, appWidgetId)
    }

    companion object {
        internal const val COMPACT_HEIGHT_THRESHOLD_DP = 112

        internal fun shouldUseCompactLayout(minHeightDp: Int): Boolean {
            return minHeightDp in 1 until COMPACT_HEIGHT_THRESHOLD_DP
        }

        fun updateAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, HkWeatherWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(appContext, manager, id) }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val snapshot = DynamicWeatherIconManager.getLastSnapshot(context)
            val pendingIntent = buildLaunchPendingIntent(context)

            val compactViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_hk_weather_compact,
                snapshot = snapshot,
                includeMeta = false,
                pendingIntent = pendingIntent,
            )
            val fullViews = buildRemoteViews(
                context = context,
                layoutRes = R.layout.widget_hk_weather,
                snapshot = snapshot,
                includeMeta = true,
                pendingIntent = pendingIntent,
            )

            val resolvedViews = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // Native Android 12+ responsive sizing: compact 1-row prevents clipping
                // even under larger system font scales, while expanded sizes (>= 112dp tall)
                // show the rich layout with humidity & pressure pill.
                RemoteViews(
                    mapOf(
                        SizeF(80f, 40f) to compactViews,
                        SizeF(140f, COMPACT_HEIGHT_THRESHOLD_DP.toFloat()) to fullViews,
                    ),
                )
            } else {
                val options = appWidgetManager.getAppWidgetOptions(appWidgetId)
                val minHeightDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 60)
                if (shouldUseCompactLayout(minHeightDp)) compactViews else fullViews
            }

            appWidgetManager.updateAppWidget(appWidgetId, resolvedViews)
        }

        private fun buildRemoteViews(
            context: Context,
            layoutRes: Int,
            snapshot: HkWeatherSnapshot?,
            includeMeta: Boolean,
            pendingIntent: PendingIntent,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, layoutRes)
            if (snapshot != null) {
                views.setInt(R.id.widget_root, "setBackgroundResource", backgroundDrawableFor(snapshot.themeType))
                views.setTextViewText(R.id.widget_city, snapshot.cityName)
                views.setTextViewText(R.id.widget_temp, "${snapshot.temperatureC}°")
                views.setTextViewText(R.id.widget_condition, snapshot.conditionLabel)
                views.setTextViewText(R.id.widget_emoji, snapshot.emoji)
                if (includeMeta) {
                    views.setTextViewText(
                        R.id.widget_meta,
                        "濕度 ${snapshot.humidity}% · ${snapshot.pressureHpa} hPa",
                    )
                }
            } else {
                views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg)
                views.setTextViewText(R.id.widget_city, "香港")
                views.setTextViewText(R.id.widget_temp, "--°")
                views.setTextViewText(R.id.widget_condition, "點擊更新")
                views.setTextViewText(R.id.widget_emoji, "⛅")
                if (includeMeta) {
                    views.setTextViewText(R.id.widget_meta, "Weather")
                }
            }
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            return views
        }

        private fun buildLaunchPendingIntent(context: Context): PendingIntent {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        internal fun backgroundDrawableFor(themeType: WeatherThemeType): Int = when (themeType) {
            WeatherThemeType.CLEAR_DAY -> R.drawable.widget_bg
            WeatherThemeType.CLEAR_NIGHT -> R.drawable.widget_bg_clear_night
            WeatherThemeType.CLOUDY -> R.drawable.widget_bg_cloudy
            WeatherThemeType.RAIN -> R.drawable.widget_bg_rain
            WeatherThemeType.STORM -> R.drawable.widget_bg_storm
            WeatherThemeType.FOG -> R.drawable.widget_bg_fog
            WeatherThemeType.SNOW -> R.drawable.widget_bg_snow
        }
    }
}
