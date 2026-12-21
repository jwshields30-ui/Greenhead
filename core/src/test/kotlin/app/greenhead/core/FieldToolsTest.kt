package app.greenhead.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MigrationTest {
    private val home = LatLon(38.6, -90.2)

    private fun point(miles: Int, today: LocalDate, cold: Boolean) = NorthPoint(
        miles, LatLon(0.0, 0.0),
        listOf(
            NorthDay(today.minusDays(1), 30.0, 50.0, 0.0, 180.0, 8.0),
            NorthDay(today, if (cold) 12.0 else 35.0, if (cold) 24.0 else 52.0, if (cold) 2.0 else 0.0, 330.0, if (cold) 22.0 else 6.0),
        ),
    )

    @Test fun samplePointsRunNorth() {
        val pts = MigrationRadar.samplePoints(home)
        assertEquals(8, pts.size)
        assertTrue(pts.zipWithNext().all { (a, b) -> b.second.lat > a.second.lat })
        val far = Geo.distanceMeters(home, pts.last().second) / 1609.344
        assertTrue(abs(far - 900) < 2, "far=$far")
    }

    @Test fun bigFreezeIsABigPush() {
        val today = LocalDate.of(2026, 12, 21)
        val pts = MigrationRadar.SAMPLE_MILES.map { point(it, today, cold = it >= 300) }
        val day = MigrationRadar.scoreDay(pts, today)!!
        assertTrue(day.score >= 8, "score ${day.score} ${day.reasons}")
        assertEquals(300, day.freezeLineMiles)
        assertEquals(300, day.snowLineMiles)
    }

    @Test fun quietWeatherIsQuiet() {
        val today = LocalDate.of(2026, 12, 21)
        val pts = MigrationRadar.SAMPLE_MILES.map { point(it, today, cold = false) }
        val day = MigrationRadar.scoreDay(pts, today)!!
        assertTrue(day.score <= 1, "score ${day.score}")
        assertEquals(null, day.freezeLineMiles)
    }

    @Test fun parsesMultiLocation() {
        val one = """{"daily":{"time":["2026-12-21"],"temperature_2m_min":[10.0],"temperature_2m_max":[20.0],"snowfall_sum":[1.5],"wind_direction_10m_dominant":[340],"wind_speed_10m_max":[25.0]}}"""
        val pts = MigrationRadar.samplePoints(home).take(2)
        val parsed = MigrationRadar.parse("[$one,$one]", pts)
        assertEquals(2, parsed.size)
        assertEquals(1.5, parsed[1].days[0].snowIn)
    }
}

class PlannerTest {
    @Test fun worksBackFromLegalLight() {
        val light = LocalDateTime.of(2026, 12, 21, 6, 45)
        val p = MorningPlanner.plan(light, driveMinutes = 40, walkMinutes = 15, decoys = 30)
        assertEquals(30, p.setupMinutes)
        assertEquals(LocalDateTime.of(2026, 12, 21, 6, 30), p.setupDone)
        assertEquals(LocalDateTime.of(2026, 12, 21, 6, 0), p.setupStart)
        assertEquals(LocalDateTime.of(2026, 12, 21, 5, 45), p.arrive)
        assertEquals(LocalDateTime.of(2026, 12, 21, 5, 5), p.leave)
        assertEquals(LocalDateTime.of(2026, 12, 21, 4, 45), p.alarm)
    }

    @Test fun iceWatch() {
        val zone = ZoneId.of("America/Chicago")
        val start = LocalDateTime.of(2026, 12, 21, 0, 0)
        fun f(temp: Double) = Forecast(zone, (0 until 48).map { HourlyWeather(start.plusHours(it.toLong()), temp, 1015.0, 3.0, 0.0, 0.0, 10.0) })
        assertEquals(IceRisk.LIKELY, IceWatch.overnight(f(18.0), start)!!.risk)
        assertEquals(IceRisk.UNLIKELY, IceWatch.overnight(f(40.0), start)!!.risk)
    }
}

class ShotLabTest {
    @Test fun steelTwoAtFortyYards() {
        val r = ShotLab.calculate(40.0, 45.0, ShotType.STEEL, ShotLab.sizes.first { it.label == "2" }, 1450.0)
        assertTrue(r.timeOfFlightSec in 0.10..0.16, "t=${r.timeOfFlightSec}")
        assertTrue(r.leadFeet in 6.5..10.5, "lead=${r.leadFeet}")
        assertTrue(r.remainingFps in 600.0..900.0, "v=${r.remainingFps}")
    }

    @Test fun tssKeepsMoreEnergyThanSteel() {
        val size = ShotLab.sizes.first { it.label == "4" }
        val steel = ShotLab.calculate(40.0, 45.0, ShotType.STEEL, size, 1400.0)
        val tss = ShotLab.calculate(40.0, 45.0, ShotType.TSS, size, 1400.0)
        assertTrue(tss.pelletEnergyFtLb > steel.pelletEnergyFtLb * 2)
    }
}

