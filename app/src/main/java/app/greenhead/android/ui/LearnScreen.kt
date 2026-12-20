package app.greenhead.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private data class RegTopic(val title: String, val body: String, val linkText: String, val url: String)

private val topics = listOf(
    RegTopic(
        "HIP certification",
        "Every migratory bird hunter needs Harvest Information Program certification in each state they hunt. You usually get it when you buy your state license by answering a few questions about last season.",
        "About HIP (U.S. Fish & Wildlife Service)",
        "https://www.fws.gov/program/migratory-bird-harvest-surveys/what-we-do",
    ),
    RegTopic(
        "Federal Duck Stamp",
        "Hunters 16 and older need a current Federal Migratory Bird Hunting and Conservation Stamp, signed across the face. E-stamps are sold in many states.",
        "Buy or learn about the Duck Stamp",
        "https://www.fws.gov/service/buy-duck-stamp-or-e-stamp",
    ),
    RegTopic(
        "Nontoxic shot",
        "Lead shot is banned for all waterfowl hunting nationwide. Use approved nontoxic shot such as steel, bismuth, or tungsten, and don't carry lead shells in the field.",
        "Approved nontoxic shot types",
        "https://www.fws.gov/story/2022-04/nontoxic-shot-regulations-hunting-waterfowl-and-coots-us",
    ),
    RegTopic(
        "Shooting hours",
        "The federal framework allows shooting from one-half hour before sunrise to sunset. Some states and seasons are stricter, so confirm in your state's digest. Greenhead's legal-light times use the federal default.",
        "Federal migratory bird regulations",
        "https://www.fws.gov/law/migratory-bird-hunting-regulations",
    ),
    RegTopic(
        "Plugged guns and baiting",
        "Shotguns must hold no more than three shells total unless a special season allows otherwise. Hunting over bait or an area baited within the last 10 days is illegal.",
        "Baiting: a hunter's responsibilities",
        "https://www.fws.gov/initiative/hunting/hunters-responsibilities",
    ),
    RegTopic(
        "Report your bands",
        "Report every federal band you recover. It takes a minute and feeds the data that sets seasons and bag limits.",
        "reportband.gov",
        "https://www.reportband.gov",
    ),
    RegTopic(
        "Your state's rules",
        "Season dates, zones, daily bag and possession limits, and species restrictions are set by each state within the federal framework. Always check the current digest before you go.",
        "How seasons and limits are set",
        "https://www.fws.gov/story/how-hunting-seasons-and-limits-are-set-waterfowl",
    ),
)

private val tips = listOf(
    "Scout the evening before. Birds tend to return to where they fed last.",
    "Hide first, decoy second. Most flared birds saw a face or a shadow.",
    "Set the landing hole where birds want to finish: open water just in front of you, with the wind at your back.",
    "Call less on calm bluebird days and more when wind and weather have birds moving.",
    "Mark every fall the moment it drops, and don't take your eyes off it until it's down.",
    "Never shoot beyond a clean 40 yards. Crippled birds are lost birds.",
)

@Composable
fun LearnScreen() {
    val uri = LocalUriHandler.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Regulations basics", style = MaterialTheme.typography.headlineSmall)
        Text(
            "A plain-language summary with links to official sources. It's not legal advice, and your state's current regulations always win.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        topics.forEach { t ->
            SectionCard {
                SectionTitle(t.title)
                Text(t.body, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { uri.openUri(t.url) }) { Text(t.linkText) }
            }
        }
        Text("New hunter tips", style = MaterialTheme.typography.headlineSmall)
        SectionCard { tips.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) } }
    }
}
