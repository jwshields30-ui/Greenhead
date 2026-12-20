package app.greenhead.android.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.birdid.ReferencePhoto
import app.greenhead.android.birdid.ReferencePhotos
import app.greenhead.core.SpeciesCatalog
import app.greenhead.core.SpeciesGroup
import app.greenhead.core.SpeciesGuide
import app.greenhead.core.SpeciesGuides
import coil3.compose.AsyncImage

private val groupLabels = linkedMapOf(
    SpeciesGroup.DABBLER to "Dabblers",
    SpeciesGroup.DIVER to "Divers",
    SpeciesGroup.SEA_DUCK to "Sea ducks",
    SpeciesGroup.GOOSE to "Geese",
    SpeciesGroup.OTHER to "Other",
)

@Composable
fun SpeciesGuideScreen(vm: AppViewModel) {
    val open by vm.guideSpecies.collectAsStateWithLifecycle()
    val guide = open?.let { SpeciesGuides.forName(it) }
    if (guide != null) {
        SpeciesDetail(guide, onBack = { vm.openGuide(null) })
        return
    }
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<SpeciesGroup?>(null) }
    val list = SpeciesCatalog.all.filter { s ->
        (group == null || s.group == group) && (query.isBlank() || s.name.contains(query.trim(), ignoreCase = true))
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            OutlinedTextField(
                query, { query = it },
                label = { Text("Search species") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("All") }) }
                items(groupLabels.entries.toList()) { (g, label) ->
                    FilterChip(selected = group == g, onClick = { group = if (group == g) null else g }, label = { Text(label) })
                }
            }
        }
        items(list, key = { it.name }) { s ->
            val g = SpeciesGuides.forName(s.name)
            SectionCard(Modifier.clickable { vm.openGuide(s.name) }) {
                Text(s.name, style = MaterialTheme.typography.titleMedium)
                if (g != null) {
                    Text(g.drake, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                }
            }
        }
        item { Box(Modifier.height(24.dp)) }
    }
}

@Composable
fun SpeciesDetail(guide: SpeciesGuide, onBack: () -> Unit) {
    val uri = LocalUriHandler.current
    var photos by remember(guide.name) { mutableStateOf<List<ReferencePhoto>?>(null) }
    var failed by remember(guide.name) { mutableStateOf(false) }
    LaunchedEffect(guide.name) {
        runCatching { ReferencePhotos.forArticle(guide.wikiTitle) }
            .onSuccess { photos = it }
            .onFailure { failed = true }
    }
    val group = SpeciesCatalog.all.firstOrNull { it.name == guide.name }?.group
    val sexesAlike = group == SpeciesGroup.GOOSE || group == SpeciesGroup.OTHER

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(guide.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("All species") }
        }
        when {
            photos == null && !failed -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            failed || photos.isNullOrEmpty() -> Text(
                "Reference photos need a connection. The ID notes below work offline.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(photos!!) { p ->
                        Column(Modifier.width(260.dp)) {
                            AsyncImage(
                                model = p.imageUrl,
                                contentDescription = guide.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(12.dp)),
                            )
                            Text(
                                p.credit,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                modifier = Modifier.clickable(enabled = p.creditUrl.isNotBlank()) { uri.openUri(p.creditUrl) }.padding(vertical = 4.dp),
                            )
                        }
                    }
                }
                Text(
                    "Photos from Wikimedia Commons under free licenses. Tap a credit for the full license.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SectionCard {
            GuideField("Size", guide.size)
            GuideField(if (sexesAlike) "Adult" else "Drake", guide.drake)
            if (!sexesAlike) GuideField("Hen", guide.hen)
            GuideField("In flight", guide.inFlight)
            GuideField("Voice", guide.voice)
            GuideField("Where you'll find it", guide.habitat)
            GuideField("Don't confuse with", guide.lookAlikes)
        }
        Box(Modifier.height(16.dp))
    }
}

@Composable
private fun GuideField(label: String, text: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
