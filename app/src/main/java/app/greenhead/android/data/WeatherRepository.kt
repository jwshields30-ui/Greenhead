package app.greenhead.android.data

import app.greenhead.core.Forecast
import app.greenhead.core.LatLon
import app.greenhead.core.OpenMeteo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class ForecastResult(val forecast: Forecast, val fetchedAt: Long, val fromCache: Boolean)

/** Fetches forecasts and keeps the last good copy per location so the app works offline. */
class WeatherRepository(private val dao: WeatherDao) {

    private fun key(loc: LatLon) = String.format(Locale.US, "%.2f,%.2f", loc.lat, loc.lon)

    suspend fun forecast(location: LatLon, maxAgeMs: Long = 30 * 60 * 1000L): ForecastResult = withContext(Dispatchers.IO) {
        val cached = dao.get(key(location))
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.fetchedAt < maxAgeMs) {
            return@withContext ForecastResult(OpenMeteo.parse(cached.json), cached.fetchedAt, fromCache = true)
        }
        try {
            val body = download(OpenMeteo.url(location))
            val parsed = OpenMeteo.parse(body)
            dao.put(WeatherCache(key(location), body, now))
            ForecastResult(parsed, now, fromCache = false)
        } catch (e: Exception) {
            if (cached != null) ForecastResult(OpenMeteo.parse(cached.json), cached.fetchedAt, fromCache = true) else throw e
        }
    }

    private fun download(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "Greenhead-Android")
        try {
            if (conn.responseCode !in 200..299) error("Weather service returned ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
