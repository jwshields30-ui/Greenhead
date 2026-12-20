package app.greenhead.android.birdid

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** A freely licensed photo from Wikimedia Commons, with its author, license, and file page. */
data class ReferencePhoto(val imageUrl: String, val credit: String, val creditUrl: String)

/**
 * Loads reference photos for a species from the images used in its English Wikipedia article,
 * through the MediaWiki Action API. Those images are hosted on Wikimedia Commons under free
 * licenses, and the API returns the author and license for each one so the app can credit it.
 */
object ReferencePhotos {
    private val cache = mutableMapOf<String, List<ReferencePhoto>>()

    suspend fun forArticle(title: String, limit: Int = 6): List<ReferencePhoto> = withContext(Dispatchers.IO) {
        cache[title]?.let { return@withContext it }
        val url = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2" +
            "&generator=images&gimlimit=50&titles=" + URLEncoder.encode(title, "UTF-8") +
            "&prop=imageinfo&iiprop=url%7Cmime%7Cextmetadata&iiurlwidth=800" +
            "&iiextmetadatafilter=Artist%7CLicenseShortName"
        val photos = parse(get(url), limit)
        cache[title] = photos
        photos
    }

    internal fun parse(body: String, limit: Int): List<ReferencePhoto> {
        val pages = JSONObject(body).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val out = mutableListOf<ReferencePhoto>()
        for (i in 0 until pages.length()) {
            val page = pages.getJSONObject(i)
            val lower = page.optString("title").lowercase()
            // Skip range maps, diagrams, eggs, artwork, and other non-photo images.
            if (listOf("map", "range", "distribution", "egg", "stamp", "audubon", "illustration", "drawing", "skeleton", "icon", "logo").any { it in lower }) continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            if (info.optString("mime") != "image/jpeg") continue
            val thumb = info.optString("thumburl").ifBlank { info.optString("url") }
            if (thumb.isBlank()) continue
            val meta = info.optJSONObject("extmetadata")
            val artist = meta?.optJSONObject("Artist")?.optString("value")?.let(::stripHtml).orEmpty()
            val license = meta?.optJSONObject("LicenseShortName")?.optString("value")?.let(::stripHtml).orEmpty()
            val credit = listOf(artist.take(60), license).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Wikimedia Commons" }
            out += ReferencePhoto(thumb, credit, info.optString("descriptionurl"))
            if (out.size >= limit) break
        }
        return out
    }

    private fun stripHtml(s: String) = s.replace(Regex("<[^>]*>"), "").replace("&amp;", "&").replace(Regex("\\s+"), " ").trim()

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", "Greenhead-Android/0.2")
        try {
            if (conn.responseCode !in 200..299) error("Photos unavailable (${conn.responseCode})")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
