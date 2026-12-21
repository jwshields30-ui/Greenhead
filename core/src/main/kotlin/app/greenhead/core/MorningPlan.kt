package app.greenhead.core

import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.roundToInt

enum class IceRisk(val label: String) { UNLIKELY("Unlikely"), POSSIBLE("Possible"), LIKELY("Likely") }

data class IceOutlook(val risk: IceRisk, val lowF: Double, val hoursBelow28: Int, val reason: String)

/** Will small, still water skim over by morning? Calm, clear, very cold nights freeze ponds fastest. */
object IceWatch {
    fun overnight(forecast: Forecast, eveningOf: LocalDateTime): IceOutlook? {
        val start = eveningOf.toLocalDate().atTime(18, 0)
        val night = forecast.hours.filter { !it.time.isBefore(start) && !it.time.isAfter(start.plusHours(14)) }
        if (night.isEmpty()) return null
        val low = night.minOf { it.tempF }
        val cold = night.count { it.tempF <= 28 }
        val wind = night.map { it.windMph }.average()
        val clear = night.map { it.cloudPct }.average() < 40
        val risk = when {
            low <= 22 || (low <= 26 && cold >= 5 && wind < 10) -> IceRisk.LIKELY
            low <= 30 && cold >= 2 -> IceRisk.POSSIBLE
            low <= 28 -> IceRisk.POSSIBLE
            else -> IceRisk.UNLIKELY
        }
        val reason = when (risk) {
            IceRisk.LIKELY -> "Low of ${low.roundToInt()}° with $cold hours at 28° or colder" + (if (wind < 8) " and light wind" else "") + (if (clear) " under clear skies" else "") + ". Expect skim ice on ponds and small water. Bring an ice breaker or hunt moving or big water."
            IceRisk.POSSIBLE -> "Low near ${low.roundToInt()}°. Shallow, still edges may skim over."
            IceRisk.UNLIKELY -> "Low of ${low.roundToInt()}°. Open water expected."
        }
        return IceOutlook(risk, low, cold, reason)
    }
}

data class MorningPlan(
    val alarm: LocalDateTime,
    val leave: LocalDateTime,
    val arrive: LocalDateTime,
    val setupStart: LocalDateTime,
    val setupDone: LocalDateTime,
    val legalLight: LocalDateTime,
    val setupMinutes: Int,
)

/**
 * Works back from legal shooting light: be set up and settled before legal light, with time to
 * set the decoys you're carrying, walk in, drive, and get ready.
 */
object MorningPlanner {
    /** Rough setup time: 10 minutes for the blind and gear plus about 40 seconds per decoy. */
    fun setupMinutes(decoys: Int): Int = 10 + (decoys * 0.67).roundToInt()

    fun plan(
        legalLight: LocalDateTime,
        driveMinutes: Int,
        walkMinutes: Int,
        decoys: Int,
        readyMinutes: Int = 20,
        settledBeforeLightMinutes: Int = 15,
    ): MorningPlan {
        val setup = setupMinutes(decoys)
        val done = legalLight.minusMinutes(settledBeforeLightMinutes.toLong())
        val setupStart = done.minusMinutes(setup.toLong())
        val arrive = setupStart.minusMinutes(walkMinutes.toLong())
        val leave = arrive.minusMinutes(driveMinutes.toLong())
        val alarm = leave.minusMinutes(readyMinutes.toLong())
        return MorningPlan(alarm, leave, arrive, setupStart, done, legalLight, setup)
    }

    fun shareText(spotName: String, plan: MorningPlan, fmt: (LocalDateTime) -> String): String = buildString {
        appendLine("Hunt plan: $spotName, ${plan.legalLight.toLocalDate()}")
        appendLine("Alarm ${fmt(plan.alarm)}")
        appendLine("Leave ${fmt(plan.leave)}")
        appendLine("Park ${fmt(plan.arrive)}")
        appendLine("Setting decoys ${fmt(plan.setupStart)} (about ${plan.setupMinutes} min)")
        appendLine("Legal light ${fmt(plan.legalLight)}")
        append("Sent from Greenhead")
    }

    fun totalMinutes(plan: MorningPlan) = Duration.between(plan.alarm, plan.legalLight).toMinutes()
}
