package app.greenhead.android.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import app.greenhead.core.CallCoach
import app.greenhead.core.CallScore
import app.greenhead.core.DuckCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.coroutineContext

private const val SAMPLE_RATE = 16_000
private const val MAX_SECONDS = 8

/** Records from the mic into memory only. Nothing is saved or uploaded. */
private class CallRecorder {
    @Volatile var stop = false

    @SuppressLint("MissingPermission")
    suspend fun record(onProgress: (Float) -> Unit): FloatArray = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val rec = AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, 4096) * 2)
        val out = ShortArray(SAMPLE_RATE * MAX_SECONDS)
        var n = 0
        try {
            rec.startRecording()
            val buf = ShortArray(1024)
            while (!stop && n < out.size && coroutineContext.isActive) {
                val read = rec.read(buf, 0, minOf(buf.size, out.size - n))
                if (read <= 0) break
                System.arraycopy(buf, 0, out, n, read)
                n += read
                onProgress(n / out.size.toFloat())
            }
        } finally {
            runCatching { rec.stop() }
            rec.release()
        }
        FloatArray(n) { out[it] / 32768f }
    }
}

@Composable
fun CallCoachScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("call_coach", Context.MODE_PRIVATE) }
    var call by remember { mutableStateOf(DuckCall.GREETING) }
    var recorder by remember { mutableStateOf<CallRecorder?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<CallScore?>(null) }
    var best by remember { mutableStateOf(DuckCall.entries.associateWith { prefs.getInt(it.name, -1) }) }
    var error by remember { mutableStateOf<String?>(null) }

    fun start() {
        val r = CallRecorder()
        recorder = r
        result = null
        error = null
        scope.launch {
            try {
                val samples = r.record { progress = it }
                if (samples.size < SAMPLE_RATE / 2) {
                    error = "That was too short. Blow the whole call, then tap Stop."
                } else {
                    val score = CallCoach.score(call, CallCoach.analyze(samples, SAMPLE_RATE))
                    result = score
                    if (score.score > (best[call] ?: -1)) {
                        prefs.edit { putInt(call.name, score.score) }
                        best = best + (call to score.score)
                    }
                }
            } catch (e: Exception) {
                error = "Couldn't use the microphone: ${e.message}"
            } finally {
                recorder = null
                progress = 0f
            }
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else error = "Greenhead needs the microphone to hear your call. Nothing is recorded or uploaded."
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            LazyRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DuckCall.entries) { c ->
                    FilterChip(selected = c == call, onClick = { call = c; result = null }, label = { Text(c.label) })
                }
            }
        }
        item {
            SectionCard {
                SectionTitle(call.label)
                Text(call.howTo, style = MaterialTheme.typography.bodyMedium)
                best[call]?.takeIf { it >= 0 }?.let { Text("Your best: $it/100", style = MaterialTheme.typography.labelMedium, color = Palette.Reed) }
                val recording = recorder != null
                Button(
                    onClick = {
                        if (recording) recorder?.stop = true
                        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(if (recording) Icons.Filled.Stop else Icons.Filled.Mic, null)
                    Text(if (recording) "  Stop and score" else "  Blow the call", fontWeight = FontWeight.SemiBold)
                }
                if (recording) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(
                    "Listens for up to $MAX_SECONDS seconds and scores the rhythm: note count, speed, length, and trail-off. Your audio stays on the phone and is never saved.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        }
        result?.let { r -> item { CallResultCard(r) } }
        item { Text("", Modifier.padding(bottom = 16.dp)) }
    }
}

@Composable
fun CallResultCard(r: CallScore) {
    SectionCard {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("${r.score}", style = MaterialTheme.typography.displaySmall, color = Palette.scoreColor((r.score + 5) / 10), fontWeight = FontWeight.Bold)
            Text("  / 100  ${r.call.label}", style = MaterialTheme.typography.titleMedium)
        }
        RowSpaced {
            LabeledValue("Notes", "${r.stats.notes}")
            LabeledValue("Per second", String.format(Locale.US, "%.1f", r.stats.notesPerSecond))
            LabeledValue("Note length", "${r.stats.avgNoteMs.toInt()} ms")
        }
        if (r.tips.isEmpty()) Text("Nice cadence. Now work on tone with a buddy or a recording.", style = MaterialTheme.typography.bodySmall)
        r.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
    }
}
