package app.greenhead.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

enum class Quarry(val label: String) { DUCKS("Ducks"), GEESE("Geese") }

enum class HuntingPressure(val label: String) { LOW("Low"), MEDIUM("Medium"), HIGH("High") }

enum class Session(val label: String) { MORNING("Morning"), EVENING("Evening") }

data class Factor(val text: String, val impact: Double)

data class SessionScore(
    val date: LocalDate,
    val session: Session,
    val score: Int,
    val factors: List<Factor>,
    val avgTempF: Double,
    val avgWindMph: Double,
    val windFromDeg: Double,
)

/**
 * Rates how favourable conditions are for a hunt window, on a 1-10 scale.
 * This rates the weather, not the birds: it can't promise a flight.
 */
object HuntScorer {

    fun scoreWeek(
        forecast: Forecast,
        location: LatLon,
        quarry: Quarry,
        pressure: HuntingPressure,
        today: LocalDate = LocalDate.now(forecast.zone),
        days: Int = 7,
    ): List<SessionScore> {
        return (0 until days).flatMap { offset ->
            val date = today.plusDays(offset.toLong())
            Session.entries.mapNotNull { scoreSession(forecast, location, date, it, quarry, pressure) }
        }
    }

    fun scoreSession(
        forecast: Forecast,
        location: LatLon,
        date: LocalDate,
        session: Session,
        quarry: Quarry,
        pressure: HuntingPressure,
    ): SessionScore? {
        val sun = SunCalculator.compute(date, location, forecast.zone) ?: return null
        val (start, end) = when (session) {
            Session.MORNING -> sun.legalStart.toLocalDateTime() to sun.sunrise.toLocalDateTime().plusHours(3)
            Session.EVENING -> sun.sunset.toLocalDateTime().minusHours(3) to sun.sunset.toLocalDateTime()
        }
        val window = hoursBetween(forecast, start.minusMinutes(30), end)
        if (window.isEmpty()) return null
        val yesterday = hoursBetween(forecast, start.minusDays(1).minusMinutes(30), end.minusDays(1))
        val priorPressure = forecast.at(start.minusHours(12))?.pressureHpa
        val olderPressure = forecast.at(start.minusHours(24))?.pressureHpa

        val factors = mutableListOf<Factor>()
        val temp = window.map { it.tempF }.average()
        val wind = window.map { it.windMph }.average()
        val windDir = circularMean(window.map { it.windFromDeg })
        val cloud = window.map { it.cloudPct }.average()
        val precip = window.sumOf { it.precipIn }
        val minTemp = window.minOf { it.tempF }
        val nowPressure = window.first().pressureHpa

        // Cold fronts move birds more than anything else.
        if (yesterday.isNotEmpty()) {
            val drop = yesterday.map { it.tempF }.average() - temp
            when {
                drop >= 12 -> factors += Factor("Cold front: ${drop.roundToInt()}° colder than yesterday", 2.5)
                drop >= 6 -> factors += Factor("Cooling trend: ${drop.roundToInt()}° colder than yesterday", 1.2)
                drop <= -10 -> factors += Factor("Warm-up: ${(-drop).roundToInt()}° warmer than yesterday", -1.2)
            }
        }

        if (priorPressure != null) {
            val change12 = nowPressure - priorPressure
            val change24 = olderPressure?.let { priorPressure - it } ?: 0.0
            when {
                change12 >= 3 && change24 < 0 -> factors += Factor("Pressure rising behind a front", 1.0)
                change12 <= -4 -> factors += Factor("Pressure falling fast ahead of weather, so birds should feed hard", 0.7)
                change12 >= 4 -> factors += Factor("Pressure climbing", 0.4)
            }
        }

        when {
            wind < 4 -> factors += Factor("Near calm (${wind.roundToInt()} mph). Birds tend to circle and flare", -1.5)
            wind < 8 -> factors += Factor("Light wind (${wind.roundToInt()} mph)", 0.0)
            wind <= 20 -> factors += Factor("Good wind (${wind.roundToInt()} mph) keeps birds low and working", 1.5)
            wind <= 30 -> factors += Factor("Strong wind (${wind.roundToInt()} mph) pushes birds off big water", if (quarry == Quarry.DUCKS) 0.8 else 0.4)
            else -> factors += Factor("Very high wind (${wind.roundToInt()} mph)", -1.0)
        }

        val northerly = windDir >= 290 || windDir <= 50
        if (northerly && wind >= 6) factors += Factor("${Geo.compassPoint(windDir)} wind", 0.6)
        if (!northerly && windDir in 140.0..220.0 && wind >= 6) factors += Factor("South wind", -0.4)

        when {
            cloud >= 70 -> factors += Factor("Overcast skies", 1.0)
            cloud <= 20 && wind < 8 -> factors += Factor("Bluebird sky with little wind", -1.2)
        }

        when {
            precip >= 0.5 -> factors += Factor("Heavy rain or snow (${"%.1f".format(precip)} in)", -1.5)
            precip >= 0.02 -> factors += Factor("Light rain or snow", 0.6)
        }

        if (minTemp <= 28) factors += Factor("Hard freeze (${minTemp.roundToInt()}°) can lock up small water and push birds", 0.6)
        if (quarry == Quarry.GEESE && session == Session.MORNING && minTemp <= 20) {
            factors += Factor("Bitter cold. Geese may fly late morning instead of at first light", -0.5)
        }

        val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
        when (pressure) {
            HuntingPressure.HIGH -> if (weekend) factors += Factor("Weekend at a heavily hunted spot", -1.0) else factors += Factor("Heavily hunted spot", -0.5)
            HuntingPressure.MEDIUM -> if (weekend) factors += Factor("Weekend hunting pressure", -0.4)
            HuntingPressure.LOW -> factors += Factor("Lightly hunted spot", 0.5)
        }

        val raw = 5.0 + factors.sumOf { it.impact }
        return SessionScore(
            date = date,
            session = session,
            score = raw.roundToInt().coerceIn(1, 10),
            factors = factors.filter { it.impact != 0.0 }.sortedByDescending { kotlin.math.abs(it.impact) },
            avgTempF = temp,
            avgWindMph = wind,
            windFromDeg = windDir,
        )
    }

    private fun hoursBetween(f: Forecast, from: LocalDateTime, to: LocalDateTime) =
        f.hours.filter { !it.time.isBefore(from) && !it.time.isAfter(to) }

    private fun circularMean(degrees: List<Double>): Double {
        val s = degrees.sumOf { kotlin.math.sin(Math.toRadians(it)) }
        val c = degrees.sumOf { kotlin.math.cos(Math.toRadians(it)) }
        return Geo.normalize(Math.toDegrees(kotlin.math.atan2(s, c)))
    }
}
