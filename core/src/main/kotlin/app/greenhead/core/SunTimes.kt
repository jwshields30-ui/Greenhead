package app.greenhead.core

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

data class SunTimes(val sunrise: ZonedDateTime, val sunset: ZonedDateTime) {
    /** Federal framework default: 30 minutes before sunrise to sunset. States can differ. */
    val legalStart: ZonedDateTime get() = sunrise.minusMinutes(30)
    val legalEnd: ZonedDateTime get() = sunset
}

/** NOAA solar calculator (general solar position equations), accurate to about a minute. */
object SunCalculator {

    fun compute(date: LocalDate, location: LatLon, zone: ZoneId): SunTimes? {
        val sunriseUtcMin = eventUtcMinutes(date, location, rising = true) ?: return null
        val sunsetUtcMin = eventUtcMinutes(date, location, rising = false) ?: return null
        val midnightUtc = date.atStartOfDay(ZoneId.of("UTC"))
        return SunTimes(
            sunrise = midnightUtc.plus(Duration.ofSeconds((sunriseUtcMin * 60).toLong())).withZoneSameInstant(zone),
            sunset = midnightUtc.plus(Duration.ofSeconds((sunsetUtcMin * 60).toLong())).withZoneSameInstant(zone),
        )
    }

    private fun eventUtcMinutes(date: LocalDate, loc: LatLon, rising: Boolean): Double? {
        val gamma = 2 * Math.PI / 365.0 * (date.dayOfYear - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
            0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma))
        val decl = 0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val latRad = Math.toRadians(loc.lat)
        val cosHa = cos(Math.toRadians(90.833)) / (cos(latRad) * cos(decl)) - tan(latRad) * tan(decl)
        if (cosHa < -1 || cosHa > 1) return null // polar day or night
        val ha = Math.toDegrees(acos(cosHa))
        val signed = if (rising) ha else -ha
        return 720 - 4 * (loc.lon + signed) - eqTime
    }
}
