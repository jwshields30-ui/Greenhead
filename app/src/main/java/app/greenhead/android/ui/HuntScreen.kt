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
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.data.Hunt
import app.greenhead.android.data.Spot
import app.greenhead.android.data.Tally
import app.greenhead.android.hunt.toLocalTimeText
import app.greenhead.android.sensors.lastKnownLocation
import app.greenhead.core.LatLon
import app.greenhead.core.SunCalculator
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@Composable
fun HuntScreen(vm: AppViewModel, onMarkFall: () -> Unit, onIdBird: () -> Unit) {
    val hunt by vm.activeHunt.collectAsStateWithLifecycle()
    val spots by vm.spots.collectAsStateWithLifecycle()
    val hunts by vm.hunts.collectAsStateWithLifecycle()
    val marks by vm.fallMarks.collectAsStateWithLifecycle()
    var logging by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val h = hunt
        if (h == null) {
            StartHunt(spots, onStart = { spot, limit -> vm.startHunt(spot, lastKnownLocation(vm.getApplication()), limit) })
            val past = hunts.filter { it.endedAt != null }.take(10)
            if (past.isNotEmpty()) {
                SectionTitle("Recent hunts")
                past.forEach { p ->
                    SectionCard {
                        Text(p.spotName, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${java.time.Instant.ofEpochMilli(p.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()} · " +
                                "seen ${p.seen} · worked ${p.worked} · bagged ${p.bagged}/${p.dailyLimit}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            ActiveHunt(
                hunt = h,
                openMarks = marks.count { !it.found },
                onTally = { what, d -> vm.tally(h, what, d) },
                onEnd = { vm.endHunt(h) },
                onMarkFall = onMarkFall,
                onLogBird = { logging = true },
                onIdBird = onIdBird,
            )
        }
    }

    if (logging) {
        LogBirdDialog(
            spotName = hunt?.spotName ?: "",
            huntId = hunt?.id,
            countAsBaggedDefault = true,
            onDismiss = { logging = false },
            onSave = { harvest, count -> vm.logHarvest(harvest, count); logging = false },
        )
    }
}

@Composable
private fun StartHunt(spots: List<Spot>, onStart: (Spot?, Int) -> Unit) {
    var spot by remember(spots) { mutableStateOf(spots.firstOrNull()) }
    var limit by remember { mutableStateOf(6) }
    SectionCard {
        SectionTitle("Start a hunt")
        Text(
            "Keeps a timer and your counts, shows legal light, and puts it all on your lock screen.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (spots.isNotEmpty()) {
            Picker<Spot?>("Spot", spots + listOf(null), spot, { it?.name ?: "Current location" }, { spot = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Daily bag limit", Modifier.weight(1f))
            OutlinedButton(onClick = { if (limit > 1) limit-- }) { Text("–") }
            Text("$limit", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { if (limit < 25) limit++ }) { Text("+") }
        }
        Text(
            "Enter the limit from your state's regulations. Greenhead doesn't make legal rulings.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { onStart(spot, limit) }, modifier = Modifier.fillMaxWidth()) { Text("Start hunt") }
    }
}

@Composable
private fun ActiveHunt(
    hunt: Hunt,
    openMarks: Int,
    onTally: (Tally, Int) -> Unit,
    onEnd: () -> Unit,
    onMarkFall: () -> Unit,
    onLogBird: () -> Unit,
    onIdBird: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val zone = ZoneId.systemDefault()
    val sun = remember(hunt.lat, hunt.lon) { SunCalculator.compute(LocalDate.now(zone), LatLon(hunt.lat, hunt.lon), zone) }
    val elapsed = Duration.ofMillis(now - hunt.startedAt)

    SectionCard {
        SectionTitle(hunt.spotName)
        RowSpaced {
            LabeledValue("Hunting", formatDuration(elapsed))
            if (sun != null) {
                val nowZ = ZonedDateTime.now(zone)
                val (label, target) = when {
                    nowZ.isBefore(sun.legalStart) -> "Legal light in" to sun.legalStart
                    nowZ.isBefore(sun.legalEnd) -> "Legal light ends in" to sun.legalEnd
                    else -> "Legal light ended" to null
                }
                LabeledValue(label, target?.let { formatDuration(Duration.between(nowZ, it)) } ?: sun.legalEnd.toLocalTime().toString().take(5))
            }
        }
        if (sun != null) {
            Text(
                "Shooting hours today: ${sun.legalStart.toInstant().toEpochMilli().toLocalTimeText()} to ${sun.legalEnd.toInstant().toEpochMilli().toLocalTimeText()} (federal default; your state may differ)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    SectionCard {
        SectionTitle("Bag check")
        val pct = (hunt.bagged.toFloat() / hunt.dailyLimit).coerceIn(0f, 1f)
        Text(
            "${hunt.bagged} of ${hunt.dailyLimit} bagged",
            style = MaterialTheme.typography.headlineSmall,
            color = if (hunt.bagged >= hunt.dailyLimit) Palette.Cattail else MaterialTheme.colorScheme.onSurface,
        )
        LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
        if (hunt.bagged >= hunt.dailyLimit) Text("You've reached the limit you entered.", color = Palette.Cattail)
        Counter("Seen", hunt.seen) { onTally(Tally.SEEN, it) }
        Counter("Worked", hunt.worked) { onTally(Tally.WORKED, it) }
        Counter("Bagged", hunt.bagged) { onTally(Tally.BAGGED, it) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FilledTonalButton(onClick = onMarkFall, modifier = Modifier.weight(1f)) {
            Text(if (openMarks > 0) "Mark the fall ($openMarks)" else "Mark the fall")
        }
        FilledTonalButton(onClick = onLogBird, modifier = Modifier.weight(1f)) { Text("Log a bird") }
    }
    FilledTonalButton(onClick = onIdBird, modifier = Modifier.fillMaxWidth()) { Text("ID a bird from a photo") }
    OutlinedButton(onClick = onEnd, modifier = Modifier.fillMaxWidth()) { Text("End hunt") }
}

@Composable
private fun Counter(label: String, value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { onChange(-1) }) { Text("–") }
        Text("$value", style = MaterialTheme.typography.titleLarge)
        Button(onClick = { onChange(1) }) { Text("+") }
    }
}

private fun formatDuration(d: Duration): String {
    val s = d.seconds.coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
