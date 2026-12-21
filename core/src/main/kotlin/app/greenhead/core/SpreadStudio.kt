package app.greenhead.core

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

enum class DecoyKind(val label: String) { MALLARD("Mallards"), DABBLER("Other dabblers"), DIVER("Divers"), GOOSE("Geese") }

enum class SpreadPattern(val label: String, val tip: String) {
    J_HOOK("J-hook", "The go-to for dabblers. Birds swing along the tail and finish in the hole inside the hook."),
    U_SHAPE("U", "Two arms with the hole between them. Good for bigger spreads and crosswinds."),
    LANDING_STRIP("Landing strip", "Two lines with a runway between them. Simple and great for late-season, call-shy birds."),
    DIVER_HOOK("Diver hook", "A big raft near the blind with a long line running downwind. Divers follow the line in."),
    TIMBER_HOLE("Timber hole", "A small ring around an open hole. In timber and tight cover, birds drop straight down."),
    FIELD_KILL_HOLE("Field kill hole", "Family groups upwind and to the sides of your layout blinds, with the kill hole just in front."),
}

data class Decoy(val x: Double, val y: Double, val kind: DecoyKind)

/**
 * A decoy layout in yards, in a wind frame: the blind is at (0, 0), the wind blows toward +y
 * (so the hunter faces +y with the wind at their back), and birds approach from +y, flying into
 * the wind toward the hole.
 */
data class SpreadLayout(
    val pattern: SpreadPattern,
    val decoys: List<Decoy>,
    val holeX: Double,
    val holeY: Double,
    val holeRadius: Double,
    /** Where birds start their final glide, for drawing the finishing line. */
    val approachX: Double,
    val approachY: Double,
)

object SpreadStudio {

    fun build(pattern: SpreadPattern, counts: Map<DecoyKind, Int>, seed: Int = 7): SpreadLayout {
        val total = counts.values.sum().coerceAtLeast(1)
        val rnd = Random(seed)
        val points: List<Pair<Double, Double>> = when (pattern) {
            SpreadPattern.J_HOOK -> {
                // Hook: an arc curling around the hole on the left. Tail: a line running downwind.
                val hook = (total * 0.6).toInt().coerceAtLeast(1)
                arc(-2.0, 24.0, 14.0, 120.0, 300.0, hook) + line(-14.0, 30.0, -6.0, 60.0, total - hook)
            }
            SpreadPattern.U_SHAPE -> {
                val base = total / 4
                val arm = (total - base) / 2
                line(-14.0, 8.0, 14.0, 8.0, base) + line(-16.0, 10.0, -14.0, 45.0, arm) + line(16.0, 10.0, 14.0, 45.0, total - base - arm)
            }
            SpreadPattern.LANDING_STRIP -> {
                val half = total / 2
                line(-9.0, 8.0, -9.0, 55.0, half) + line(9.0, 8.0, 9.0, 55.0, total - half)
            }
            SpreadPattern.DIVER_HOOK -> {
                val raft = (total * 0.65).toInt().coerceAtLeast(1)
                cluster(-14.0, 20.0, 9.0, raft, rnd) + line(-12.0, 32.0, -4.0, 90.0, total - raft)
            }
            SpreadPattern.TIMBER_HOLE -> ring(0.0, 18.0, 9.0, 15.0, total, rnd)
            SpreadPattern.FIELD_KILL_HOLE -> {
                val groups = listOf(-22.0 to -10.0, 22.0 to -10.0, -12.0 to -22.0, 12.0 to -22.0, -28.0 to 6.0, 28.0 to 6.0, 0.0 to -30.0)
                val per = total / groups.size
                groups.flatMapIndexed { i, (gx, gy) ->
                    cluster(gx, gy, 6.0, if (i == groups.lastIndex) total - per * (groups.size - 1) else per, rnd)
                }
            }
        }
        val kinds = DecoyKind.entries.flatMap { k -> List(counts[k] ?: 0) { k } }
        val decoys = points.mapIndexed { i, (x, y) -> Decoy(x, y, kinds.getOrElse(i) { DecoyKind.MALLARD }) }
        val (hx, hy, hr) = when (pattern) {
            SpreadPattern.J_HOOK -> Triple(4.0, 24.0, 7.0)
            SpreadPattern.U_SHAPE -> Triple(0.0, 28.0, 9.0)
            SpreadPattern.LANDING_STRIP -> Triple(0.0, 28.0, 6.0)
            SpreadPattern.DIVER_HOOK -> Triple(2.0, 22.0, 7.0)
            SpreadPattern.TIMBER_HOLE -> Triple(0.0, 18.0, 6.0)
            SpreadPattern.FIELD_KILL_HOLE -> Triple(0.0, 14.0, 8.0)
        }
        return SpreadLayout(pattern, decoys, hx, hy, hr, hx, hy + 55.0)
    }

    /** Suggest a pattern from what's in the bag. */
    fun suggest(counts: Map<DecoyKind, Int>, timber: Boolean = false): SpreadPattern {
        val geese = counts[DecoyKind.GOOSE] ?: 0
        val divers = counts[DecoyKind.DIVER] ?: 0
        val total = counts.values.sum()
        return when {
            timber -> SpreadPattern.TIMBER_HOLE
            geese > total / 2 -> SpreadPattern.FIELD_KILL_HOLE
            divers > total / 2 -> SpreadPattern.DIVER_HOOK
            total >= 36 -> SpreadPattern.U_SHAPE
            total <= 12 -> SpreadPattern.LANDING_STRIP
            else -> SpreadPattern.J_HOOK
        }
    }

    fun distanceFromBlind(x: Double, y: Double) = hypot(x, y)

    private fun line(x1: Double, y1: Double, x2: Double, y2: Double, n: Int): List<Pair<Double, Double>> {
        if (n <= 0) return emptyList()
        if (n == 1) return listOf((x1 + x2) / 2 to (y1 + y2) / 2)
        return (0 until n).map { i -> val t = i / (n - 1.0); (x1 + (x2 - x1) * t) to (y1 + (y2 - y1) * t) }
    }

    private fun arc(cx: Double, cy: Double, r: Double, fromDeg: Double, toDeg: Double, n: Int): List<Pair<Double, Double>> {
        if (n <= 0) return emptyList()
        return (0 until n).map { i ->
            val a = Math.toRadians(fromDeg + (toDeg - fromDeg) * (if (n == 1) 0.5 else i / (n - 1.0)))
            (cx + r * cos(a)) to (cy + r * sin(a))
        }
    }

    private fun cluster(cx: Double, cy: Double, spread: Double, n: Int, rnd: Random): List<Pair<Double, Double>> =
        List(n.coerceAtLeast(0)) {
            val a = rnd.nextDouble(0.0, 2 * Math.PI)
            val r = spread * kotlin.math.sqrt(rnd.nextDouble())
            (cx + r * cos(a)) to (cy + r * sin(a))
        }

    private fun ring(cx: Double, cy: Double, rIn: Double, rOut: Double, n: Int, rnd: Random): List<Pair<Double, Double>> =
        List(n.coerceAtLeast(0)) { i ->
            val a = 2 * Math.PI * i / n.coerceAtLeast(1) + rnd.nextDouble(-0.15, 0.15)
            val r = rnd.nextDouble(rIn, rOut)
            (cx + r * cos(a)) to (cy + r * sin(a))
        }
}
