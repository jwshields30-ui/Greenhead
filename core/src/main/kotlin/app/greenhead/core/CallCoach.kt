package app.greenhead.core

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class DuckCall(val label: String, val howTo: String) {
    HAIL(
        "Hail call",
        "Long and loud to get the attention of far-off birds. 10 to 20 notes that start long and drawn out, then get shorter, quicker, and softer as you go down the scale.",
    ),
    GREETING(
        "Greeting call",
        "The welcome when birds first notice you. 5 to 7 evenly spaced notes that step down in pitch and volume.",
    ),
    COMEBACK(
        "Comeback call",
        "Fast and urgent to turn birds that are leaving. 5 to 8 short, quick, pleading notes with little pause.",
    ),
    FEED_CHUCKLE(
        "Feed chuckle",
        "A rolling, rapid 'tikka-tikka-tuk' that sounds like feeding ducks. Lots of very short notes in a steady rhythm.",
    ),
    LONESOME_HEN(
        "Lonesome hen",
        "One to three slow, drawn-out, nasal quacks with long pauses. Great for call-shy late-season birds.",
    ),
}

data class CallStats(
    val notes: Int,
    val notesPerSecond: Double,
    val avgNoteMs: Double,
    /** Loudness of the last notes compared with the first, 1.0 = same. */
    val endToStartLoudness: Double,
    val durationSec: Double,
)

data class CallScore(val call: DuckCall, val score: Int, val stats: CallStats, val tips: List<String>)

/**
 * Scores a duck call recording by its rhythm: how many notes, how fast, how long each note is,
 * and whether it trails off. This works from loudness alone, so it judges cadence, not tone.
 */
object CallCoach {

    private data class Target(val notes: IntRange, val rate: ClosedFloatingPointRange<Double>, val noteMs: ClosedFloatingPointRange<Double>, val trailsOff: Boolean?)

    private val targets = mapOf(
        DuckCall.HAIL to Target(10..22, 2.5..7.0, 100.0..350.0, true),
        DuckCall.GREETING to Target(5..7, 3.0..7.0, 90.0..250.0, true),
        DuckCall.COMEBACK to Target(5..9, 5.5..10.0, 50.0..140.0, null),
        DuckCall.FEED_CHUCKLE to Target(10..60, 7.0..18.0, 15.0..70.0, false),
        DuckCall.LONESOME_HEN to Target(1..4, 0.3..2.0, 350.0..1000.0, null),
    )

    /** Finds notes in mono PCM samples (-1..1) using a 10 ms loudness envelope. */
    fun analyze(samples: FloatArray, sampleRate: Int): CallStats {
        val frame = (sampleRate / 100).coerceAtLeast(1)
        val env = DoubleArray(samples.size / frame) { f ->
            var sum = 0.0
            for (i in f * frame until (f + 1) * frame) sum += samples[i] * samples[i]
            sqrt(sum / frame)
        }
        if (env.isEmpty()) return CallStats(0, 0.0, 0.0, 1.0, 0.0)
        val sorted = env.sorted()
        val floor = sorted[(sorted.size * 0.1).toInt()]
        val peak = sorted.last()
        val threshold = max(floor * 3, peak * 0.18)

        // Runs of loud frames, merging dips shorter than 30 ms and dropping blips under 20 ms.
        val runs = mutableListOf<IntRange>()
        var start = -1
        var lastLoud = -10
        for (i in env.indices) {
            if (env[i] >= threshold) {
                if (start < 0) start = i
                else if (i - lastLoud > 3) { runs += start..lastLoud; start = i }
                lastLoud = i
            }
        }
        if (start >= 0) runs += start..lastLoud
        val notes = runs.filter { it.last - it.first + 1 >= 2 }
        if (notes.isEmpty()) return CallStats(0, 0.0, 0.0, 1.0, env.size / 100.0)

        val durationSec = (notes.last().last - notes.first().first + 1) / 100.0
        val rate = if (notes.size > 1) (notes.size - 1) / ((notes.last().first - notes.first().first) / 100.0) else 0.0
        val avgMs = notes.map { (it.last - it.first + 1) * 10.0 }.average()
        val loud = notes.map { r -> r.maxOf { env[it] } }
        val third = max(1, loud.size / 3)
        val ratio = loud.takeLast(third).average() / loud.take(third).average()
        return CallStats(notes.size, rate, avgMs, ratio, durationSec)
    }

    fun score(call: DuckCall, stats: CallStats): CallScore {
        val t = targets.getValue(call)
        val tips = mutableListOf<String>()
        var score = 100.0
        if (stats.notes == 0) return CallScore(call, 0, stats, listOf("No notes heard. Get closer to the phone and blow a little louder."))
        if (stats.notes !in t.notes) {
            score -= 25
            tips += if (stats.notes < t.notes.first) "Add notes: aim for ${t.notes.first} to ${t.notes.last} (you had ${stats.notes})."
            else "Fewer notes: aim for ${t.notes.first} to ${t.notes.last} (you had ${stats.notes})."
        }
        if (stats.notes > 1 && stats.notesPerSecond !in t.rate) {
            score -= 25
            tips += if (stats.notesPerSecond < t.rate.start) "Pick up the pace: about ${"%.0f".format(t.rate.start)} to ${"%.0f".format(t.rate.endInclusive)} notes a second (you were at ${"%.1f".format(stats.notesPerSecond)})."
            else "Slow down: about ${"%.0f".format(t.rate.start)} to ${"%.0f".format(t.rate.endInclusive)} notes a second (you were at ${"%.1f".format(stats.notesPerSecond)})."
        }
        if (stats.avgNoteMs !in t.noteMs) {
            score -= 25
            tips += if (stats.avgNoteMs < t.noteMs.start) "Hold each note longer, about ${t.noteMs.start.roundToInt()} to ${t.noteMs.endInclusive.roundToInt()} ms (yours averaged ${stats.avgNoteMs.roundToInt()})."
            else "Cut each note shorter, about ${t.noteMs.start.roundToInt()} to ${t.noteMs.endInclusive.roundToInt()} ms (yours averaged ${stats.avgNoteMs.roundToInt()})."
        }
        when (t.trailsOff) {
            true -> if (stats.endToStartLoudness > 0.85) { score -= 15; tips += "Let it trail off: finish your last notes softer than your first." }
            false -> if (stats.endToStartLoudness < 0.6) { score -= 15; tips += "Keep the volume steady all the way through." }
            null -> {}
        }
        if (tips.isEmpty()) tips += "That's on the money. Practice it until it sounds the same every time."
        return CallScore(call, score.roundToInt().coerceIn(0, 100), stats, tips)
    }
}
