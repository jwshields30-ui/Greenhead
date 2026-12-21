package app.greenhead.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.math.roundToInt

/** Daily weather at one point up the flyway. */
data class NorthDay(
    val date: LocalDate,
    val minF: Double,
    val maxF: Double,
    val snowIn: Double,
    val windFromDeg: Double,
    val windMaxMph: Double,
)

data class NorthPoint(val milesNorth: Int, val location: LatLon, val days: List<NorthDay>)

data class PushDay(
    val date: LocalDate,
    /** 0-10: how strongly weather up north should push new birds toward you. */
    val score: Int,
    val reasons: List<String>,
    /** Nearest point north of you with a hard freeze that day, in miles, or null if none within range. */
    val freezeLineMiles: Int?,
    /** Nearest point north of you with fresh snow that day, in miles, or null. */
    val snowLineMiles: Int?,
)

/**
 * Migration radar. Ducks and geese move south ahead of hard freezes, fresh snow, and strong
 * north winds behind cold fronts. We sample forecast weather at points up the flyway north of the
 * hunter and turn those triggers into a 0-10 "push" score for each day. This rates the weather that
 * moves birds; it can't see the birds themselves.
 */
object MigrationRadar {

    val SAMPLE_MILES = listOf(100, 200, 300, 400, 500, 600, 750, 900)
    private const val METERS_PER_MILE = 1609.344

    /** Atlantic flyway birds come down the coast from the NNE; elsewhere mostly from due north. */
    fun flywayBearing(home: LatLon): Double = if (home.lon > -82.0) 20.0 else 0.0

    fun samplePoints(home: LatLon): List<Pair<Int, LatLon>> {
        val bearing = flywayBearing(home)
        return SAMPLE_MILES.map { mi -> mi to Geo.destination(home, bearing, mi * METERS_PER_MILE) }
    }

    fun url(points: List<LatLon>): String =
        "https://api.open-meteo.com/v1/forecast?latitude=" + points.joinToString(",") { "%.3f".format(java.util.Locale.US, it.lat) } +
            "&longitude=" + points.joinToString(",") { "%.3f".format(java.util.Locale.US, it.lon) } +
            "&daily=temperature_2m_min,temperature_2m_max,snowfall_sum,wind_direction_10m_dominant,wind_speed_10m_max" +
            "&temperature_unit=fahrenheit&wind_speed_unit=mph&precipitation_unit=inch&timezone=auto&past_days=1&forecast_days=8"

    @Serializable
    private data class Loc(val daily: Daily)

    @Serializable
    private data class Daily(
        val time: List<String>,
        val temperature_2m_min: List<Double?>,
        val temperature_2m_max: List<Double?>,
        val snowfall_sum: List<Double?>,
        val wind_direction_10m_dominant: List<Double?>,
        val wind_speed_10m_max: List<Double?>,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /** Parses Open-Meteo's multi-location response (a JSON array, one entry per point). */
    fun parse(body: String, points: List<Pair<Int, LatLon>>): List<NorthPoint> {
        val trimmed = body.trim()
        val locs = if (trimmed.startsWith("[")) json.decodeFromString<List<Loc>>(trimmed) else listOf(json.decodeFromString<Loc>(trimmed))
        return locs.zip(points).map { (loc, p) ->
            val d = loc.daily
            NorthPoint(p.first, p.second, d.time.indices.mapNotNull { i ->
                NorthDay(
                    date = LocalDate.parse(d.time[i]),
                    minF = d.temperature_2m_min.getOrNull(i) ?: return@mapNotNull null,
                    maxF = d.temperature_2m_max.getOrNull(i) ?: return@mapNotNull null,
                    snowIn = d.snowfall_sum.getOrNull(i) ?: 0.0,
                    windFromDeg = d.wind_direction_10m_dominant.getOrNull(i) ?: 180.0,
                    windMaxMph = d.wind_speed_10m_max.getOrNull(i) ?: 0.0,
                )
            })
        }
    }

    fun pushForecast(points: List<NorthPoint>, today: LocalDate, days: Int = 7): List<PushDay> =
        (0 until days).mapNotNull { off -> scoreDay(points, today.plusDays(off.toLong())) }

    fun scoreDay(points: List<NorthPoint>, date: LocalDate): PushDay? {
        if (points.none { p -> p.days.any { it.date == date } }) return null
        var total = 0.0
        var freezes = 0
        var snows = 0
        var northWinds = 0
        var drops = 0
        var biggestDrop = 0.0
        var deepest = Double.MAX_VALUE
        var freezeLine: Int? = null
        var snowLine: Int? = null
        for (p in points.sortedBy { it.milesNorth }) {
            val day = p.days.firstOrNull { it.date == date } ?: continue
            val prev = p.days.firstOrNull { it.date == date.minusDays(1) }
            // Closer weather moves birds to you sooner, so it counts a little more.
            val weight = 1.2 - p.milesNorth / 1500.0
            var s = 0.0
            if (day.minF <= 20) { s += 2.0; freezes++ } else if (day.minF <= 28) { s += 1.0; freezes++ }
            if (day.minF <= 28 && freezeLine == null) freezeLine = p.milesNorth
            if (day.snowIn >= 1.0) { s += 2.0; snows++ } else if (day.snowIn >= 0.2) { s += 1.0; snows++ }
            if (day.snowIn >= 0.2 && snowLine == null) snowLine = p.milesNorth
            val northerly = day.windFromDeg >= 290 || day.windFromDeg <= 50
            if (northerly && day.windMaxMph >= 12) { s += 1.5; northWinds++ }
            if (prev != null) {
                val drop = prev.maxF - day.maxF
                if (drop >= 15) { s += 1.5; drops++ } else if (drop >= 8) { s += 0.7; drops++ }
                biggestDrop = maxOf(biggestDrop, drop)
            }
            deepest = minOf(deepest, day.minF)
            total += s * weight
        }
        // 8 points with strong triggers everywhere would score about 40; a real push is well under that.
        val score = (total / 2.2).roundToInt().coerceIn(0, 10)
        val reasons = buildList {
            if (freezes > 0) add("Hard freeze at $freezes of ${points.size} points north (low ${deepest.roundToInt()}°)")
            if (snows > 0) add("Fresh snow at $snows points north")
            if (northWinds > 0) add("Strong north winds at $northWinds points")
            if (drops > 0) add("Temperatures dropping up to ${biggestDrop.roundToInt()}° from the day before")
            if (isEmpty()) add("No freeze, snow, or north wind up the flyway")
        }
        return PushDay(date, score, reasons, freezeLine, snowLine)
    }

    fun label(score: Int) = when {
        score >= 8 -> "Big push"
        score >= 5 -> "Good push"
        score >= 3 -> "Some movement"
        else -> "Quiet"
    }
}
