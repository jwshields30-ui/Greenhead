package app.greenhead.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

enum class WaterKind(val label: String, val rank: Int) {
    REFUGE("Wildlife refuge", 0),
    WMA("Wildlife area", 1),
    RESERVE("Nature reserve", 2),
    WETLAND("Marsh or wetland", 3),
    LAKE("Lake or reservoir", 4),
}

data class WaterPlace(
    val id: String,
    val name: String,
    val kind: WaterKind,
    val location: LatLon,
    val miles: Double,
    val bearingDeg: Double,
    val operator: String?,
    val website: String?,
)

/**
 * Finds refuges, wildlife areas, marshes, and lakes near a point using OpenStreetMap data from
 * the Overpass API. Public access and hunting rules vary: always check before you go.
 */
object WaterFinder {
    const val ENDPOINT = "https://overpass-api.de/api/interpreter"
    const val DEFAULT_MILES = 45

    private val wildlifeWords = Regex(
        "wildlife|refuge|\\bwma\\b|waterfowl|game land|hunting|conservation area|management area|" +
            "\\bwpa\\b|production area|marsh|slough|wetland|bottoms|state game",
        RegexOption.IGNORE_CASE,
    )

    fun query(center: LatLon, miles: Int = DEFAULT_MILES): String {
        val r = (miles * 1609.344).toInt()
        val a = String.format(Locale.US, "around:%d,%.5f,%.5f", r, center.lat, center.lon)
        return """
            [out:json][timeout:40];
            (
              nwr["leisure"="nature_reserve"]["name"]($a);
              nwr["boundary"="protected_area"]["name"]($a);
              nwr["natural"="wetland"]["name"]($a);
              nwr["natural"="water"]["water"~"^(lake|reservoir|oxbow|lagoon)$"]["name"]($a);
              nwr["landuse"="reservoir"]["name"]($a);
            );
            out center tags 400;
        """.trimIndent()
    }

    @Serializable private data class Center(val lat: Double, val lon: Double)
    @Serializable private data class Element(
        val type: String,
        val id: Long,
        val lat: Double? = null,
        val lon: Double? = null,
        val center: Center? = null,
        val tags: Map<String, String> = emptyMap(),
    )
    @Serializable private data class Response(val elements: List<Element> = emptyList())

    private val json = Json { ignoreUnknownKeys = true }

    fun classify(tags: Map<String, String>): WaterKind? {
        val name = tags["name"] ?: return null
        val wild = wildlifeWords.containsMatchIn(name) || wildlifeWords.containsMatchIn(tags["operator"].orEmpty())
        return when {
            name.contains("refuge", ignoreCase = true) -> WaterKind.REFUGE
            (tags["boundary"] == "protected_area" || tags["leisure"] == "nature_reserve") && wild -> WaterKind.WMA
            tags["leisure"] == "nature_reserve" -> WaterKind.RESERVE
            tags["natural"] == "wetland" -> WaterKind.WETLAND
            tags["natural"] == "water" || tags["landuse"] == "reservoir" -> WaterKind.LAKE
            else -> null // City parks, historic sites, and other protected areas without water value.
        }
    }

    fun parse(body: String, from: LatLon, maxMiles: Int = DEFAULT_MILES): List<WaterPlace> {
        val all = json.decodeFromString<Response>(body).elements.mapNotNull { e ->
            val kind = classify(e.tags) ?: return@mapNotNull null
            val lat = e.lat ?: e.center?.lat ?: return@mapNotNull null
            val lon = e.lon ?: e.center?.lon ?: return@mapNotNull null
            val loc = LatLon(lat, lon)
            val miles = Geo.distanceMeters(from, loc) / 1609.344
            if (miles > maxMiles + 1) return@mapNotNull null
            WaterPlace(
                id = "${e.type}/${e.id}",
                name = e.tags.getValue("name"),
                kind = kind,
                location = loc,
                miles = miles,
                bearingDeg = Geo.bearingDegrees(from, loc),
                operator = e.tags["operator"],
                website = e.tags["website"] ?: e.tags["contact:website"],
            )
        }
        // The same refuge often shows up as a reserve, a protected area, and several pools. Keep the best one per name.
        return all
            .groupBy { it.name.lowercase().trim() }
            .map { (_, same) -> same.minWith(compareBy<WaterPlace> { it.kind.rank }.thenBy { it.miles }) }
            .sortedWith(compareBy<WaterPlace> { it.kind.rank > WaterKind.WETLAND.rank }.thenBy { it.miles })
    }
}

/** Direction of a bird count compared with the one before it. */
enum class CountTrend(val label: String) { UP("Up"), DOWN("Down"), STEADY("Steady"), FIRST("First count") }

object ScoutTrend {
    /** Counts are newest first. A change of 20% or more counts as a real move. */
    fun trend(countsNewestFirst: List<Int>): CountTrend {
        if (countsNewestFirst.size < 2) return CountTrend.FIRST
        val (now, before) = countsNewestFirst
        if (before == 0) return if (now > 0) CountTrend.UP else CountTrend.STEADY
        val change = (now - before).toDouble() / before
        return when {
            change >= 0.2 -> CountTrend.UP
            change <= -0.2 -> CountTrend.DOWN
            else -> CountTrend.STEADY
        }
    }
}
