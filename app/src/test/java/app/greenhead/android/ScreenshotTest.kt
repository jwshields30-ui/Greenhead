package app.greenhead.android

import android.Manifest
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.greenhead.android.data.ScoutCount
import app.greenhead.android.data.Spot
import app.greenhead.android.data.WeatherCache
import app.greenhead.core.HuntingPressure
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.sin

/**
 * Drives the real app through each tab with seeded data and saves screenshots to
 * app/build/outputs/roborazzi. Run: ./gradlew :app:testDebugUnitTest
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val lat = 38.70
    private val lon = -90.40

    private fun syntheticForecast(): String {
        val zone = ZoneId.of("America/Chicago")
        val start = LocalDate.now(zone).minusDays(1).atStartOfDay()
        val n = 24 * 9
        val times = (0 until n).map { "\"${start.plusHours(it.toLong())}\"" }
        // A cold front arrives on day 3: temps drop, pressure jumps, wind swings NW.
        fun temp(i: Int) = (if (i < 24 * 3) 52.0 else 31.0) + 8 * sin((i % 24 - 9) / 24.0 * 2 * Math.PI)
        fun pressure(i: Int) = if (i < 24 * 3) 1012.0 - i * 0.12 else 1004.0 + (i - 72) * 0.15
        fun wind(i: Int) = if (i < 24 * 3) 5.0 + (i % 5) else 14.0 + (i % 4)
        fun dir(i: Int) = if (i < 24 * 3) 190.0 else 320.0
        fun cloud(i: Int) = if (i in 60..110) 90.0 else 15.0
        fun list(f: (Int) -> Double) = (0 until n).joinToString(",") { String.format(Locale.US, "%.2f", f(it)) }
        return """{"timezone":"America/Chicago","hourly":{"time":[${times.joinToString(",")}],
            "temperature_2m":[${list(::temp)}],"pressure_msl":[${list(::pressure)}],
            "wind_speed_10m":[${list(::wind)}],"wind_direction_10m":[${list(::dir)}],
            "precipitation":[${list { if (it in 70..74) 0.05 else 0.0 }}],"cloud_cover":[${list(::cloud)}]}}"""
    }

    /** Daily weather up the flyway: a cold blast with snow reaches the northern points in two days. */
    private fun syntheticFlyway(): String {
        val zone = ZoneId.of("America/Chicago")
        val days = (0 until 9).map { LocalDate.now(zone).minusDays(1).plusDays(it.toLong()) }
        val locs = app.greenhead.core.MigrationRadar.SAMPLE_MILES.map { miles ->
            val cold = miles / 900.0
            fun minF(d: Int) = if (d >= 3) 30 - 18 * cold else 40 - 6 * cold
            fun maxF(d: Int) = if (d >= 3) 40 - 20 * cold else 55 - 5 * cold
            fun snow(d: Int) = if (d == 3 && miles >= 400) 2.5 else if (d == 4 && miles >= 600) 0.6 else 0.0
            fun dir(d: Int) = if (d in 3..4) 330.0 else 200.0
            fun wind(d: Int) = if (d in 3..4) 20.0 else 8.0
            fun list(f: (Int) -> Double) = days.indices.joinToString(",") { String.format(Locale.US, "%.1f", f(it)) }
            """{"daily":{"time":[${days.joinToString(",") { "\"$it\"" }}],
              "temperature_2m_min":[${list(::minF)}],"temperature_2m_max":[${list(::maxF)}],
              "snowfall_sum":[${list(::snow)}],"wind_direction_10m_dominant":[${list(::dir)}],
              "wind_speed_10m_max":[${list(::wind)}]}}"""
        }
        return "[" + locs.joinToString(",") + "]"
    }

    private fun syntheticWater() = """{"elements":[
        {"type":"relation","id":1,"center":{"lat":38.95,"lon":-90.30},"tags":{"name":"Riverlands Migratory Bird Sanctuary","leisure":"nature_reserve","operator":"US Army Corps of Engineers"}},
        {"type":"relation","id":2,"center":{"lat":39.05,"lon":-90.55},"tags":{"name":"Two Rivers National Wildlife Refuge","boundary":"protected_area","operator":"US Fish and Wildlife Service"}},
        {"type":"way","id":3,"center":{"lat":38.70,"lon":-90.70},"tags":{"name":"Busch Memorial Conservation Area","boundary":"protected_area","operator":"Missouri Department of Conservation"}},
        {"type":"way","id":4,"center":{"lat":38.98,"lon":-90.14},"tags":{"name":"Swan Lake Marsh","natural":"wetland"}},
        {"type":"way","id":5,"center":{"lat":38.69,"lon":-90.47},"tags":{"name":"Creve Coeur Lake","natural":"water","water":"lake"}}
    ]}"""

    @Test
    fun walkThroughApp() {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Chicago"))
        val app = ApplicationProvider.getApplicationContext<GreenheadApp>()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        var slough = 0L
        runBlocking {
            slough = app.db.spots().insert(Spot(name = "North Slough Blind", lat = lat, lon = lon, facingDeg = 135.0, pressure = HuntingPressure.MEDIUM))
            app.db.spots().insert(Spot(name = "Corn Stubble Layout", lat = lat + 0.05, lon = lon + 0.05, facingDeg = 90.0))
            listOf(lat to lon, lat + 0.05 to lon + 0.05).forEach { (a, b) ->
                app.db.weather().put(WeatherCache(String.format(Locale.US, "%.2f,%.2f", a, b), syntheticForecast(), System.currentTimeMillis()))
                app.db.weather().put(WeatherCache(String.format(Locale.US, "water:%.2f,%.2f", a, b), syntheticWater(), System.currentTimeMillis()))
                app.db.weather().put(WeatherCache(String.format(Locale.US, "mig:%.2f,%.2f", a, b), syntheticFlyway(), System.currentTimeMillis()))
            }
        }
        runBlocking {
            val day = 24 * 60 * 60 * 1000L
            val now = System.currentTimeMillis()
            listOf(3 to 60, 2 to 140, 0 to 320).forEach { (ago, n) ->
                app.db.scouting().insert(ScoutCount(spotId = slough, count = n, notes = if (ago == 0) "Mostly mallards, working the east pool" else "", takenAt = now - ago * day))
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Right now", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Freeze line").fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().captureRoboImage("screens/1_forecast.png")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Morning planner"))
            compose.onRoot().captureRoboImage("screens/1b_ice_planner.png")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Legal light"))
            compose.onRoot().captureRoboImage("screens/1c_planner_times.png")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Morning"))
            compose.onAllNodesWithText("Morning").onFirst().performClick()
            compose.onRoot().captureRoboImage("screens/2_forecast_reasons.png")

            compose.onNodeWithText("Spots").performClick()
            compose.onAllNodesWithText("Show").onFirst().performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/3_spots.png")
            compose.onAllNodes(hasScrollAction()).onLast().performScrollToNode(hasText("Mostly mallards", substring = true))
            compose.onRoot().captureRoboImage("screens/3b_spot_counts.png")

            compose.onNodeWithText("Hunt").performClick()
            compose.onNodeWithText("Start hunt").performClick()
            compose.waitUntil(5_000) { compose.onAllNodes(hasText("Bag check")).fetchSemanticsNodes().isNotEmpty() }
            compose.onAllNodesWithText("+")[0].performClick()
            compose.onAllNodesWithText("+")[0].performClick()
            compose.onAllNodesWithText("+")[1].performClick()
            compose.onAllNodesWithText("+")[2].performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("1 of 6 bagged").fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().captureRoboImage("screens/4_hunt.png")

            // A focused text field's blinking cursor never lets Compose go idle, so drive the clock by hand here.
            compose.mainClock.autoAdvance = false
            compose.onNodeWithText("Log a bird").performClick()
            compose.mainClock.advanceTimeBy(1_000)
            compose.onRoot().captureRoboImage("screens/4b_log_bird.png")
            compose.onNodeWithText("Save").performClick()
            compose.mainClock.advanceTimeBy(1_000)
            compose.mainClock.autoAdvance = true
            compose.waitForIdle()
            compose.onNodeWithText("Mark the fall").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/5_mark_fall.png")
            compose.onNodeWithText("Done").performClick()

            compose.onNodeWithText("Game bag").performClick()
            compose.waitUntil(5_000) { compose.onAllNodesWithText("Mallard", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().captureRoboImage("screens/6_game_bag.png")

            compose.onNodeWithText("Tools").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/7_photo_id.png")
            compose.onNodeWithText("Species").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/8_species_list.png")
            compose.onNodeWithText("Gadwall").performClick()
            compose.waitUntil(15_000) { compose.onAllNodesWithText("Don't confuse with").fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().captureRoboImage("screens/8b_species_detail.png")
            compose.onNodeWithText("Spread").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/11_spread_studio.png")
            compose.onNodeWithText("Diver hook").performClick()
            compose.onNodeWithContentDescription("More Divers").performClick()
            compose.onNodeWithContentDescription("More Divers").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/11b_spread_diver.png")
            compose.onNodeWithText("Shot lab").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/12_shot_lab.png")
            compose.onNodeWithText("Calls").performClick()
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screens/13_call_coach.png")
            compose.onNodeWithText("Water").performClick()
            compose.onNodeWithText("Search").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Directions").fetchSemanticsNodes().isNotEmpty() }
            compose.onRoot().captureRoboImage("screens/14_find_water.png")
            compose.onNodeWithText("Regs").performClick()
            compose.onRoot().captureRoboImage("screens/10_regs.png")
        }
    }
}
