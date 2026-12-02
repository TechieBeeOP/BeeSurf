package com.example.widgets

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

data class CitySearchResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Fetches live weather and geocoding data from Open-Meteo (no API key required)
 * and resolves optional coarse device coordinates when the user taps the GPS button.
 */
class WeatherWidgetClient(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun searchCities(query: String): List<CitySearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json"
        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyList()
            val body = response.body?.string().orEmpty()
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val name = item.optString("name").ifBlank { continue }
                    val admin = item.optString("admin1")
                    val country = item.optString("country_code")
                    val label = listOf(name, admin, country)
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(", ")
                    add(
                        CitySearchResult(
                            displayName = label,
                            latitude = item.optDouble("latitude"),
                            longitude = item.optDouble("longitude")
                        )
                    )
                }
            }
        }
    }

    suspend fun fetchForecast(
        cityName: String,
        latitude: Double,
        longitude: Double
    ): Result<WeatherWidgetData> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append("https://api.open-meteo.com/v1/forecast")
                append("?latitude=").append(latitude)
                append("&longitude=").append(longitude)
                append("&current=temperature_2m,apparent_temperature,is_day,weather_code")
                append("&daily=weather_code,temperature_2m_max,temperature_2m_min")
                append("&timezone=auto&forecast_days=4")
            }
            val request = Request.Builder().url(url).get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Weather service returned HTTP ${response.code}")
                }
                val root = JSONObject(response.body?.string().orEmpty())
                val current = root.getJSONObject("current")
                val temp = current.optDouble("temperature_2m", 24.0).roundToInt()
                val feels = current.optDouble("apparent_temperature", temp.toDouble()).roundToInt()
                val code = current.optInt("weather_code", 0)
                val isDay = current.optInt("is_day", 1) == 1

                val daily = root.optJSONObject("daily")
                val times = daily?.optJSONArray("time")
                val maxArr = daily?.optJSONArray("temperature_2m_max")
                val minArr = daily?.optJSONArray("temperature_2m_min")
                val codeArr = daily?.optJSONArray("weather_code")

                val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())

                val forecast = buildList {
                    val count = times?.length() ?: 0
                    for (i in 0 until minOf(count, 4)) {
                        val dateStr = times?.optString(i).orEmpty()
                        val label = if (i == 0) {
                            "Today"
                        } else {
                            runCatching {
                                parser.parse(dateStr)?.let { dayFmt.format(it) } ?: "Day"
                            }.getOrDefault("Day")
                        }
                        add(
                            DailyForecastPoint(
                                dayLabel = label,
                                maxTempC = maxArr?.optDouble(i, temp.toDouble())?.roundToInt() ?: temp,
                                minTempC = minArr?.optDouble(i, (temp - 5).toDouble())?.roundToInt() ?: (temp - 5),
                                weatherCode = codeArr?.optInt(i, code) ?: code
                            )
                        )
                    }
                }

                WeatherWidgetData(
                    cityName = cityName,
                    latitude = latitude,
                    longitude = longitude,
                    currentTempC = temp,
                    feelsLikeC = feels,
                    weatherCode = code,
                    isDay = isDay,
                    conditionLabel = describeWeatherCode(code),
                    dailyForecast = forecast,
                    lastUpdatedMillis = System.currentTimeMillis()
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchForecastForCurrentLocation(): Result<WeatherWidgetData> = withContext(Dispatchers.IO) {
        runCatching {
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: error("Location service unavailable")
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.GPS_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            var bestLocation: Location? = null
            for (provider in providers) {
                val loc = runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                if (loc != null && (bestLocation == null || loc.time > bestLocation.time)) {
                    bestLocation = loc
                }
            }
            val resolved = bestLocation ?: error("No recent GPS fix yet — pick a city manually.")
            val city = resolveCityName(resolved.latitude, resolved.longitude)
            fetchForecast(city, resolved.latitude, resolved.longitude).getOrThrow()
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveCityName(lat: Double, lon: Double): String {
        return runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea ?: "Current Location"
        }.getOrDefault("Current Location")
    }

    companion object {
        fun describeWeatherCode(code: Int): String = when (code) {
            0 -> "Clear sky"
            1, 2 -> "Partly cloudy"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55, 56, 57 -> "Drizzle"
            61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
            71, 73, 75, 77, 85, 86 -> "Snow"
            95, 96, 99 -> "Thunderstorm"
            else -> "Clear sky"
        }
    }
}
