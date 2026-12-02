package com.example.widgets

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class HomeWidgetType(
    val id: String,
    val title: String,
    val subtitle: String
) {
    CLOCK_DATE(
        id = "clock_date",
        title = "Liquid Clock & Date",
        subtitle = "Crisp digital time, date pill & analog toggle"
    ),
    WEATHER(
        id = "weather",
        title = "Live Weather Glass Card",
        subtitle = "Current temp, condition icon & 4-day forecast"
    ),
    WEEKLY_CALENDAR(
        id = "weekly_calendar",
        title = "Weekly Calendar & Event",
        subtitle = "Mon–Sat week strip with quick event pill"
    ),
    BATTERY_STORAGE(
        id = "battery_storage",
        title = "Battery & Storage Circles",
        subtitle = "Live device battery and available storage gauges"
    ),
    MEDIA_CONTROLLER(
        id = "media_controller",
        title = "Mini Media Controller",
        subtitle = "System media status with Play/Pause & Next"
    ),
    QUICK_DOCK(
        id = "quick_dock",
        title = "Quick Social / App Dock",
        subtitle = "5 customizable one-tap circular icon shortcuts"
    );

    companion object {
        fun fromId(id: String): HomeWidgetType? = entries.firstOrNull { it.id == id }
    }
}

data class DailyForecastPoint(
    val dayLabel: String,
    val maxTempC: Int,
    val minTempC: Int,
    val weatherCode: Int
)

