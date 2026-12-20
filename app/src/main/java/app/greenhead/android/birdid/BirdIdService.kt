package app.greenhead.android.birdid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import app.greenhead.core.SpeciesCatalog
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.BetaTextBlockParam
import com.anthropic.models.beta.messages.MessageCreateParams
import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonProperty
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

/** What Claude saw in the photo. Field descriptions double as instructions in the JSON schema. */
data class BirdIdResult @JsonCreator constructor(
    @param:JsonProperty("species") @get:JsonProperty("species")
    @get:JsonPropertyDescription("Best match. Exactly one name from the allowed species list, or 'Other' if it is a bird not on the list, or 'No bird' if no bird is visible.")
    val species: String,
    @param:JsonProperty("other_name") @get:JsonProperty("other_name")
    @get:JsonPropertyDescription("Common name when species is 'Other', otherwise an empty string.")
    val otherName: String,
    @param:JsonProperty("sex") @get:JsonProperty("sex")
    @get:JsonPropertyDescription("One of: Drake, Hen, Unknown. Use Unknown for geese and coots, and when plumage doesn't show it.")
    val sex: String,
    @param:JsonProperty("age") @get:JsonProperty("age")
    @get:JsonPropertyDescription("One of: Adult, Juvenile, Unknown.")
    val age: String,
    @param:JsonProperty("confidence") @get:JsonProperty("confidence")
    @get:JsonPropertyDescription("One of: High, Medium, Low.")
    val confidence: String,
    @param:JsonProperty("field_marks") @get:JsonProperty("field_marks")
    @get:JsonPropertyDescription("2 to 5 short field marks visible in this photo that support the ID, in plain hunter language.")
    val fieldMarks: List<String>,
    @param:JsonProperty("look_alikes") @get:JsonProperty("look_alikes")
    @get:JsonPropertyDescription("Species this could be confused with and how to tell them apart. Can be empty.")
    val lookAlikes: List<String>,
    @param:JsonProperty("band_visible") @get:JsonProperty("band_visible")
    @get:JsonPropertyDescription("True if a leg band is visible.")
    val bandVisible: Boolean,
    @param:JsonProperty("band_number") @get:JsonProperty("band_number")
    @get:JsonPropertyDescription("The band number exactly as printed if it is readable, otherwise an empty string. Never guess digits.")
    val bandNumber: String,
    @param:JsonProperty("notes") @get:JsonProperty("notes")
    @get:JsonPropertyDescription("One or two sentences of anything else useful, such as photo quality limits. Can be empty.")
    val notes: String,
)

class BirdIdException(message: String) : Exception(message)

/**
 * Sends a bird photo to Claude for identification. The person enters their own
 * Anthropic API key in the app, which is kept in the app's private storage.
 */
class BirdIdService(private val context: Context) {

    private val prefs = context.getSharedPreferences("bird_id", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    val hasKey get() = apiKey.isNotBlank()

    suspend fun identify(photo: Uri, hint: String = ""): BirdIdResult = withContext(Dispatchers.IO) {
        if (!hasKey) throw BirdIdException("Add your Anthropic API key first.")
        val jpeg = loadScaledJpeg(photo) ?: throw BirdIdException("Couldn't read that photo.")
        val client = AnthropicOkHttpClient.builder().apiKey(apiKey).build()
        try {
            val params = MessageCreateParams.builder()
                .model("claude-opus-5-5")
                .maxTokens(16000L)
                // Retry automatically on another model if a safety classifier declines a benign photo.
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .system(SYSTEM_PROMPT)
                .outputConfig(BirdIdResult::class.java)
                .addUserMessageOfContentBlockParams(
                    listOf(
                        BetaContentBlockParam.ofImage(
                            BetaImageBlockParam.builder()
                                .source(
                                    BetaBase64ImageSource.builder()
                                        .data(Base64.encodeToString(jpeg, Base64.NO_WRAP))
                                        .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                                        .build(),
                                )
                                .build(),
                        ),
                        BetaContentBlockParam.ofText(
                            BetaTextBlockParam.builder()
                                .text("Identify this bird." + if (hint.isNotBlank()) " Hunter's note: $hint" else "")
                                .build(),
                        ),
                    ),
                )
                .build()
            val response = client.beta().messages().create(params)
            if (response.stopReason().orElse(null) == BetaStopReason.REFUSAL) {
                throw BirdIdException("The photo couldn't be identified. Try a different photo.")
            }
            response.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() }
                ?: throw BirdIdException("No answer came back. Try again.")
        } catch (e: UnauthorizedException) {
            throw BirdIdException("That API key was rejected. Check it in settings.")
        } catch (e: AnthropicServiceException) {
            throw BirdIdException("The ID service had a problem (${e.statusCode()}). Try again in a minute.")
        } finally {
            client.close()
        }
    }

    /** Downscale so the long edge is at most 1568 px, which is the most detail the model uses. */
    private fun loadScaledJpeg(uri: Uri): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_EDGE) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val scale = MAX_EDGE.toFloat() / max(bitmap.width, bitmap.height)
        val sized = if (scale < 1f) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
        return ByteArrayOutputStream().use { out ->
            sized.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        }
    }

    companion object {
        private const val MAX_EDGE = 1568

        private val SYSTEM_PROMPT = """
            You identify North American waterfowl from photos taken by hunters: live birds on the water or in flight,
            birds in decoys, and harvested birds in the hand. Base the ID only on what is visible in the photo.
            Allowed species names: ${SpeciesCatalog.all.joinToString(", ") { it.name }}.
            Consider plumage stage: in early season many drakes are still in drab eclipse plumage and look like hens,
            so say so in the notes and lower your confidence when that is likely.
            If the photo is too blurry, distant, or dark to be sure, still give your best match with Low confidence
            and explain what would help. Only report a band number when every digit is clearly readable.
        """.trimIndent()
    }
}