class SpreadTest2 {
    @Test fun everyPatternPlacesEveryDecoy() {
        val counts = mapOf(DecoyKind.MALLARD to 18, DecoyKind.DABBLER to 6, DecoyKind.DIVER to 0, DecoyKind.GOOSE to 0)
        SpreadPattern.entries.forEach { p ->
            val layout = SpreadStudio.build(p, counts)
            assertEquals(24, layout.decoys.size, p.name)
            assertEquals(18, layout.decoys.count { it.kind == DecoyKind.MALLARD })
            // The landing hole stays open.
            val inHole = layout.decoys.count { Math_hypot(it.x - layout.holeX, it.y - layout.holeY) < layout.holeRadius * 0.6 }
            assertEquals(0, inHole, "${p.name} has decoys in the hole")
        }
    }

    private fun Math_hypot(a: Double, b: Double) = kotlin.math.hypot(a, b)

    @Test fun suggestions() {
        assertEquals(SpreadPattern.FIELD_KILL_HOLE, SpreadStudio.suggest(mapOf(DecoyKind.GOOSE to 48)))
        assertEquals(SpreadPattern.DIVER_HOOK, SpreadStudio.suggest(mapOf(DecoyKind.DIVER to 30, DecoyKind.MALLARD to 6)))
    }
}

class CallCoachTest {
    private val rate = 16_000

    /** Synthetic call: [notes] tone bursts of [noteMs] at [perSecond], optionally fading. */
    private fun synth(notes: Int, noteMs: Int, perSecond: Double, fade: Boolean): FloatArray {
        val period = (rate / perSecond).toInt()
        val noteLen = rate * noteMs / 1000
        val out = FloatArray(period * notes + rate / 2)
        for (n in 0 until notes) {
            val amp = if (fade) 0.9f * (1f - 0.6f * n / notes) else 0.8f
            for (i in 0 until noteLen) out[n * period + i] = amp * sin(2 * PI * 600 * i / rate).toFloat()
        }
        return out
    }

    @Test fun goodGreetingScoresHigh() {
        val stats = CallCoach.analyze(synth(6, 150, 4.5, fade = true), rate)
        assertEquals(6, stats.notes)
        val s = CallCoach.score(DuckCall.GREETING, stats)
        assertTrue(s.score >= 90, "score ${s.score} ${s.tips} $stats")
    }

    @Test fun slowChuckleGetsTips() {
        val stats = CallCoach.analyze(synth(8, 200, 2.0, fade = false), rate)
        val s = CallCoach.score(DuckCall.FEED_CHUCKLE, stats)
        assertTrue(s.score <= 50, "score ${s.score}")
        assertNotNull(s.tips.firstOrNull { "pace" in it })
    }
}

class WaterFinderTest {
    private val home = LatLon(38.6, -90.2)

    @Test fun parsesClassifiesAndDedupes() {
        val body = """{"elements":[
          {"type":"relation","id":1,"center":{"lat":38.9,"lon":-90.1},"tags":{"name":"Two Rivers National Wildlife Refuge","boundary":"protected_area"}},
          {"type":"way","id":2,"center":{"lat":38.91,"lon":-90.11},"tags":{"name":"Two Rivers National Wildlife Refuge","leisure":"nature_reserve"}},
          {"type":"way","id":3,"center":{"lat":38.7,"lon":-90.6},"tags":{"name":"Busch Memorial Conservation Area","boundary":"protected_area"}},
          {"type":"way","id":4,"center":{"lat":38.62,"lon":-90.25},"tags":{"name":"Forest Park","boundary":"protected_area"}},
          {"type":"way","id":5,"center":{"lat":38.65,"lon":-90.3},"tags":{"name":"Creve Coeur Lake","natural":"water","water":"lake"}},
          {"type":"way","id":6,"center":{"lat":45.0,"lon":-90.3},"tags":{"name":"Far Lake","natural":"water","water":"lake"}}
        ]}"""
        val places = WaterFinder.parse(body, home)
        // Wildlife places first by distance, then lakes; the city park and the far lake are dropped.
        assertEquals(listOf("Two Rivers National Wildlife Refuge", "Busch Memorial Conservation Area", "Creve Coeur Lake"), places.map { it.name })
        assertEquals(3, places.size)
        assertEquals(WaterKind.REFUGE, places.first { it.name.startsWith("Two Rivers") }.kind)
        assertEquals(WaterKind.LAKE, places.last().kind)
        assertTrue(WaterFinder.query(home).contains("around:72420,38.60000,-90.20000"))
    }

    @Test fun trend() {
        assertEquals(CountTrend.FIRST, ScoutTrend.trend(listOf(40)))
        assertEquals(CountTrend.UP, ScoutTrend.trend(listOf(200, 120)))
        assertEquals(CountTrend.DOWN, ScoutTrend.trend(listOf(50, 120)))
        assertEquals(CountTrend.STEADY, ScoutTrend.trend(listOf(110, 120)))
    }
}
