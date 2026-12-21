package app.greenhead.android.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import app.greenhead.core.DecoyKind
import app.greenhead.core.SpreadLayout
import app.greenhead.core.SpreadPattern
import app.greenhead.core.SpreadStudio
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val decoyColors = mapOf(
    DecoyKind.MALLARD to Color(0xFF3FA35B),
    DecoyKind.DABBLER to Color(0xFFC9A46A),
    DecoyKind.DIVER to Color(0xFFE6E6E6),
    DecoyKind.GOOSE to Color(0xFF6B6B6B),
)

/** A saved decoy setup, stored as one line in preferences. */
data class SavedSpread(val name: String, val pattern: SpreadPattern, val counts: Map<DecoyKind, Int>) {
    fun encode() = listOf(name.replace("|", " "), pattern.name, DecoyKind.entries.joinToString(",") { "${counts[it] ?: 0}" }).joinToString("|")

    companion object {
        fun decode(line: String): SavedSpread? = runCatching {
            val (n, p, c) = line.split("|")
            val nums = c.split(",").map { it.toInt() }
            SavedSpread(n, SpreadPattern.valueOf(p), DecoyKind.entries.zip(nums).toMap())
        }.getOrNull()
    }
}

private object SpreadStore {
    private fun prefs(c: Context) = c.getSharedPreferences("spreads", Context.MODE_PRIVATE)
    fun load(c: Context) = prefs(c).getString("saved", "").orEmpty().lines().mapNotNull { SavedSpread.decode(it) }
    fun save(c: Context, list: List<SavedSpread>) = prefs(c).edit { putString("saved", list.joinToString("\n") { it.encode() }) }
}

@Composable
fun SpreadStudioScreen() {
    val context = LocalContext.current
    var pattern by remember { mutableStateOf(SpreadPattern.J_HOOK) }
    val counts = remember { mutableStateListOf(18, 6, 0, 0) }
    val saved = remember { mutableStateListOf<SavedSpread>().apply { addAll(SpreadStore.load(context)) } }
    var naming by remember { mutableStateOf(false) }
    val countMap = DecoyKind.entries.zip(counts).toMap()
    val layout = remember(pattern, countMap) { SpreadStudio.build(pattern, countMap) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(SpreadPattern.entries) { p ->
                    FilterChip(selected = p == pattern, onClick = { pattern = p }, label = { Text(p.label) })
                }
            }
        }
        item {
            SectionCard {
                SpreadCanvas(layout)
                val hole = SpreadStudio.distanceFromBlind(layout.holeX, layout.holeY).roundToInt()
                Text("Hole center $hole yd out · rings at 20, 30, 40 yd · wind at your back", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(pattern.tip, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SectionCard {
                SectionTitle("Decoys (${counts.sum()})")
                DecoyKind.entries.forEachIndexed { i, kind ->
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Canvas(Modifier.padding(end = 8.dp).size(12.dp)) { drawCircle(decoyColors.getValue(kind)) }
                        Text(kind.label, Modifier.weight(1f))
                        IconButton(onClick = { counts[i] = (counts[i] - 6).coerceAtLeast(0) }) { Icon(Icons.Filled.Remove, "Fewer ${kind.label}") }
                        Text("${counts[i]}", style = MaterialTheme.typography.titleSmall)
                        IconButton(onClick = { counts[i] = (counts[i] + 6).coerceAtMost(240) }) { Icon(Icons.Filled.Add, "More ${kind.label}") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pattern = SpreadStudio.suggest(countMap) }) { Text("Suggest a pattern") }
                    OutlinedButton(onClick = { naming = true }) { Text("Save setup") }
                }
            }
        }
        if (saved.isNotEmpty()) {
            item { SectionTitle("Saved setups") }
            items(saved.toList()) { s ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    AssistChip(
                        onClick = {
                            pattern = s.pattern
                            DecoyKind.entries.forEachIndexed { i, k -> counts[i] = s.counts[k] ?: 0 }
                        },
                        label = { Text("${s.name} · ${s.pattern.label} · ${s.counts.values.sum()} decoys") },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { saved.remove(s); SpreadStore.save(context, saved) }) { Icon(Icons.Filled.Close, "Delete ${s.name}") }
                }
            }
        }
        item { Spacer16() }
    }

    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Save this setup") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name, like 'North slough, NW wind'") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    saved.add(0, SavedSpread(name.trim(), pattern, countMap))
                    SpreadStore.save(context, saved)
                    naming = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Spacer16() = androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))

@Composable
private fun SpreadCanvas(layout: SpreadLayout) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().aspectRatio(0.9f).clipToBounds()) {
        // World in yards: blind near the bottom, birds come from the top. Grows to fit long diver lines.
        val maxY = maxOf(74f, (layout.decoys.maxOfOrNull { it.y } ?: 0.0).toFloat() + 5f)
        val minY = -6f
        val halfW = (maxY - minY) * 0.9f / 2f
        val minX = -halfW; val maxX = halfW
        val scale = minOf(size.width / (maxX - minX), size.height / (maxY - minY))
        fun px(x: Double, y: Double) = Offset(((x - minX) * scale).toFloat(), (size.height - (y - minY) * scale).toFloat())
        val blind = px(0.0, 0.0)

        drawRect(Color(0xFF1B3346))
        listOf(20, 30, 40).forEach { r ->
            drawCircle(Color.White.copy(alpha = 0.18f), radius = r * scale, center = blind, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))))
            label(measurer, "$r yd", px(r * 0.71, r * 0.71), Color.White.copy(alpha = 0.5f))
        }
        val hole = px(layout.holeX, layout.holeY)
        drawCircle(Palette.Sedge.copy(alpha = 0.18f), radius = (layout.holeRadius * scale).toFloat(), center = hole)
        drawCircle(Palette.Sedge, radius = (layout.holeRadius * scale).toFloat(), center = hole, style = Stroke(2f))

        // Finishing line: birds glide in from downwind of the hole, flying into the wind.
        val from = px(layout.approachX, layout.approachY.coerceAtMost(maxY - 2.0))
        drawLine(Palette.Reed, from, hole, strokeWidth = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f)))
        val ang = atan2(hole.y - from.y, hole.x - from.x)
        listOf(ang + 2.6f, ang - 2.6f).forEach { a ->
            drawLine(Palette.Reed, hole, Offset(hole.x + 18f * cos(a), hole.y + 18f * sin(a)), strokeWidth = 3f)
        }

        layout.decoys.forEach { d ->
            val c = px(d.x, d.y)
            val r = if (d.kind == DecoyKind.GOOSE) 0.9f * scale else 0.65f * scale
            drawOval(decoyColors.getValue(d.kind), topLeft = Offset(c.x - r * 0.6f, c.y - r), size = Size(r * 1.2f, r * 2f))
        }
        drawRect(Palette.Cattail, topLeft = Offset(blind.x - 2.2f * scale, blind.y - 1.2f * scale), size = Size(4.4f * scale, 2.4f * scale))
        label(measurer, "Blind", Offset(blind.x + 3f * scale, blind.y - 2f * scale), Palette.Reed)
        label(measurer, "Wind ↑   Birds finish into the wind", Offset(12f, 12f), Color.White.copy(alpha = 0.75f))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.label(m: TextMeasurer, text: String, at: Offset, color: Color) {
    drawText(m, text, topLeft = at, style = TextStyle(color = color, fontSize = 11.sp))
}
