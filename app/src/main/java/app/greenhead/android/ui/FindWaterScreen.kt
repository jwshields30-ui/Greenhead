package app.greenhead.android.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.data.Spot
import app.greenhead.android.data.SpotKind
import app.greenhead.android.hunt.toLocalTimeText
import app.greenhead.android.sensors.lastKnownLocation
import app.greenhead.core.Geo
import app.greenhead.core.LatLon
import app.greenhead.core.WaterFinder
import app.greenhead.core.WaterKind
import app.greenhead.core.WaterPlace
import java.util.Locale

private sealed interface Origin {
    val label: String
    data object Here : Origin { override val label = "Near me" }
    data class AtSpot(val spot: Spot) : Origin { override val label get() = "Near ${spot.name}" }
}

@Composable
fun FindWaterScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val spots by vm.spots.collectAsStateWithLifecycle()
    val state by vm.water.collectAsStateWithLifecycle()
    var origin by remember { mutableStateOf<Origin>(Origin.Here) }
    var filter by remember { mutableStateOf<WaterKind?>(null) }
    val saved = remember { mutableStateOf(setOf<String>()) }

    fun search(force: Boolean = false) {
        val center = when (val o = origin) {
            Origin.Here -> lastKnownLocation(context) ?: spots.firstOrNull()?.latLon
            is Origin.AtSpot -> o.spot.latLon
        }
        if (center == null) Toast.makeText(context, "Turn on location or save a spot first", Toast.LENGTH_LONG).show()
        else vm.findWater(center, force)
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(Modifier.padding(top = 12.dp)) {
                SectionTitle("Find water")
                Text(
                    "Refuges, wildlife areas, marshes, and lakes within ${WaterFinder.DEFAULT_MILES} miles.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val origins = listOf<Origin>(Origin.Here) + spots.map { Origin.AtSpot(it) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picker("Around", origins, origin, { it.label }, { origin = it }, Modifier.weight(1f))
                    FilledTonalButton(onClick = { search() }) { Text("Search") }
                }
            }
        }
        when (val s = state) {
            WaterState.Idle -> {}
            WaterState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            is WaterState.Failed -> item {
                SectionCard {
                    Text("Search didn't work: ${s.message}")
                    TextButton(onClick = { search(force = true) }) { Text("Try again") }
                }
            }
            is WaterState.Ready -> {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All ${s.places.size}") })
                        FilterChip(selected = filter == WaterKind.REFUGE, onClick = { filter = WaterKind.REFUGE }, label = { Text("Refuges") })
                        FilterChip(selected = filter == WaterKind.WMA, onClick = { filter = WaterKind.WMA }, label = { Text("Wildlife areas") })
                        FilterChip(selected = filter == WaterKind.LAKE, onClick = { filter = WaterKind.LAKE }, label = { Text("Lakes") })
                    }
                }
                val shown = s.places.filter { filter == null || it.kind == filter }
                if (shown.isEmpty()) item { Text("Nothing found here. Try another spot.", style = MaterialTheme.typography.bodyMedium) }
                items(shown, key = { it.id }) { p ->
                    WaterCard(
                        p,
                        isSaved = p.id in saved.value,
                        onSave = {
                            vm.saveSpot(Spot(name = p.name, lat = p.location.lat, lon = p.location.lon, kind = SpotKind.OTHER, notes = "${p.kind.label}, added from Find water"))
                            saved.value = saved.value + p.id
                        },
                    )
                }
                item {
                    Text(
                        (if (s.fromCache) "Saved results from " else "Searched ") + s.fetchedAt.toLocalTimeText() +
                            " · Map data © OpenStreetMap contributors. Access, hunting rules, and closed areas vary, so check with the managing agency before you go.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WaterCard(p: WaterPlace, isSaved: Boolean, onSave: () -> Unit) {
    val context = LocalContext.current
    SectionCard {
        Text(p.name, style = MaterialTheme.typography.titleMedium)
        Text(
            "${p.kind.label} · ${String.format(Locale.US, "%.0f", p.miles)} mi ${Geo.compassPoint(p.bearingDeg)}" + (p.operator?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { openDirections(context, p.location, p.name) }) { Text("Directions") }
            TextButton(enabled = !isSaved, onClick = onSave) { Text(if (isSaved) "Saved" else "Save as spot") }
            TextButton(onClick = {
                val text = "${p.name} (${p.kind.label.lowercase()}): https://www.google.com/maps/search/?api=1&query=${p.location.lat},${p.location.lon}"
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))
            }) { Text("Share") }
        }
    }
}

private fun openDirections(context: android.content.Context, at: LatLon, name: String) {
    val uri = Uri.parse("geo:${at.lat},${at.lon}?q=${at.lat},${at.lon}(${Uri.encode(name)})")
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${at.lat},${at.lon}")))
    }
}