data class WeatherWidgetData(
    val cityName: String = "San Francisco",
    val latitude: Double = 37.7749,
    val longitude: Double = -122.4194,
    val currentTempC: Int? = null,
    val feelsLikeC: Int? = null,
    val weatherCode: Int = 0,
    val isDay: Boolean = true,
    val conditionLabel: String = "Tap to set city",
    val dailyForecast: List<DailyForecastPoint> = emptyList(),
    val lastUpdatedMillis: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class QuickDockShortcut(
    val id: String,
    val label: String,
    val badgeGlyph: String,
    val url: String
)

data class HomeWidgetsState(
    val activeWidgets: List<HomeWidgetType> = emptyList(),
    val clockAnalogMode: Boolean = false,
    val weather: WeatherWidgetData = WeatherWidgetData(),
    val quickEventTitle: String = "Focus & Deep Work",
    val quickEventTime: String = "Today · 10:00 AM",
    val quickDockItems: List<QuickDockShortcut> = defaultQuickDockShortcuts()
)

fun defaultQuickDockShortcuts(): List<QuickDockShortcut> = listOf(
    QuickDockShortcut("x", "X", "X", "https://x.com"),
    QuickDockShortcut("yt", "YouTube", "YT", "https://m.youtube.com"),
    QuickDockShortcut("tg", "Telegram", "TG", "https://t.me"),
    QuickDockShortcut("gh", "GitHub", "GH", "https://github.com"),
    QuickDockShortcut("rd", "Reddit", "RD", "https://www.reddit.com")
)

/**
 * Persists user-selected optional Home widgets, their order, and per-widget configuration
 * inside SharedPreferences as local JSON. Defaults to an empty widget list so Home starts clean.
 */
class HomeWidgetsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadState())
    val state: StateFlow<HomeWidgetsState> = _state.asStateFlow()

    fun addWidget(type: HomeWidgetType) {
        val current = _state.value
        if (type in current.activeWidgets) return
        val updated = current.copy(activeWidgets = current.activeWidgets + type)
        saveAndEmit(updated)
    }

    fun removeWidget(type: HomeWidgetType) {
        val current = _state.value
        val updated = current.copy(activeWidgets = current.activeWidgets.filterNot { it == type })
        saveAndEmit(updated)
    }

    fun moveWidget(type: HomeWidgetType, delta: Int) {
        val list = _state.value.activeWidgets.toMutableList()
        val index = list.indexOf(type)
        if (index < 0) return
        val target = (index + delta).coerceIn(0, list.lastIndex)
        if (target == index) return
        val item = list.removeAt(index)
        list.add(target, item)
        saveAndEmit(_state.value.copy(activeWidgets = list))
    }

    fun toggleClockAnalogMode() {
        val current = _state.value
        saveAndEmit(current.copy(clockAnalogMode = !current.clockAnalogMode))
    }

    fun updateQuickEvent(title: String, time: String) {
        val cleanedTitle = title.trim().ifBlank { "Quick Note" }
        val cleanedTime = time.trim().ifBlank { "Today" }
        saveAndEmit(_state.value.copy(quickEventTitle = cleanedTitle, quickEventTime = cleanedTime))
    }

    fun updateDockShortcut(index: Int, label: String, badgeGlyph: String, url: String) {
        val currentList = _state.value.quickDockItems.toMutableList()
        if (index !in currentList.indices) return
        val normalizedUrl = url.trim().let {
            if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it"
        }
        val cleanLabel = label.trim().ifBlank { "Link" }
        val cleanGlyph = badgeGlyph.trim().take(2).uppercase().ifBlank { cleanLabel.take(2).uppercase() }
        currentList[index] = currentList[index].copy(
            label = cleanLabel,
            badgeGlyph = cleanGlyph,
            url = normalizedUrl
        )
        saveAndEmit(_state.value.copy(quickDockItems = currentList))
    }

    fun setWeatherLoading(loading: Boolean, error: String? = null) {
        val current = _state.value
        _state.value = current.copy(
            weather = current.weather.copy(isLoading = loading, errorMessage = error)
        )
    }

    fun updateWeatherData(weather: WeatherWidgetData) {
        saveAndEmit(_state.value.copy(weather = weather.copy(isLoading = false, errorMessage = null)))
    }

    private fun saveAndEmit(newState: HomeWidgetsState) {
        _state.value = newState
        val root = JSONObject().apply {
            put("widgets", JSONArray().apply {
                newState.activeWidgets.forEach { put(it.id) }
            })
            put("clockAnalogMode", newState.clockAnalogMode)
            put("quickEventTitle", newState.quickEventTitle)
            put("quickEventTime", newState.quickEventTime)
            put("weather", JSONObject().apply {
                val w = newState.weather
                put("cityName", w.cityName)
                put("latitude", w.latitude)
                put("longitude", w.longitude)
                if (w.currentTempC != null) put("currentTempC", w.currentTempC)
                if (w.feelsLikeC != null) put("feelsLikeC", w.feelsLikeC)
                put("weatherCode", w.weatherCode)
                put("isDay", w.isDay)
                put("conditionLabel", w.conditionLabel)
                put("lastUpdatedMillis", w.lastUpdatedMillis)
                put("dailyForecast", JSONArray().apply {
                    w.dailyForecast.forEach { d ->
                        put(JSONObject().apply {
                            put("dayLabel", d.dayLabel)
                            put("maxTempC", d.maxTempC)
                            put("minTempC", d.minTempC)
                            put("weatherCode", d.weatherCode)
                        })
                    }
                })
            })
            put("quickDock", JSONArray().apply {
                newState.quickDockItems.forEach { item ->
                    put(JSONObject().apply {
                        put("id", item.id)
                        put("label", item.label)
                        put("badgeGlyph", item.badgeGlyph)
                        put("url", item.url)
                    })
                }
            })
        }
        prefs.edit().putString(KEY_STATE_JSON, root.toString()).apply()
    }

    private fun loadState(): HomeWidgetsState {
        val raw = prefs.getString(KEY_STATE_JSON, null) ?: return HomeWidgetsState()
        return runCatching {
            val root = JSONObject(raw)
            val widgetsArray = root.optJSONArray("widgets")
            val activeWidgets = buildList {
                if (widgetsArray != null) {
                    for (i in 0 until widgetsArray.length()) {
                        HomeWidgetType.fromId(widgetsArray.optString(i))?.let { add(it) }
                    }
                }
            }
            val weatherObj = root.optJSONObject("weather")
            val weather = if (weatherObj != null) {
                val forecastArr = weatherObj.optJSONArray("dailyForecast")
                val forecast = buildList {
                    if (forecastArr != null) {
                        for (i in 0 until forecastArr.length()) {
                            val d = forecastArr.optJSONObject(i) ?: continue
                            add(
                                DailyForecastPoint(
                                    dayLabel = d.optString("dayLabel", "Day"),
                                    maxTempC = d.optInt("maxTempC", 25),
                                    minTempC = d.optInt("minTempC", 18),
                                    weatherCode = d.optInt("weatherCode", 0)
                                )
                            )
                        }
                    }
                }
                WeatherWidgetData(
                    cityName = weatherObj.optString("cityName", "San Francisco"),
                    latitude = weatherObj.optDouble("latitude", 37.7749),
                    longitude = weatherObj.optDouble("longitude", -122.4194),
                    currentTempC = if (weatherObj.has("currentTempC")) weatherObj.optInt("currentTempC") else null,
                    feelsLikeC = if (weatherObj.has("feelsLikeC")) weatherObj.optInt("feelsLikeC") else null,
                    weatherCode = weatherObj.optInt("weatherCode", 0),
                    isDay = weatherObj.optBoolean("isDay", true),
                    conditionLabel = weatherObj.optString("conditionLabel", "Tap to refresh"),
                    dailyForecast = forecast,
                    lastUpdatedMillis = weatherObj.optLong("lastUpdatedMillis", 0L)
                )
            } else {
                WeatherWidgetData()
            }

            val dockArr = root.optJSONArray("quickDock")
            val dockItems = if (dockArr != null && dockArr.length() > 0) {
                buildList {
                    for (i in 0 until dockArr.length()) {
                        val o = dockArr.optJSONObject(i) ?: continue
                        add(
                            QuickDockShortcut(
                                id = o.optString("id", "dock_$i"),
                                label = o.optString("label", "Link"),
                                badgeGlyph = o.optString("badgeGlyph", "W"),
                                url = o.optString("url", "https://google.com")
                            )
                        )
                    }
                }
            } else {
                defaultQuickDockShortcuts()
            }

            HomeWidgetsState(
                activeWidgets = activeWidgets,
                clockAnalogMode = root.optBoolean("clockAnalogMode", false),
                weather = weather,
                quickEventTitle = root.optString("quickEventTitle", "Focus & Deep Work"),
                quickEventTime = root.optString("quickEventTime", "Today · 10:00 AM"),
                quickDockItems = dockItems
            )
        }.getOrElse { HomeWidgetsState() }
    }

    companion object {
        private const val PREFS_NAME = "beesurf_home_widgets"
        private const val KEY_STATE_JSON = "widgets_state_json"
    }
}
