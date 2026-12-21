package app.greenhead.android.data

import app.greenhead.core.Forecast
import app.greenhead.core.LatLon
import app.greenhead.core.MigrationRadar
import app.greenhead.core.NorthPoint
import app.greenhead.core.WaterFinder
import app.greenhead.core.WaterPlace
import java.net.URLEncoder
import app.greenhead.core.OpenMeteo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class ForecastResult(val forecast: Forecast, val fetchedAt: Long, val fromCache: Boolean)

data class WaterResult(val places: List<WaterPlace>, val fetchedAt: Long, val fromCache: Boolean)

data class MigrationResult(val points: List<NorthPoint>, val fetchedAt: Long, val fromCache: Boolean)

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

    /** Daily weather at points up the flyway north of [home], cached for a few hours. */
    suspend fun migration(home: LatLon, maxAgeMs: Long = 3 * 60 * 60 * 1000L): MigrationResult = withContext(Dispatchers.IO) {
        val points = MigrationRadar.samplePoints(home)
        val cacheKey = "mig:" + key(home)
        val cached = dao.get(cacheKey)
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.fetchedAt < maxAgeMs) {
            return@withContext MigrationResult(MigrationRadar.parse(cached.json, points), cached.fetchedAt, fromCache = true)
        }
        try {
            val body = download(MigrationRadar.url(points.map { it.second }))
            val parsed = MigrationRadar.parse(body, points)
            dao.put(WeatherCache(cacheKey, body, now))
            MigrationResult(parsed, now, fromCache = false)
        } catch (e: Exception) {
            if (cached != null) MigrationResult(MigrationRadar.parse(cached.json, points), cached.fetchedAt, fromCache = true) else throw e
        }
    }

    /** Refuges, wildlife areas, marshes, and lakes near [center], from OpenStreetMap. Cached for a week. */
    suspend fun water(center: LatLon, maxAgeMs: Long = 7 * 24 * 60 * 60 * 1000L): WaterResult = withContext(Dispatchers.IO) {
        val cacheKey = "water:" + key(center)
        val cached = dao.get(cacheKey)
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.fetchedAt < maxAgeMs) {
            return@withContext WaterResult(WaterFinder.parse(cached.json, center), cached.fetchedAt, fromCache = true)
        }
        try {
            val body = post(WaterFinder.ENDPOINT, "data=" + URLEncoder.encode(WaterFinder.query(center), "UTF-8"))
            val parsed = WaterFinder.parse(body, center)
            dao.put(WeatherCache(cacheKey, body, now))
            WaterResult(parsed, now, fromCache = false)
        } catch (e: Exception) {
            if (cached != null) WaterResult(WaterFinder.parse(cached.json, center), cached.fetchedAt, fromCache = true) else throw e
        }
    }

    private fun post(url: String, form: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.setRequestProperty("User-Agent", "Greenhead-Android")
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        try {
            conn.outputStream.use { it.write(form.toByteArray()) }
            if (conn.responseCode == 429 || conn.responseCode == 504) error("The map data service is busy. Try again in a minute.")
            if (conn.responseCode !in 200..299) error("Map data service returned ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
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
