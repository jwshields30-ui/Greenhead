package app.greenhead.android.ui

import android.graphics.Color as AColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.greenhead.android.data.Spot
import app.greenhead.android.data.SpotKind
import app.greenhead.android.sensors.lastKnownLocation
import app.greenhead.core.Geo
import app.greenhead.core.HuntingPressure
import app.greenhead.core.LatLon
import app.greenhead.core.Quarry
import app.greenhead.core.SpreadAdvisor
import kotlin.math.roundToInt
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline

@Composable
fun SpotsScreen(vm: AppViewModel, onOpenForecast: () -> Unit) {
    val context = LocalContext.current
    val spots by vm.spots.collectAsStateWithLifecycle()
    val selectedId by vm.selectedSpotId.collectAsStateWithLifecycle()
    val state by vm.forecast.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<Spot?>(null) }
    var counting by remember { mutableStateOf<Spot?>(null) }
    val counts by vm.scoutCounts.collectAsStateWithLifecycle()
    var map by remember { mutableStateOf<MapView?>(null) }
    val selected = spots.firstOrNull { it.id == selectedId }
    val wind = (state as? ForecastState.Ready)?.now

    LaunchedEffect(selected?.id) { selected?.let { vm.loadForecast(it) } }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(340.dp)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        controller.setZoom(14.0)
                        val start = spots.firstOrNull()?.latLon ?: lastKnownLocation(ctx) ?: LatLon(39.5, -95.0)
                        controller.setCenter(GeoPoint(start.lat, start.lon))
                        if (spots.isEmpty() && lastKnownLocation(ctx) == null) controller.setZoom(4.0)
                        map = this
                    }
                },
                update = { mv ->
                    mv.overlays.clear()
                    mv.overlays.add(MapEventsOverlay(object : MapEventsReceiver {
                        override fun singleTapConfirmedHelper(p: GeoPoint) = false
                        override fun longPressHelper(p: GeoPoint): Boolean {
                            editing = Spot(name = "", lat = p.latitude, lon = p.longitude)
                            return true
                        }
                    }))
                    spots.forEach { s ->
                        mv.overlays.add(Marker(mv).apply {
                            position = GeoPoint(s.lat, s.lon)
                            title = s.name
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            setOnMarkerClickListener { _, _ -> vm.selectSpot(s.id); true }
                        })
                    }
                    if (selected != null) {
                        val origin = selected.latLon
                        // Facing line
                        val facingEnd = Geo.destination(origin, selected.facingDeg, 60.0)
                        mv.overlays.add(Polyline(mv).apply {
                            setPoints(listOf(GeoPoint(origin.lat, origin.lon), GeoPoint(facingEnd.lat, facingEnd.lon)))
                            outlinePaint.color = AColor.parseColor("#E9D9B0")
                            outlinePaint.strokeWidth = 6f
                        })
                        if (wind != null) {
                            val advice = SpreadAdvisor.advise(selected.facingDeg, wind.windFromDeg, wind.windMph)
                            val hole = Geo.destination(origin, advice.holeBearingDeg, advice.holeDistanceYards * Geo.METERS_PER_YARD)
                            mv.overlays.add(Polygon(mv).apply {
                                points = Polygon.pointsAsCircle(GeoPoint(hole.lat, hole.lon), 7.0)
                                outlinePaint.color = AColor.parseColor("#7FB98A")
                                outlinePaint.strokeWidth = 5f
                                fillPaint.color = AColor.parseColor("#447FB98A")
                            })
                            // Wind streak, drawn upwind of the blind blowing toward it
                            val upwind = Geo.destination(origin, wind.windFromDeg, 90.0)
                            val near = Geo.destination(origin, wind.windFromDeg, 35.0)
                            mv.overlays.add(Polyline(mv).apply {
                                setPoints(listOf(GeoPoint(upwind.lat, upwind.lon), GeoPoint(near.lat, near.lon)))
                                outlinePaint.color = AColor.parseColor("#B07A3E")
                                outlinePaint.strokeWidth = 4f
                            })
                        }
                    }
                    mv.invalidate()
                },
            )
            SmallFloatingActionButton(
                onClick = { lastKnownLocation(context)?.let { map?.controller?.animateTo(GeoPoint(it.lat, it.lon), 16.0, 600L) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            ) { Icon(Icons.Filled.MyLocation, "My location") }
        }

        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Long-press the map to add a spot", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FilledTonalButton(onClick = {
                        val here = lastKnownLocation(context) ?: map?.mapCenter?.let { LatLon(it.latitude, it.longitude) } ?: LatLon(39.5, -95.0)
                        editing = Spot(name = "", lat = here.lat, lon = here.lon)
                    }) { Text("Add here") }
                }
            }
            if (selected != null && wind != null) item {
                val advice = SpreadAdvisor.advise(selected.facingDeg, wind.windFromDeg, wind.windMph)
                SectionCard {
                    SectionTitle("Landing hole at ${selected.name}")
                    Text("Wind ${Geo.compassPoint(wind.windFromDeg)} ${wind.windMph.roundToInt()} mph. Blind faces ${Geo.compassPoint(selected.facingDeg)}.")
                    Text(advice.summary)
                    Text(
                        "Green ring on the map: hole about ${advice.holeDistanceYards} yards ${Geo.compassPoint(advice.holeBearingDeg)} of the blind. Birds should finish from the ${Geo.compassPoint(advice.birdsApproachFromDeg)}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(spots, key = { it.id }) { s ->
                SectionCard(Modifier.padding(0.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${s.kind.label} · ${s.quarry.label} · faces ${Geo.compassPoint(s.facingDeg)} · ${s.pressure.label} pressure",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = {
                            vm.selectSpot(s.id)
                            map?.controller?.animateTo(GeoPoint(s.lat, s.lon), 16.0, 600L)
                        }) { Text("Show") }
                        TextButton(onClick = { vm.selectSpot(s.id); onOpenForecast() }) { Text("Forecast") }
                        TextButton(onClick = { editing = s }) { Text("Edit") }
                    }
                    ScoutRow(counts.filter { it.spotId == s.id }, onLog = { counting = s })
                }
            }
            item { Box(Modifier.height(24.dp)) }
        }
    }

    counting?.let { spot ->
        LogCountDialog(spot.name, onDismiss = { counting = null }, onSave = { n, notes -> vm.logCount(spot.id, n, notes); counting = null })
    }

    editing?.let { spot ->
        SpotEditor(
            initial = spot,
            onDismiss = { editing = null },
            onSave = { vm.saveSpot(it); editing = null },
            onDelete = if (spot.id != 0L) ({ vm.deleteSpot(spot.id); editing = null }) else null,
        )
    }
}

@Composable
private fun SpotEditor(initial: Spot, onDismiss: () -> Unit, onSave: (Spot) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.kind) }
    var facing by remember { mutableStateOf(initial.facingDeg.toFloat()) }
    var quarry by remember { mutableStateOf(initial.quarry) }
    var pressure by remember { mutableStateOf(initial.pressure) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "New spot" else "Edit spot") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Picker("Type", SpotKind.entries, kind, { it.label }, { kind = it })
                Picker("Hunting for", Quarry.entries, quarry, { it.label }, { quarry = it })
                Picker("Hunting pressure", HuntingPressure.entries, pressure, { it.label }, { pressure = it })
                Text("Blind faces ${Geo.compassPoint(facing.toDouble())} (${facing.roundToInt()}°)")
                Slider(value = facing, onValueChange = { facing = (it / 5).roundToInt() * 5f }, valueRange = 0f..355f)
                OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                Text(
                    "%.5f, %.5f".format(initial.lat, initial.lon),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(initial.copy(name = name.trim(), kind = kind, facingDeg = facing.toDouble(), quarry = quarry, pressure = pressure, notes = notes))
                },
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = Palette.Cattail) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
