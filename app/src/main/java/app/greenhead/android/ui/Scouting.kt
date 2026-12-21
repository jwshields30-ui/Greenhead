package app.greenhead.android.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.greenhead.android.data.ScoutCount
import app.greenhead.core.CountTrend
import app.greenhead.core.ScoutTrend
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val countDate = DateTimeFormatter.ofPattern("MMM d")

/** Latest bird count for a spot and how it compares with the one before. [counts] is newest first. */
@Composable
fun ScoutRow(counts: List<ScoutCount>, onLog: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val last = counts.firstOrNull()
            if (last == null) {
                Text("No bird counts yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val trend = ScoutTrend.trend(counts.map { it.count })
                val arrow = when (trend) { CountTrend.UP -> "▲"; CountTrend.DOWN -> "▼"; CountTrend.STEADY -> "▶"; CountTrend.FIRST -> "•" }
                val color = when (trend) { CountTrend.UP -> Palette.Sedge; CountTrend.DOWN -> Palette.Cattail; else -> MaterialTheme.colorScheme.onSurfaceVariant }
                Text(
                    "$arrow ${last.count} birds on ${Instant.ofEpochMilli(last.takenAt).atZone(ZoneId.systemDefault()).format(countDate)} · ${trend.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                )
                val recent = counts.take(5).reversed().joinToString(" → ") { "${it.count}" }
                if (counts.size > 1) Text("Last counts: $recent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (last.notes.isNotBlank()) Text(last.notes, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = onLog) { Text("Log count") }
    }
}

@Composable
fun LogCountDialog(spotName: String, onDismiss: () -> Unit, onSave: (Int, String) -> Unit) {
    var count by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Birds at $spotName") },
        text = {
            Column {
                OutlinedTextField(
                    value = count,
                    onValueChange = { v -> count = v.filter { it.isDigit() }.take(6) },
                    label = { Text("How many birds?") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes, like 'mostly mallards, feeding'") })
            }
        },
        confirmButton = { TextButton(enabled = count.isNotEmpty(), onClick = { onSave(count.toInt(), notes.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
