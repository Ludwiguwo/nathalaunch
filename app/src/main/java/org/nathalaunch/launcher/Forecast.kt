package org.nathalaunch.launcher

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.core.content.getSystemService
import androidx.core.content.edit
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt

internal fun requestText(address: String): String {
    val connection = URL(address).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 6500
        connection.readTimeout = 8000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "Nathalaunch/${BuildConfig.VERSION_NAME} (Android)")
        connection.instanceFollowRedirects = false
        check(connection.responseCode == 200)
        return connection.inputStream.bufferedReader().use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(4096)
            while (true) {
                val n = reader.read(buffer)
                if (n == -1) break
                check(output.length + n <= 1024 * 1024)
                output.append(buffer, 0, n)
            }
            output.toString()
        }
    } finally { connection.disconnect() }
}

data class ForecastHour(val time: LocalDateTime, val degrees: Double, val code: Int)
data class ForecastDay(val date: LocalDate, val low: Double, val high: Double, val code: Int)
data class Forecast(
    val place: Place, val time: LocalDateTime, val current: Double, val code: Int,
    val hours: List<ForecastHour>, val days: List<ForecastDay>, val stale: Boolean,
)

fun temperature(celsius: Double, fahrenheit: Boolean) =
    (if (fahrenheit) celsius * 1.8 + 32 else celsius).roundToInt().toString() + "°"

fun weatherName(code: Int): String = when (code) {
    0 -> "Clear"
    1, 2 -> "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    in 51..57 -> "Drizzle"
    in 61..67, in 80..82 -> "Rain"
    in 71..77, 85, 86 -> "Snow"
    in 95..99 -> "Thunderstorms"
    else -> "Overcast"
}

object Weather {
    fun cities(name: String): List<Place> {
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=8&name=" + Uri.encode(name.trim()) +
            "&language=" + Uri.encode(Locale.getDefault().language)
        val results = JSONObject(requestText(url)).optJSONArray("results") ?: return emptyList()
        return List(results.length()) { i ->
            val row = results.getJSONObject(i)
            val label = listOf("name", "admin1", "country").map { row.optString(it) }
                .filter { it.isNotBlank() }.distinct().joinToString(", ")
            Place(label, row.getDouble("latitude"), row.getDouble("longitude"))
        }
    }

    private fun parse(text: String, place: Place, stale: Boolean): Forecast {
        val json = JSONObject(text)
        val now = json.getJSONObject("current")
        val time = LocalDateTime.parse(now.getString("time"))
        val hourly = json.getJSONObject("hourly")
        val daily = json.getJSONObject("daily")
        val hours = List(hourly.getJSONArray("time").length()) { i ->
            ForecastHour(LocalDateTime.parse(hourly.getJSONArray("time").getString(i)),
                hourly.getJSONArray("temperature_2m").getDouble(i), hourly.getJSONArray("weather_code").getInt(i))
        }.filter { it.time.isAfter(time) }.take(48)
        val days = List(daily.getJSONArray("time").length()) { i ->
            ForecastDay(LocalDate.parse(daily.getJSONArray("time").getString(i)),
                daily.getJSONArray("temperature_2m_min").getDouble(i), daily.getJSONArray("temperature_2m_max").getDouble(i),
                daily.getJSONArray("weather_code").getInt(i))
        }
        return Forecast(place, time, now.getDouble("temperature_2m"), now.getInt("weather_code"), hours, days, stale)
    }

    fun forecast(context: Context, place: Place, refresh: Boolean): Forecast? {
        val prefs = context.getSharedPreferences("forecast", Context.MODE_PRIVATE)
        val coords = "latitude=" + place.latitude + "&longitude=" + place.longitude
        val cache = prefs.getString("forecast", null)?.takeIf { prefs.getString("place", null) == coords }
        val age = System.currentTimeMillis() - prefs.getLong("when", 0)
        if (!refresh && cache != null && age in 0..1_800_000L) {
            runCatching { return parse(cache, place, false) }
        }
        return runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?" + coords +
                "&current=temperature_2m,weather_code&hourly=temperature_2m,weather_code" +
                "&daily=temperature_2m_min,temperature_2m_max,weather_code&timezone=auto&forecast_days=8"
            val raw = requestText(url)
            val parsed = parse(raw, place, false)
            prefs.edit {
                putString("forecast", raw)
                putString("place", coords)
                putLong("when", System.currentTimeMillis())
            }
            parsed
        }.getOrNull() ?: cache?.let { runCatching { parse(it, place, true) }.getOrNull() }
    }
}

@SuppressLint("MissingPermission")
fun MainActivity.locateWeather() {
    if (!can(Manifest.permission.ACCESS_COARSE_LOCATION)) {
        request(Manifest.permission.ACCESS_COARSE_LOCATION)
        return
    }
    val manager = getSystemService<LocationManager>() ?: return
    fun save(location: Location?) {
        if (location == null) {
            message("Location unavailable. Try searching for a city.")
            return
        }
        // City-level precision is sufficient for a forecast.
        val place = Place("Current area", round(location.latitude * 10) / 10, round(location.longitude * 10) / 10)
        vm.options { it.copy(weather = place) }
    }
    runCatching {
        if (Build.VERSION.SDK_INT >= 30 && manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
            manager.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, mainExecutor, ::save)
        } else {
            save(manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time })
        }
    }.onFailure { save(null) }
}
