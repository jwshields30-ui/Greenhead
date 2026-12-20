package app.greenhead.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

object Geo {
    private const val EARTH_RADIUS_M = 6_371_000.0
    const val METERS_PER_YARD = 0.9144

    fun distanceMeters(a: LatLon, b: LatLon): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from [a] to [b], degrees clockwise from true north, 0..360. */
    fun bearingDegrees(a: LatLon, b: LatLon): Double {
        val phi1 = Math.toRadians(a.lat)
        val phi2 = Math.toRadians(b.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val y = sin(dLon) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLon)
        return normalize(Math.toDegrees(atan2(y, x)))
    }

    /** Point reached by travelling [meters] from [start] along [bearingDeg]. */
    fun destination(start: LatLon, bearingDeg: Double, meters: Double): LatLon {
        val d = meters / EARTH_RADIUS_M
        val brg = Math.toRadians(bearingDeg)
        val phi1 = Math.toRadians(start.lat)
        val lambda1 = Math.toRadians(start.lon)
        val phi2 = asin(sin(phi1) * cos(d) + cos(phi1) * sin(d) * cos(brg))
        val lambda2 = lambda1 + atan2(sin(brg) * sin(d) * cos(phi1), cos(d) - sin(phi1) * sin(phi2))
        val lon = (Math.toDegrees(lambda2) + 540) % 360 - 180
        return LatLon(Math.toDegrees(phi2), lon)
    }

    fun normalize(deg: Double): Double = ((deg % 360) + 360) % 360

    /** Smallest signed difference b - a, in -180..180. */
    fun signedDelta(a: Double, b: Double): Double {
        val d = normalize(b - a)
        return if (d > 180) d - 360 else d
    }

    private val POINTS = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    fun compassPoint(deg: Double): String = POINTS[((normalize(deg) / 22.5).roundToInt()) % 16]
}
