package app.greenhead.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.hunt.toLocalTimeText
import app.greenhead.core.Geo
import app.greenhead.core.SessionScore
import app.greenhead.core.SpreadAdvisor
import app.greenhead.core.SunCalculator
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun ForecastScreen(vm: AppViewModel, onAddSpot: () -> Unit) {
    val spots by vm.spots.collectAsStateWithLifecycle()
    val selectedId by vm.selectedSpotId.collectAsStateWithLifecycle()
    val state by vm.forecast.collectAsStateWithLifecycle()
    val spot = spots.firstOrNull { it.id == selectedId } ?: spots.firstOrNull()

    LaunchedEffect(spot?.id, spot?.quarry, spot?.pressure) { spot?.let { vm.loadForecast(it) } }

    if (spot == null) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Greenhead", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.padding(8.dp))
            Text("Save a blind or field to get a 7-day hunt forecast for it.", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.padding(12.dp))
            Button(onClick = onAddSpot) { Text("Add your first spot") }
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Picker(
                    label = "Spot",
                    options = spots,
                    selected = spot,
                    display = { "${it.name} · ${it.quarry.label}" },
                    onSelect = { vm.selectSpot(it.id) },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { vm.loadForecast(spot, force = true) }) { Icon(Icons.Filled.Refresh, "Refresh") }
            }
        }
        when (val s = state) {
            ForecastState.Idle, ForecastState.Loading -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            is ForecastState.Failed -> item {
                SectionCard {
                    Text("Couldn't load the forecast: ${s.message}")
                    Text("Check your connection and tap refresh. Saved forecasts show when you're offline.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            is ForecastState.Ready -> {
                item {
                    val sun = SunCalculator.compute(LocalDate.now(s.zone), spot.latLon, s.zone)
                    SectionCard {
                        SectionTitle("Right now at ${spot.name}")
                        s.now?.let { w ->
                            RowSpaced {
                                LabeledValue("Temp", "${w.tempF.roundToInt()}°F")
                                LabeledValue("Wind", "${Geo.compassPoint(w.windFromDeg)} ${w.windMph.roundToInt()}")
                                LabeledValue("Clouds", "${w.cloudPct.roundToInt()}%")
                            }
                            val advice = SpreadAdvisor.advise(spot.facingDeg, w.windFromDeg, w.windMph)
                            Text(advice.summary, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (sun != null) {
                            val f = DateTimeFormatter.ofPattern("h:mm a")
                            Text(
                                "Legal light ${sun.legalStart.format(f)} to ${sun.legalEnd.format(f)} (federal default; check your state)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            (if (s.fromCache) "Saved forecast from " else "Updated ") + s.fetchedAt.toLocalTimeText() + " · Weather by Open-Meteo",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item { MigrationCard(vm, spot) }
                item { IceCard(s.forecast, s.zone) }
                item { MorningPlannerCard(vm, spot, s.zone) }
                item { SectionTitle("${spot.quarry.label} forecast") }
                items(s.scores.groupBy { it.date }.entries.toList(), key = { it.key.toString() }) { (date, sessions) ->
                    DayRow(date, sessions)
                }
                item {
                    Text(
                        "Scores rate the conditions, not the birds. No forecast can promise a flight.",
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
private fun DayRow(date: LocalDate, sessions: List<SessionScore>) {
    var expanded by remember { mutableStateOf<SessionScore?>(null) }
    val label = when (date) {
        LocalDate.now() -> "Today"
        LocalDate.now().plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
    }
    SectionCard {
        Text(label, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            sessions.forEach { s ->
                Row(
                    Modifier.weight(1f).clickable { expanded = if (expanded == s) null else s },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).background(Palette.scoreColor(s.score), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Text("${s.score}", style = MaterialTheme.typography.titleLarge, color = Palette.Night, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(s.session.label, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${s.avgTempF.roundToInt()}° · ${Geo.compassPoint(s.windFromDeg)} ${s.avgWindMph.roundToInt()} mph",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        expanded?.let { s ->
            Text("Why ${s.session.label.lowercase()} scores ${s.score}:", style = MaterialTheme.typography.labelLarge)
            if (s.factors.isEmpty()) Text("Average conditions with nothing standing out.", style = MaterialTheme.typography.bodySmall)
            s.factors.forEach { f ->
                Text(
                    (if (f.impact > 0) "▲ " else "▼ ") + f.text,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (f.impact > 0) Palette.Sedge else Palette.Cattail,
                )
            }
        }
    }
}
