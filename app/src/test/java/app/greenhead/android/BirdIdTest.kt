package app.greenhead.android

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.greenhead.android.birdid.BirdIdResult
import app.greenhead.android.birdid.ReferencePhotos
import app.greenhead.android.ui.GreenheadTheme
import app.greenhead.android.ui.ResultCard
import com.anthropic.core.jsonMapper
import com.anthropic.models.beta.messages.MessageCreateParams
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class BirdIdTest {
    @get:Rule val compose = createComposeRule()

    private val sample = """
        {"species":"Gadwall","other_name":"","sex":"Drake","age":"Adult","confidence":"High",
         "field_marks":["Gray body with a black rear end","White speculum visible on the folded wing","Dark bill"],
         "look_alikes":["Hen mallard: orange bill with a dark saddle and a blue speculum"],
         "band_visible":true,"band_number":"1907-45612","notes":"Clear photo of a bird in the hand."}
    """.trimIndent()

    @Test fun resultParsesFromStructuredOutput() {
        val r = jsonMapper().readValue(sample, BirdIdResult::class.java)
        assertEquals("Gadwall", r.species)
        assertEquals(3, r.fieldMarks.size)
        assertTrue(r.bandVisible)
    }

    @Test fun requestBuildsWithSchema() {
        // Building derives and locally validates the JSON schema from BirdIdResult.
        val params = MessageCreateParams.builder()
            .model("claude-opus-5-5")
            .maxTokens(1000L)
            .outputConfig(BirdIdResult::class.java)
            .addUserMessage("test")
            .build()
        val json = jsonMapper().writeValueAsString(params.rawParams._body())
        assertTrue(json, json.contains("band_number"))
    }

    @Test fun parsesWikimediaImageInfo() {
        val body = """
            {"batchcomplete":true,"query":{"pages":[
              {"ns":6,"title":"File:Anas strepera range map.png","imageinfo":[{"mime":"image/png","thumburl":"https://x/map.png","descriptionurl":"https://c/map"}]},
              {"ns":6,"title":"File:Gadwall drake.jpg","imageinfo":[{"mime":"image/jpeg","url":"https://upload/full.jpg","thumburl":"https://upload/800px.jpg","descriptionurl":"https://commons.wikimedia.org/wiki/File:Gadwall_drake.jpg",
                "extmetadata":{"Artist":{"value":"<a href=\"x\">Jane Birder</a>"},"LicenseShortName":{"value":"CC BY-SA 4.0"}}}]},
              {"ns":6,"title":"File:Gadwall eggs.jpg","imageinfo":[{"mime":"image/jpeg","thumburl":"https://x/eggs.jpg"}]}
            ]}}
        """.trimIndent()
        val photos = ReferencePhotos.parse(body, 6)
        assertEquals(1, photos.size)
        assertEquals("https://upload/800px.jpg", photos[0].imageUrl)
        assertEquals("Jane Birder · CC BY-SA 4.0", photos[0].credit)
    }

    @Test fun resultCardScreenshot() {
        val r = jsonMapper().readValue(sample, BirdIdResult::class.java)
        compose.setContent {
            GreenheadTheme {
                androidx.compose.material3.Surface {
                    Column(Modifier.padding(16.dp)) { ResultCard(r, onGuide = {}, onLog = {}) }
                }
            }
        }
        compose.onRoot().captureRoboImage("screens/9_id_result.png")
    }
}
