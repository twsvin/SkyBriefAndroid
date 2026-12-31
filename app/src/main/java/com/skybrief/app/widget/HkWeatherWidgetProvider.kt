package com.skybrief.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.skybrief.app.MainActivity
import com.skybrief.app.R
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.launcher.DynamicWeatherIconManager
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
        HongKongWeatherSyncWorker.schedulePeriodicSync(context)
        HongKongWeatherSyncWorker.enqueueImmediateSync(context, applyIconImmediately = true)
    }

    companion object {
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
            val views = RemoteViews(context.packageName, R.layout.widget_hk_weather)
            val snapshot = DynamicWeatherIconManager.getLastSnapshot(context)

            if (snapshot != null) {
                views.setInt(R.id.widget_root, "setBackgroundResource", backgroundDrawableFor(snapshot.themeType))
                views.setTextViewText(R.id.widget_city, snapshot.cityName)
                views.setTextViewText(R.id.widget_temp, "${snapshot.temperatureC}°")
                views.setTextViewText(R.id.widget_condition, snapshot.conditionLabel)
                views.setTextViewText(R.id.widget_emoji, snapshot.emoji)
                views.setTextViewText(
                    R.id.widget_meta,
                    "濕度 ${snapshot.humidity}% · ${snapshot.pressureHpa} hPa",
                )
            } else {
                views.setInt(R.id.widget_root, "setBackgroundResource", R.drawable.widget_bg)
                views.setTextViewText(R.id.widget_city, "香港")
                views.setTextViewText(R.id.widget_temp, "--°")
                views.setTextViewText(R.id.widget_condition, "點擊更新")
                views.setTextViewText(R.id.widget_emoji, "⛅")
                views.setTextViewText(R.id.widget_meta, "晴報 SkyBrief")
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
            appWidgetManager.updateAppWidget(appWidgetId, views)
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
