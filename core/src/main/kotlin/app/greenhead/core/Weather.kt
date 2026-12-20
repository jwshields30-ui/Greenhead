package app.greenhead.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.ZoneId

data class HourlyWeather(
    val time: LocalDateTime,
    val tempF: Double,
    val pressureHpa: Double,
    val windMph: Double,
    val windFromDeg: Double,
    val precipIn: Double,
    val cloudPct: Double,
)

data class Forecast(val zone: ZoneId, val hours: List<HourlyWeather>) {
    fun at(time: LocalDateTime): HourlyWeather? = hours.minByOrNull { kotlin.math.abs(java.time.Duration.between(it.time, time).toMinutes()) }
}

/** Open-Meteo (https://open-meteo.com) free forecast API. No key required. */
object OpenMeteo {

    fun url(location: LatLon): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${location.lat}&longitude=${location.lon}" +
            "&hourly=temperature_2m,pressure_msl,wind_speed_10m,wind_direction_10m,precipitation,cloud_cover" +
            "&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=inch" +
            "&timezone=auto&past_days=1&forecast_days=8"

    @Serializable
    private data class Response(val timezone: String, val hourly: Hourly)

    @Serializable
    private data class Hourly(
        val time: List<String>,
        val temperature_2m: List<Double?>,
        val pressure_msl: List<Double?>,
        val wind_speed_10m: List<Double?>,
        val wind_direction_10m: List<Double?>,
        val precipitation: List<Double?>,
        val cloud_cover: List<Double?>,
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String): Forecast {
        val r = json.decodeFromString(Response.serializer(), body)
        val h = r.hourly
        val hours = h.time.indices.mapNotNull { i ->
            HourlyWeather(
                time = LocalDateTime.parse(h.time[i]),
                tempF = h.temperature_2m.getOrNull(i) ?: return@mapNotNull null,
                pressureHpa = h.pressure_msl.getOrNull(i) ?: return@mapNotNull null,
                windMph = h.wind_speed_10m.getOrNull(i) ?: 0.0,
                windFromDeg = h.wind_direction_10m.getOrNull(i) ?: 0.0,
                precipIn = h.precipitation.getOrNull(i) ?: 0.0,
                cloudPct = h.cloud_cover.getOrNull(i) ?: 0.0,
            )
        }
        return Forecast(ZoneId.of(r.timezone), hours)
    }
}
