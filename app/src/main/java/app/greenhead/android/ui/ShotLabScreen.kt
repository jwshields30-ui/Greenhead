package app.greenhead.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.greenhead.core.ShotLab
import app.greenhead.core.ShotType
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ShotLabScreen() {
    var type by remember { mutableStateOf(ShotType.STEEL) }
    var size by remember { mutableStateOf(ShotLab.sizes.first { it.label == "3" }) }
    var bird by remember { mutableStateOf(ShotLab.birdSpeeds.entries.first()) }
    var distance by remember { mutableFloatStateOf(30f) }
    var muzzle by remember { mutableFloatStateOf(ShotType.STEEL.typicalMuzzleFps.toFloat()) }
    val r = ShotLab.calculate(distance.toDouble(), bird.value, type, size, muzzle.toDouble())

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            SectionCard(Modifier.padding(top = 12.dp)) {
                SectionTitle("Lead calculator")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShotType.entries.forEach { t ->
                        FilterChip(selected = t == type, onClick = { type = t; muzzle = t.typicalMuzzleFps.toFloat() }, label = { Text(t.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Picker("Shot size", ShotLab.sizes, size, { "#${it.label}" }, { size = it }, Modifier.weight(1f))
                    Picker("Bird", ShotLab.birdSpeeds.entries.toList(), bird, { "${it.key} · ${it.value.roundToInt()} mph" }, { bird = it }, Modifier.weight(2f))
                }
                Text("Distance: ${distance.roundToInt()} yd", style = MaterialTheme.typography.bodyMedium)
                Slider(value = distance, onValueChange = { distance = it }, valueRange = 10f..60f)
                Text("Shell speed: ${muzzle.roundToInt()} fps (check your box)", style = MaterialTheme.typography.bodyMedium)
                Slider(value = muzzle, onValueChange = { muzzle = it }, valueRange = 1100f..1700f)
            }
        }
        item {
            SectionCard {
                RowSpaced {
                    LabeledValue("Lead", String.format(Locale.US, "%.1f ft", r.leadFeet))
                    LabeledValue("Duck lengths", String.format(Locale.US, "%.1f", ShotLab.duckLengths(r.leadFeet)))
                    LabeledValue("Shot travel", "${(r.timeOfFlightSec * 1000).roundToInt()} ms")
                }
                RowSpaced {
                    LabeledValue("Speed at bird", "${r.remainingFps.roundToInt()} fps")
                    LabeledValue("Pellet energy", String.format(Locale.US, "%.1f ft-lb", r.pelletEnergyFtLb))
                }
                Text(
                    "This is the physics lead for a bird crossing at 90°. Halve it for a 30° angle. Swing and follow-through matter as much as the number.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            SectionCard {
                SectionTitle("Lead by distance")
                Row(Modifier.fillMaxWidth()) {
                    listOf("Yards", "Lead", "Energy").forEach { Text(it, Modifier.weight(1f), fontWeight = FontWeight.SemiBold) }
                }
                listOf(20, 30, 40, 50).forEach { yd ->
                    val x = ShotLab.calculate(yd.toDouble(), bird.value, type, size, muzzle.toDouble())
                    Row(Modifier.fillMaxWidth()) {
                        Text("$yd", Modifier.weight(1f))
                        Text(String.format(Locale.US, "%.1f ft", x.leadFeet), Modifier.weight(1f))
                        Text(String.format(Locale.US, "%.1f ft-lb", x.pelletEnergyFtLb), Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionTitle("Choke and load guide") }
        items(ShotLab.chokeGuide) { (situation, advice) ->
            SectionCard {
                Text(situation, fontWeight = FontWeight.SemiBold)
                Text(advice, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            Text(
                "General guidance only. Pattern your own gun and load, and follow your gun maker's rules for steel and tungsten.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}
