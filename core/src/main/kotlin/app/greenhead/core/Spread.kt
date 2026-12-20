package app.greenhead.core

import kotlin.math.abs

enum class WindFit { GREAT, CROSSWIND, POOR }

data class SpreadAdvice(
    val fit: WindFit,
    /** Direction birds will be flying as they finish (they land into the wind). */
    val birdsApproachFromDeg: Double,
    /** Bearing from the blind to the suggested landing hole. */
    val holeBearingDeg: Double,
    val holeDistanceYards: Int,
    val summary: String,
)

/**
 * Ducks and geese land into the wind. The classic setup puts the wind at the hunter's back
 * so birds finish facing the blind, dropping into an open hole in front of it.
 */
object SpreadAdvisor {

    fun advise(blindFacingDeg: Double, windFromDeg: Double, windMph: Double, holeYards: Int = 25): SpreadAdvice {
        val downwind = Geo.normalize(windFromDeg + 180)
        val offset = abs(Geo.signedDelta(downwind, blindFacingDeg))
        val fit = when {
            offset <= 45 -> WindFit.GREAT
            offset <= 100 -> WindFit.CROSSWIND
            else -> WindFit.POOR
        }
        // Birds approach from downwind, flying upwind toward the spread.
        val approachFrom = downwind
        // Keep the hole in front of the blind, pulled toward the downwind side.
        val holeBearing = when (fit) {
            WindFit.GREAT -> downwind
            WindFit.CROSSWIND -> Geo.normalize(blindFacingDeg + Geo.signedDelta(blindFacingDeg, downwind) / 2)
            WindFit.POOR -> blindFacingDeg
        }
        val windWord = Geo.compassPoint(windFromDeg)
        val summary = when {
            windMph < 3 -> "Near calm. Birds may come from any side, so keep the hole wide and use motion."
            fit == WindFit.GREAT -> "$windWord wind at your back. Birds should finish into the hole right in front of you."
            fit == WindFit.CROSSWIND -> "Crosswind from the $windWord. Shift the hole toward the ${Geo.compassPoint(downwind)} side so birds slide across your face."
            else -> "Wind is in your face. Birds will try to finish behind you, so move or reset the spread to put the $windWord wind at your back."
        }
        return SpreadAdvice(fit, approachFrom, holeBearing, holeYards, summary)
    }
}
