package app.greenhead.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.data.FallMark
import app.greenhead.android.sensors.rememberHeading
import app.greenhead.android.sensors.rememberLiveLocation
import app.greenhead.core.Geo
import app.greenhead.core.LatLon
import kotlin.math.roundToInt

/**
 * Point the phone at where a bird fell, set the rough distance, and mark it.
 * Then follow the arrow back to each mark, closest open mark first.
 */
@Composable
fun MarkFallScreen(vm: AppViewModel, onBack: () -> Unit) {
    val marks by vm.fallMarks.collectAsStateWithLifecycle()
    val location = rememberLiveLocation(enabled = true)
    val heading = rememberHeading(location)
    var mode by remember { mutableStateOf(0) }
    var yards by remember { mutableFloatStateOf(30f) }
    var target by remember { mutableStateOf<FallMark?>(null) }
    val here = location?.let { LatLon(it.latitude, it.longitude) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Mark the fall", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("Done") }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf("Mark", "Find").forEachIndexed { i, label ->
                SegmentedButton(selected = mode == i, onClick = { mode = i }, shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(label) }
            }
        }

        if (here == null || heading == null) {
            SectionCard {
                Text(if (here == null) "Waiting for a GPS fix..." else "Waiting for the compass...")
                Text(
                    "Allow location access and step away from the truck or metal blind frames for a cleaner compass reading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (mode == 0) {
            SectionCard {
                Text("Hold the phone upright like you're taking a photo and aim the back of it at the spot where the bird fell.")
                Text(
                    "Facing ${heading?.let { "${Geo.compassPoint(it.toDouble())} (${it.roundToInt()}°)" } ?: "--"}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("About ${yards.roundToInt()} yards away")
                Slider(value = yards, onValueChange = { yards = (it / 5).roundToInt() * 5f }, valueRange = 5f..80f)
                Button(
                    enabled = here != null && heading != null,
                    onClick = {
                        val point = Geo.destination(here!!, heading!!.toDouble(), yards * Geo.METERS_PER_YARD)
                        vm.markFall(point)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Mark bird ${marks.size + 1}") }
                Text(
                    "Accuracy depends on your GPS and distance guess. Treat marks as a starting point for the search.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val open = marks.filter { !it.found }
            val ordered = if (here != null) open.sortedBy { Geo.distanceMeters(here, LatLon(it.lat, it.lon)) } else open
            val current = target?.takeIf { t -> open.any { it.id == t.id } } ?: ordered.firstOrNull()
            if (current == null) {
                SectionCard { Text("No open marks. Switch to Mark to drop one.") }
            } else if (here != null) {
                val dest = LatLon(current.lat, current.lon)
                val bearing = Geo.bearingDegrees(here, dest)
                val yardsAway = Geo.distanceMeters(here, dest) / Geo.METERS_PER_YARD
                val relative = heading?.let { Geo.signedDelta(it.toDouble(), bearing).toFloat() } ?: bearing.toFloat()
                Text("Bird ${marks.indexOfFirst { it.id == current.id } + 1}", style = MaterialTheme.typography.titleMedium)
                DirectionArrow(degrees = relative, size = 200.dp, color = if (yardsAway < 8) Palette.Sedge else Palette.Reed)
                Text("${yardsAway.roundToInt()} yd", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                Text(if (yardsAway < 8) "You're on top of it. Look close." else "Head ${Geo.compassPoint(bearing)}")
                Button(onClick = { vm.setFound(current, true); target = null }, modifier = Modifier.fillMaxWidth()) { Text("Found it") }
            }
        }

        if (marks.isNotEmpty()) {
            SectionTitle("Marks this hunt")
            marks.forEachIndexed { i, m ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val dist = here?.let { (Geo.distanceMeters(it, LatLon(m.lat, m.lon)) / Geo.METERS_PER_YARD).roundToInt() }
                    Text(
                        "Bird ${i + 1}" + (dist?.let { " · $it yd" } ?: "") + if (m.found) " · found" else "",
                        modifier = Modifier.weight(1f),
                        color = if (m.found) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (!m.found) TextButton(onClick = { target = m; mode = 1 }) { Text("Go") }
                    else TextButton(onClick = { vm.setFound(m, false) }) { Text("Reopen") }
                    TextButton(onClick = { vm.deleteMark(m) }) { Text("Remove") }
                }
            }
        }
    }
}
