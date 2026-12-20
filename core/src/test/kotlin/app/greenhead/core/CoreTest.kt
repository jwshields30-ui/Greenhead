package app.greenhead.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeoTest {
    @Test fun destinationAndBackAgree() {
        val start = LatLon(38.0, -90.0)
        val end = Geo.destination(start, 45.0, 100.0)
        assertTrue(abs(Geo.distanceMeters(start, end) - 100.0) < 0.5)
        assertTrue(abs(Geo.bearingDegrees(start, end) - 45.0) < 0.5)
    }

    @Test fun compassPoints() {
        assertEquals("N", Geo.compassPoint(359.0))
        assertEquals("NW", Geo.compassPoint(315.0))
        assertEquals("S", Geo.compassPoint(180.0))
        assertEquals(-20.0, Geo.signedDelta(10.0, 350.0))
    }
}

class SunTest {
    @Test fun stLouisWinterSolstice() {
        // NOAA: St. Louis on 2026-12-21, sunrise about 7:15 and sunset about 16:45 CST.
        val zone = ZoneId.of("America/Chicago")
        val sun = SunCalculator.compute(LocalDate.of(2026, 12, 21), LatLon(38.627, -90.199), zone)!!
        assertEquals(7, sun.sunrise.hour)
        assertTrue(sun.sunrise.minute in 10..20, "sunrise ${sun.sunrise}")
        assertEquals(16, sun.sunset.hour)
        assertTrue(sun.sunset.minute in 40..50, "sunset ${sun.sunset}")
        assertEquals(sun.sunrise.minusMinutes(30), sun.legalStart)
    }
}

class SpreadTest {
    @Test fun windAtBackIsGreat() {
        // NW wind (from 315) blows toward SE (135). Facing SE puts it at your back.
        val a = SpreadAdvisor.advise(blindFacingDeg = 135.0, windFromDeg = 315.0, windMph = 12.0)
        assertEquals(WindFit.GREAT, a.fit)
        assertEquals(135.0, a.holeBearingDeg)
    }

    @Test fun windInFaceIsPoor() {
        val a = SpreadAdvisor.advise(blindFacingDeg = 315.0, windFromDeg = 315.0, windMph = 12.0)
        assertEquals(WindFit.POOR, a.fit)
    }

    @Test fun crosswind() {
        val a = SpreadAdvisor.advise(blindFacingDeg = 90.0, windFromDeg = 0.0, windMph = 12.0)
        assertEquals(WindFit.CROSSWIND, a.fit)
        assertEquals(135.0, a.holeBearingDeg)
    }
}

class ScoreTest {
    private val zone = ZoneId.of("America/Chicago")
    private val loc = LatLon(38.6, -90.2)

    private fun forecast(day1Temp: Double, day2Temp: Double, wind: Double, windDir: Double, cloud: Double): Forecast {
        val start = LocalDateTime.of(2026, 12, 19, 0, 0)
        val hours = (0 until 72).map { i ->
            val t = start.plusHours(i.toLong())
            HourlyWeather(
                time = t,
                tempF = if (i < 24) day1Temp else day2Temp,
                pressureHpa = if (i < 24) 1010.0 - i * 0.3 else 1003.0 + (i - 24) * 0.5,
                windMph = wind,
                windFromDeg = windDir,
                precipIn = 0.0,
                cloudPct = cloud,
            )
        }
        return Forecast(zone, hours)
    }

    @Test fun coldFrontScoresHigh() {
        val f = forecast(day1Temp = 50.0, day2Temp = 30.0, wind = 15.0, windDir = 330.0, cloud = 90.0)
        val s = HuntScorer.scoreSession(f, loc, LocalDate.of(2026, 12, 20), Session.MORNING, Quarry.DUCKS, HuntingPressure.MEDIUM)!!
        assertTrue(s.score >= 9, "score ${s.score} ${s.factors}")
        assertTrue(s.factors.first().text.startsWith("Cold front"))
    }

    @Test fun bluebirdCalmScoresLow() {
        val f = forecast(day1Temp = 40.0, day2Temp = 55.0, wind = 2.0, windDir = 180.0, cloud = 0.0)
        val s = HuntScorer.scoreSession(f, loc, LocalDate.of(2026, 12, 20), Session.MORNING, Quarry.DUCKS, HuntingPressure.HIGH)!!
        assertTrue(s.score <= 2, "score ${s.score} ${s.factors}")
    }

    @Test fun weekHasTwoSessionsPerDay() {
        val f = forecast(40.0, 40.0, 10.0, 0.0, 50.0)
        val week = HuntScorer.scoreWeek(f, loc, Quarry.GEESE, HuntingPressure.LOW, today = LocalDate.of(2026, 12, 20), days = 2)
        assertEquals(4, week.size)
    }
}

class ParseTest {
    @Test fun parsesOpenMeteo() {
        val body = """
            {"latitude":38.6,"longitude":-90.2,"timezone":"America/Chicago",
             "hourly":{"time":["2026-12-20T00:00","2026-12-20T01:00"],
               "temperature_2m":[31.2,30.5],"pressure_msl":[1021.3,1021.9],
               "wind_speed_10m":[11.0,null],"wind_direction_10m":[320,325],
               "precipitation":[0.0,0.01],"cloud_cover":[100,95]}}
        """.trimIndent()
        val f = OpenMeteo.parse(body)
        assertEquals(ZoneId.of("America/Chicago"), f.zone)
        assertEquals(2, f.hours.size)
        assertEquals(0.0, f.hours[1].windMph)
    }

    @Test fun seasonLabel() {
        assertEquals("2026-27", SpeciesCatalog.seasonLabel(LocalDate.of(2027, 1, 15)))
        assertEquals("2026-27", SpeciesCatalog.seasonLabel(LocalDate.of(2026, 11, 1)))
        assertEquals("2008-09", SpeciesCatalog.seasonLabel(LocalDate.of(2008, 10, 1)))
    }
}

class GuideTest {
    @Test fun everySpeciesHasAGuide() {
        val missing = SpeciesCatalog.all.map { it.name }.filter { SpeciesGuides.forName(it) == null }
        assertTrue(missing.isEmpty(), "missing guides: $missing")
        assertEquals(SpeciesCatalog.all.size, SpeciesGuides.all.size)
    }
}
