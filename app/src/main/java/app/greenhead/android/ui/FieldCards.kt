package app.greenhead.android.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.AlarmClock
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.alerts.PushAlerts
import app.greenhead.android.data.Spot
import app.greenhead.android.hunt.toLocalTimeText
import app.greenhead.core.Forecast
import app.greenhead.core.IceRisk
import app.greenhead.core.IceWatch
import app.greenhead.core.MigrationRadar
import app.greenhead.core.MorningPlanner
import app.greenhead.core.SunCalculator
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")

@Composable
fun MigrationCard(vm: AppViewModel, spot: Spot) {
    val state by vm.migration.collectAsStateWithLifecycle()
    val alert by vm.pushAlert.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var selected by remember(spot.id) { mutableStateOf(0) }
    LaunchedEffect(spot.id) { vm.loadMigration(spot) }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setPushAlert(spot, true)
        if (!granted) Toast.makeText(context, "Turn on notifications for Greenhead to get the alert", Toast.LENGTH_LONG).show()
    }

    SectionCard {
        SectionTitle("Migration radar")
        when (val s = state) {
            MigrationState.Loading -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is MigrationState.Failed -> Text(
                "Couldn't check the flyway: ${s.message}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            is MigrationState.Ready -> {
                if (s.days.isEmpty()) {
                    Text("No flyway data yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    val day = s.days[selected.coerceIn(s.days.indices)]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(52.dp).background(pushColor(day.score), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("${day.score}", style = MaterialTheme.typography.headlineSmall, color = Palette.Night, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("${dayLabel(day.date)}: ${MigrationRadar.label(day.score)}", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Weather up to 900 miles north of ${spot.name}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    PushBars(s.days.map { it.date to it.score }, selected) { selected = it }
                    RowSpaced {
                        LabeledValue("Freeze line", day.freezeLineMiles?.let { "$it mi N" } ?: "None")
                        LabeledValue("Snow line", day.snowLineMiles?.let { "$it mi N" } ?: "None")
                    }
                    day.reasons.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text(
                        (if (s.fromCache) "Saved radar from " else "Updated ") + s.fetchedAt.toLocalTimeText() +
                            " · Freezes, snow, and north winds up the flyway push birds south. Arrival usually lags a day or two.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val on = alert.enabled
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Evening push alert", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (on) "6 PM heads-up for ${alert.spotName} when tomorrow scores ${PushAlerts.THRESHOLD}+" else "Get a 6 PM heads-up when tomorrow scores ${PushAlerts.THRESHOLD} or higher",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = on, onCheckedChange = { wantOn ->
                if (wantOn && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else vm.setPushAlert(spot, wantOn)
            })
        }
    }
}

@Composable
private fun PushBars(days: List<Pair<LocalDate, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEachIndexed { i, (date, score) ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text("$score", style = MaterialTheme.typography.labelSmall)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((6 + score * 5).dp)
                        .background(pushColor(score), RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .then(if (i == selected) Modifier.border(2.dp, Palette.Reed, RoundedCornerShape(4.dp)) else Modifier),
                )
                Text(
                    date.format(DateTimeFormatter.ofPattern("EEE")).take(2),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (i == selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (i == selected) Palette.Reed else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun pushColor(score: Int): Color = when {
    score >= 8 -> Color(0xFF6FB7E0)
    score >= 5 -> Color(0xFF8FC9C0)
    score >= 3 -> Color(0xFFB8C7A0)
    else -> Color(0xFF6E7A70)
}

private fun dayLabel(date: LocalDate) = when (date) {
    LocalDate.now() -> "Today"
    LocalDate.now().plusDays(1) -> "Tomorrow"
    else -> date.format(DateTimeFormatter.ofPattern("EEEE"))
}

@Composable
fun IceCard(forecast: Forecast, zone: ZoneId) {
    val outlook = remember(forecast) { IceWatch.overnight(forecast, LocalDateTime.now(zone)) } ?: return
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Ice watch tonight")
            Spacer(Modifier.weight(1f))
            val c = when (outlook.risk) {
                IceRisk.LIKELY -> Color(0xFF8CCBEB)
                IceRisk.POSSIBLE -> Color(0xFFCFE3EA)
                IceRisk.UNLIKELY -> Palette.Sedge
            }
            Text(
                outlook.risk.label,
                color = Palette.Night,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.background(c, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        Text(outlook.reason, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun MorningPlannerCard(vm: AppViewModel, spot: Spot, zone: ZoneId) {
    val context = LocalContext.current
    var inputs by remember(spot.id) { mutableStateOf(vm.plannerInputs(spot.id)) }
    val now = LocalDateTime.now(zone)
    val legal = remember(spot.id, now.toLocalDate()) {
        val today = SunCalculator.compute(now.toLocalDate(), spot.latLon, zone)?.legalStart?.toLocalDateTime()
        if (today != null && today.isAfter(now.plusMinutes(90))) today
        else SunCalculator.compute(now.toLocalDate().plusDays(1), spot.latLon, zone)?.legalStart?.toLocalDateTime()
    } ?: return
    val plan = MorningPlanner.plan(legal, inputs.driveMin, inputs.walkMin, inputs.decoys)
    fun update(p: PlannerInputs) { inputs = p; vm.savePlannerInputs(spot.id, p) }

    SectionCard {
        SectionTitle("Morning planner")
        Text(
            "${if (legal.toLocalDate() == now.toLocalDate()) "This morning" else "Tomorrow"} at ${spot.name} · legal light ${legal.format(timeFmt)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Stepper("Drive", "${inputs.driveMin} min", { update(inputs.copy(driveMin = (inputs.driveMin - 5).coerceAtLeast(0))) }, { update(inputs.copy(driveMin = inputs.driveMin + 5)) })
        Stepper("Walk or boat in", "${inputs.walkMin} min", { update(inputs.copy(walkMin = (inputs.walkMin - 5).coerceAtLeast(0))) }, { update(inputs.copy(walkMin = inputs.walkMin + 5)) })
        Stepper("Decoys to set", "${inputs.decoys}", { update(inputs.copy(decoys = (inputs.decoys - 6).coerceAtLeast(0))) }, { update(inputs.copy(decoys = inputs.decoys + 6)) })
        TimelineRow("Alarm", plan.alarm, highlight = true)
        TimelineRow("Leave", plan.leave)
        TimelineRow("Park", plan.arrive)
        TimelineRow("Start setting (${plan.setupMinutes} min)", plan.setupStart)
        TimelineRow("Set and settled", plan.setupDone)
        TimelineRow("Legal light", plan.legalLight)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = {
                val i = Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, plan.alarm.hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, plan.alarm.minute)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, "Hunt: ${spot.name}")
                try { context.startActivity(i) } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No alarm app found", Toast.LENGTH_SHORT).show()
                }
            }) { Text("Set alarm ${plan.alarm.format(timeFmt)}") }
            OutlinedButton(onClick = {
                val text = MorningPlanner.shareText(spot.name, plan) { it.format(timeFmt) }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Share hunt plan"))
            }) { Text("Share") }
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        IconButton(onClick = onMinus) { Icon(Icons.Filled.Remove, "Less $label") }
        Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = onPlus) { Icon(Icons.Filled.Add, "More $label") }
    }
}

@Composable
private fun TimelineRow(label: String, time: LocalDateTime, highlight: Boolean = false) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(
            time.format(timeFmt),
            style = if (highlight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = if (highlight) Palette.Reed else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
