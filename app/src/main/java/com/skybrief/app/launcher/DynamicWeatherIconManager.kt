package com.skybrief.app.launcher

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.skybrief.app.data.model.WeatherReport
import com.skybrief.app.data.model.WeatherThemeType
import com.skybrief.app.widget.HkWeatherWidgetProvider
import kotlin.math.roundToInt

data class HkWeatherSnapshot(
    val cityName: String,
    val themeType: WeatherThemeType,
    val temperatureC: Int,
    val conditionLabel: String,
    val emoji: String,
    val pressureHpa: Int,
    val humidity: Int,
    val updatedAt: String,
)

object DynamicWeatherIconManager {
    private const val PREFS_NAME = "skybrief_hk_weather_icon"
    private const val KEY_ENABLED = "dynamic_icon_enabled"
    private const val KEY_CITY_NAME = "hk_city_name"
    private const val KEY_ACTIVE_THEME = "active_theme"
    private const val KEY_PENDING_THEME = "pending_theme"
    private const val KEY_TEMP = "hk_temp"
    private const val KEY_CONDITION = "hk_condition"
    private const val KEY_EMOJI = "hk_emoji"
    private const val KEY_PRESSURE = "hk_pressure"
    private const val KEY_HUMIDITY = "hk_humidity"
    private const val KEY_UPDATED = "hk_updated"

    @Volatile
    private var appInForeground: Boolean = false

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground = inForeground
    }

    internal fun isAppInForeground(): Boolean = appInForeground

    internal fun aliasClassNameFor(themeType: WeatherThemeType): String = when (themeType) {
        WeatherThemeType.CLEAR_DAY -> "com.skybrief.app.launcher.ClearDay"
        WeatherThemeType.CLEAR_NIGHT -> "com.skybrief.app.launcher.ClearNight"
        WeatherThemeType.CLOUDY -> "com.skybrief.app.launcher.Cloudy"
        WeatherThemeType.RAIN -> "com.skybrief.app.launcher.Rain"
        WeatherThemeType.STORM -> "com.skybrief.app.launcher.Storm"
        WeatherThemeType.FOG -> "com.skybrief.app.launcher.Fog"
        WeatherThemeType.SNOW -> "com.skybrief.app.launcher.Snow"
    }

    fun themeDisplayLabel(themeType: WeatherThemeType): String = when (themeType) {
        WeatherThemeType.CLEAR_DAY -> "☀️ 晴朗白天"
        WeatherThemeType.CLEAR_NIGHT -> "🌙 星空夜晚"
        WeatherThemeType.CLOUDY -> "⛅ 多雲"
        WeatherThemeType.RAIN -> "🌧️ 下雨陣雨"
        WeatherThemeType.STORM -> "⛈️ 雷暴閃電"
        WeatherThemeType.FOG -> "🌫️ 迷霧"
        WeatherThemeType.SNOW -> "❄️ 飄雪"
    }

    fun isDynamicIconEnabled(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setDynamicIconEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) {
            // Queue default ClearDay icon safely for next background transition
            prefs.edit().putString(KEY_PENDING_THEME, WeatherThemeType.CLEAR_DAY.name).apply()
        }
    }

    fun recordHongKongWeather(
        context: Context,
        report: WeatherReport,
        applyIconImmediately: Boolean = false,
    ) {
        val appContext = context.applicationContext
        val current = report.current
        val theme = current.condition.themeType

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_CITY_NAME, report.city.name)
            .putString(KEY_PENDING_THEME, theme.name)
            .putInt(KEY_TEMP, current.temperatureC.roundToInt())
            .putString(KEY_CONDITION, current.condition.label)
            .putString(KEY_EMOJI, current.condition.emoji)
            .putInt(KEY_PRESSURE, current.pressureMslHpa.roundToInt())
            .putInt(KEY_HUMIDITY, current.relativeHumidity)
            .putString(KEY_UPDATED, report.updatedAtLabel)
            .apply()

        runCatching { HkWeatherWidgetProvider.updateAllWidgets(appContext) }

        if (applyIconImmediately && !appInForeground) {
            applyPendingIconIfNeeded(appContext)
        }
    }

    fun getLastSnapshot(context: Context): HkWeatherSnapshot? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_TEMP)) return null
        val themeName = prefs.getString(KEY_PENDING_THEME, null)
            ?: prefs.getString(KEY_ACTIVE_THEME, WeatherThemeType.CLEAR_DAY.name)
        val theme = runCatching { WeatherThemeType.valueOf(themeName ?: "") }
            .getOrDefault(WeatherThemeType.CLEAR_DAY)

        return HkWeatherSnapshot(
            cityName = prefs.getString(KEY_CITY_NAME, "香港") ?: "香港",
            themeType = theme,
            temperatureC = prefs.getInt(KEY_TEMP, 0),
            conditionLabel = prefs.getString(KEY_CONDITION, "晴朗") ?: "晴朗",
            emoji = prefs.getString(KEY_EMOJI, "☀️") ?: "☀️",
            pressureHpa = prefs.getInt(KEY_PRESSURE, 1013),
            humidity = prefs.getInt(KEY_HUMIDITY, 60),
            updatedAt = prefs.getString(KEY_UPDATED, "") ?: "",
        )
    }

    /**
     * Switches the active launcher activity-alias to match the latest Hong Kong weather.
     * Always enables the target alias BEFORE disabling others so the launcher never sees 0 icons.
     */
    fun applyPendingIconIfNeeded(context: Context): Boolean {
        // Never disable the active launcher alias while the app is open in the foreground,
        // otherwise Android/HyperOS immediately closes the active foreground task (~1s after launch).
        if (appInForeground) return false

        return runCatching {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val enabled = prefs.getBoolean(KEY_ENABLED, true)
            val targetTheme = if (enabled) {
                val pendingName = prefs.getString(KEY_PENDING_THEME, null) ?: return@runCatching false
                runCatching { WeatherThemeType.valueOf(pendingName) }.getOrNull() ?: return@runCatching false
            } else {
                WeatherThemeType.CLEAR_DAY
            }

            val pm = appContext.packageManager
            val targetClassName = aliasClassNameFor(targetTheme)
            val targetComponent = ComponentName(appContext.packageName, targetClassName)

            val currentState = pm.getComponentEnabledSetting(targetComponent)
            val alreadyActive = currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && targetTheme == WeatherThemeType.CLEAR_DAY)

            if (alreadyActive && prefs.getString(KEY_ACTIVE_THEME, null) == targetTheme.name) {
                return@runCatching false
            }

            // Step 1: Enable the target alias first
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )

            // Step 2: Disable all other weather aliases
            WeatherThemeType.entries.forEach { otherTheme ->
                if (otherTheme != targetTheme) {
                    val otherComponent = ComponentName(appContext.packageName, aliasClassNameFor(otherTheme))
                    if (pm.getComponentEnabledSetting(otherComponent) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        pm.setComponentEnabledSetting(
                            otherComponent,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP,
                        )
                    }
                }
            }

            prefs.edit().putString(KEY_ACTIVE_THEME, targetTheme.name).apply()
            true
        }.getOrDefault(false)
    }
}
