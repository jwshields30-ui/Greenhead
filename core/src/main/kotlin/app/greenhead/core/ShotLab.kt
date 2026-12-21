package app.greenhead.core

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow

enum class ShotType(val label: String, val densityKgM3: Double, val typicalMuzzleFps: Int) {
    STEEL("Steel", 7_860.0, 1450),
    BISMUTH("Bismuth", 9_600.0, 1350),
    TSS("TSS (tungsten)", 18_000.0, 1200),
}

data class ShotSize(val label: String, val diameterIn: Double)

data class LeadResult(
    val timeOfFlightSec: Double,
    val leadFeet: Double,
    val remainingFps: Double,
    val pelletEnergyFtLb: Double,
)

/**
 * Sustained-lead calculator. Treats each pellet as a sphere slowing with quadratic drag:
 * v(x) = v0·e^(−kx), with k = 3·ρair·Cd / (4·ρpellet·d). Time to cover x is (e^(kx) − 1)/(k·v0).
 * The lead is how far the bird flies in that time. Real-world leads also depend on swing and
 * reaction time; this is the physics part.
 */
object ShotLab {
    val sizes = listOf(
        ShotSize("BBB", 0.19), ShotSize("BB", 0.18), ShotSize("1", 0.16), ShotSize("2", 0.15),
        ShotSize("3", 0.14), ShotSize("4", 0.13), ShotSize("5", 0.12), ShotSize("6", 0.11),
        ShotSize("7", 0.10), ShotSize("9", 0.08),
    )

    private const val AIR_DENSITY = 1.225
    private const val DRAG_COEFF = 0.6
    private const val M_PER_YD = 0.9144
    private const val M_PER_FT = 0.3048

    fun calculate(distanceYd: Double, birdMph: Double, type: ShotType, size: ShotSize, muzzleFps: Double): LeadResult {
        val d = size.diameterIn * 0.0254
        val k = 3 * AIR_DENSITY * DRAG_COEFF / (4 * type.densityKgM3 * d)
        val v0 = muzzleFps * M_PER_FT
        val x = distanceYd * M_PER_YD
        val t = (exp(k * x) - 1) / (k * v0)
        val v = v0 * exp(-k * x)
        val massKg = type.densityKgM3 * PI * d.pow(3) / 6
        val energyJ = 0.5 * massKg * v * v
        return LeadResult(
            timeOfFlightSec = t,
            leadFeet = birdMph * 5280.0 / 3600.0 * t,
            remainingFps = v / M_PER_FT,
            pelletEnergyFtLb = energyJ * 0.737562,
        )
    }

    /** Typical cruising speeds, mph. Birds working decoys are slower; spooked birds faster. */
    val birdSpeeds = linkedMapOf(
        "Mallard / big dabbler" to 45.0,
        "Teal" to 50.0,
        "Wood duck" to 45.0,
        "Diver (scaup, can, redhead)" to 55.0,
        "Canada goose" to 40.0,
        "Snow goose" to 45.0,
        "Decoying, wings cupped" to 25.0,
    )

    /** Choke and load suggestions, by situation. General guidance; pattern your own gun. */
    val chokeGuide = listOf(
        "Decoying ducks, 20 to 35 yd" to "Improved cylinder or light modified. Steel #3 or #4, bismuth #4 or #5, or TSS #7 to #9.",
        "Pass shooting ducks, 35 to 45 yd" to "Modified. Steel #2 or #3, bismuth #3 or #4, or TSS #7.",
        "Timber and small water, under 25 yd" to "Skeet or improved cylinder. Steel #4 to #6 or bismuth #5.",
        "Geese over decoys" to "Modified. Steel BB or #1, bismuth #2, or TSS #7.",
        "Big divers on open water" to "Modified. Steel #2 or bismuth #3.",
        "Steel shot and old guns" to "Don't shoot steel through tighter than modified, and never through older guns not rated for it. Check your gun maker's guidance.",
    )

    fun duckLengths(leadFeet: Double) = leadFeet / 1.8
}
