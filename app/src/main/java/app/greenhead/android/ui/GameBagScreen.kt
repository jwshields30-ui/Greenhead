package app.greenhead.android.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.data.Harvest
import app.greenhead.android.data.Sex
import app.greenhead.core.SpeciesCatalog
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun Harvest.date(): LocalDate = Instant.ofEpochMilli(takenAt).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
fun GameBagScreen(vm: AppViewModel) {
    val harvests by vm.harvests.collectAsStateWithLifecycle()
    val active by vm.activeHunt.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val uri = LocalUriHandler.current

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Log bird") })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf("By season", "Life list", "Bands").forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) })
                }
            }
            if (harvests.isEmpty()) {
                Text(
                    "Nothing logged yet. Tap Log bird after a hunt, or during one from the Hunt tab.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { Row(Modifier.padding(top = 4.dp)) {} }
                when (tab) {
                    0 -> harvests.groupBy { SpeciesCatalog.seasonLabel(it.date()) }.forEach { (season, list) ->
                        item(key = "s$season") {
                            SectionCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SectionTitle("$season season · ${list.size} ${if (list.size == 1) "bird" else "birds"}")
                                    Row(Modifier.weight(1f)) {}
                                    TextButton(onClick = { share(context, seasonCard(season, list)) }) { Text("Share") }
                                }
                                list.groupingBy { it.species }.eachCount().entries.sortedByDescending { it.value }.forEach { (sp, n) ->
                                    Text("$sp × $n", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                        items(list, key = { it.id }) { h -> HarvestRow(h, onDelete = { vm.deleteHarvest(h.id) }) }
                    }
                    1 -> {
                        val life = harvests.groupBy { it.species }.entries.sortedBy { e -> e.value.minOf { it.takenAt } }
                        item {
                            SectionCard {
                                SectionTitle("${life.size} of ${SpeciesCatalog.all.size} species")
                                life.forEach { (sp, list) ->
                                    val first = list.minBy { it.takenAt }
                                    Text("$sp · ${list.size} total · first ${first.date().format(DateTimeFormatter.ofPattern("MMM d, yyyy"))}")
                                }
                            }
                        }
                        item {
                            SectionCard {
                                SectionTitle("Still to get")
                                Text(
                                    SpeciesCatalog.all.map { it.name }.filter { n -> life.none { it.key == n } }.joinToString(", "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    else -> {
                        val bands = harvests.filter { it.bandNumber.isNotBlank() }
                        item {
                            SectionCard {
                                SectionTitle("Band wall · ${bands.size}")
                                Text("Report every band to the USGS Bird Banding Lab. You'll get a certificate showing where and when your bird was banded.")
                                TextButton(onClick = { uri.openUri("https://www.reportband.gov") }) { Text("Report a band at reportband.gov") }
                            }
                        }
                        items(bands, key = { it.id }) { h ->
                            SectionCard {
                                Text(h.bandNumber, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${h.species} · ${h.sex.label} · ${h.date()} · ${h.spotName}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                item { Row(Modifier.padding(bottom = 88.dp)) {} }
            }
        }
    }

    if (adding) {
        LogBirdDialog(
            spotName = active?.spotName ?: "",
            huntId = active?.id,
            countAsBaggedDefault = active != null,
            onDismiss = { adding = false },
            onSave = { h, count -> vm.logHarvest(h, count); adding = false },
        )
    }
}

@Composable
private fun HarvestRow(h: Harvest, onDelete: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(h.species + if (h.bandNumber.isNotBlank()) " · banded" else "")
            Text(
                "${h.date().format(DateTimeFormatter.ofPattern("EEE, MMM d"))} · ${h.sex.label}" + if (h.spotName.isNotBlank()) " · ${h.spotName}" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = { confirm = true }) { Text("Delete") }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete this bird?") },
            confirmButton = { TextButton(onClick = { onDelete(); confirm = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun LogBirdDialog(
    spotName: String,
    huntId: Long?,
    countAsBaggedDefault: Boolean,
    onDismiss: () -> Unit,
    onSave: (Harvest, Boolean) -> Unit,
    initialSpecies: String? = null,
    initialSex: Sex = Sex.DRAKE,
    initialBand: String = "",
) {
    var species by remember { mutableStateOf(initialSpecies ?: SpeciesCatalog.all.first().name) }
    var sex by remember { mutableStateOf(initialSex) }
    var band by remember { mutableStateOf(initialBand) }
    var where by remember { mutableStateOf(spotName) }
    var notes by remember { mutableStateOf("") }
    var countIt by remember { mutableStateOf(countAsBaggedDefault) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log a bird") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Species", SpeciesCatalog.all.map { it.name }, species, { it }, { species = it })
                Picker("Sex", Sex.entries, sex, { it.label }, { sex = it })
                OutlinedTextField(band, { band = it }, label = { Text("Band number (if banded)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(where, { where = it }, label = { Text("Where") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                if (huntId != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(countIt, { countIt = it })
                        Text("Add to today's bagged count")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    Harvest(
                        huntId = huntId,
                        species = species,
                        sex = sex,
                        takenAt = System.currentTimeMillis(),
                        bandNumber = band.trim(),
                        spotName = where.trim(),
                        notes = notes.trim(),
                    ),
                    countIt && huntId != null,
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun seasonCard(season: String, list: List<Harvest>): String = buildString {
    appendLine("My $season waterfowl season: ${list.size} birds")
    list.groupingBy { it.species }.eachCount().entries.sortedByDescending { it.value }.forEach { (sp, n) -> appendLine("• $sp × $n") }
    val bands = list.count { it.bandNumber.isNotBlank() }
    if (bands > 0) appendLine("Bands: $bands")
    append("Logged with Greenhead")
}

private fun share(context: android.content.Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, "Share season"))
}
