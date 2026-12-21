package app.greenhead.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.greenhead.android.GreenheadApp
import app.greenhead.android.data.FallMark
import app.greenhead.android.data.Harvest
import app.greenhead.android.data.Hunt
import app.greenhead.android.data.ScoutCount
import app.greenhead.android.data.Spot
import app.greenhead.android.data.Tally
import app.greenhead.android.data.tally
import app.greenhead.android.hunt.HuntNotifier
import app.greenhead.core.Forecast
import app.greenhead.core.HourlyWeather
import app.greenhead.core.MigrationRadar
import app.greenhead.core.PushDay
import app.greenhead.android.alerts.PushAlerts
import androidx.core.content.edit
import java.time.LocalDate
import app.greenhead.core.HuntScorer
import app.greenhead.core.LatLon
import app.greenhead.core.SessionScore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

sealed interface ForecastState {
    data object Idle : ForecastState
    data object Loading : ForecastState
    data class Ready(
        val scores: List<SessionScore>,
        val now: HourlyWeather?,
        val fetchedAt: Long,
        val fromCache: Boolean,
        val zone: ZoneId,
        val forecast: Forecast,
    ) : ForecastState
    data class Failed(val message: String) : ForecastState
}

sealed interface MigrationState {
    data object Loading : MigrationState
    data class Ready(val days: List<PushDay>, val fetchedAt: Long, val fromCache: Boolean) : MigrationState
    data class Failed(val message: String) : MigrationState
}

sealed interface WaterState {
    data object Idle : WaterState
    data object Loading : WaterState
    data class Ready(val places: List<app.greenhead.core.WaterPlace>, val fetchedAt: Long, val fromCache: Boolean) : WaterState
    data class Failed(val message: String) : WaterState
}

/** Per-spot inputs for the morning planner. */
data class PlannerInputs(val driveMin: Int = 30, val walkMin: Int = 10, val decoys: Int = 24)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as GreenheadApp
    private val db = app.db

    val spots: StateFlow<List<Spot>> = db.spots().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val activeHunt: StateFlow<Hunt?> = db.hunts().active().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val hunts: StateFlow<List<Hunt>> = db.hunts().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val harvests: StateFlow<List<Harvest>> = db.harvests().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val fallMarks: StateFlow<List<FallMark>> = activeHunt
        .flatMapLatest { db.fallMarks().forHunt(it?.id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val scoutCounts: StateFlow<List<ScoutCount>> = db.scouting().all().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun logCount(spotId: Long, count: Int, notes: String) = viewModelScope.launch {
        db.scouting().insert(ScoutCount(spotId = spotId, count = count, notes = notes, takenAt = System.currentTimeMillis()))
    }

    fun deleteCount(id: Long) = viewModelScope.launch { db.scouting().delete(id) }

    private val _selectedSpotId = MutableStateFlow<Long?>(null)
    val selectedSpotId = _selectedSpotId.asStateFlow()

    private val _learnTab = MutableStateFlow(0)
    val learnTab = _learnTab.asStateFlow()
    fun setLearnTab(i: Int) { _learnTab.value = i }

    private val _guideSpecies = MutableStateFlow<String?>(null)
    val guideSpecies = _guideSpecies.asStateFlow()
    fun openGuide(name: String?) { _guideSpecies.value = name }

    private val _forecast = MutableStateFlow<ForecastState>(ForecastState.Idle)
    val forecast = _forecast.asStateFlow()

    fun selectSpot(id: Long?) {
        _selectedSpotId.value = id
    }

    fun loadForecast(spot: Spot, force: Boolean = false) = viewModelScope.launch {
        _forecast.value = ForecastState.Loading
        _forecast.value = try {
            val result = app.weather.forecast(spot.latLon, maxAgeMs = if (force) 0 else 30 * 60 * 1000L)
            val f = result.forecast
            ForecastState.Ready(
                scores = HuntScorer.scoreWeek(f, spot.latLon, spot.quarry, spot.pressure),
                now = f.at(LocalDateTime.now(f.zone)),
                fetchedAt = result.fetchedAt,
                fromCache = result.fromCache,
                zone = f.zone,
                forecast = f,
            )
        } catch (e: Exception) {
            ForecastState.Failed(e.message ?: "Couldn't load the forecast")
        }
    }

    private val _migration = MutableStateFlow<MigrationState>(MigrationState.Loading)
    val migration = _migration.asStateFlow()

    fun loadMigration(spot: Spot, force: Boolean = false) = viewModelScope.launch {
        _migration.value = MigrationState.Loading
        _migration.value = try {
            val r = app.weather.migration(spot.latLon, maxAgeMs = if (force) 0 else 3 * 60 * 60 * 1000L)
            MigrationState.Ready(MigrationRadar.pushForecast(r.points, LocalDate.now()), r.fetchedAt, r.fromCache)
        } catch (e: Exception) {
            MigrationState.Failed(e.message ?: "Couldn't load the migration radar")
        }
    }

    private val _pushAlert = MutableStateFlow(PushAlerts.settings(app))
    val pushAlert = _pushAlert.asStateFlow()

    fun setPushAlert(spot: Spot, on: Boolean) {
        if (on) PushAlerts.enable(app, spot.name, spot.latLon) else PushAlerts.disable(app)
        _pushAlert.value = PushAlerts.settings(app)
    }

    private val _water = MutableStateFlow<WaterState>(WaterState.Idle)
    val water = _water.asStateFlow()

    fun findWater(center: LatLon, force: Boolean = false) = viewModelScope.launch {
        _water.value = WaterState.Loading
        _water.value = try {
            val r = app.weather.water(center, maxAgeMs = if (force) 0 else 7 * 24 * 60 * 60 * 1000L)
            WaterState.Ready(r.places, r.fetchedAt, r.fromCache)
        } catch (e: Exception) {
            WaterState.Failed(e.message ?: "Couldn't search for water")
        }
    }

    private val plannerPrefs = app.getSharedPreferences("planner", android.content.Context.MODE_PRIVATE)

    fun plannerInputs(spotId: Long) = PlannerInputs(
        plannerPrefs.getInt("drive_$spotId", 30),
        plannerPrefs.getInt("walk_$spotId", 10),
        plannerPrefs.getInt("decoys_$spotId", 24),
    )

    fun savePlannerInputs(spotId: Long, p: PlannerInputs) = plannerPrefs.edit {
        putInt("drive_$spotId", p.driveMin)
        putInt("walk_$spotId", p.walkMin)
        putInt("decoys_$spotId", p.decoys)
    }

    fun saveSpot(spot: Spot) = viewModelScope.launch {
        if (spot.id == 0L) _selectedSpotId.value = db.spots().insert(spot) else db.spots().update(spot)
    }

    fun deleteSpot(id: Long) = viewModelScope.launch {
        db.spots().delete(id)
        db.scouting().deleteForSpot(id)
        if (_selectedSpotId.value == id) _selectedSpotId.value = null
    }

    fun startHunt(spot: Spot?, here: LatLon?, dailyLimit: Int) = viewModelScope.launch {
        val loc = spot?.latLon ?: here ?: LatLon(0.0, 0.0)
        val hunt = Hunt(
            spotId = spot?.id,
            spotName = spot?.name ?: "Quick hunt",
            lat = loc.lat,
            lon = loc.lon,
            startedAt = System.currentTimeMillis(),
            dailyLimit = dailyLimit,
        )
        val id = db.hunts().insert(hunt)
        HuntNotifier.show(app, hunt.copy(id = id))
    }

    fun tally(hunt: Hunt, what: Tally, delta: Int) = viewModelScope.launch {
        db.hunts().tally(hunt.id, what, delta)
        db.hunts().activeNow()?.let { HuntNotifier.show(app, it) }
    }

    fun endHunt(hunt: Hunt) = viewModelScope.launch {
        db.hunts().update(hunt.copy(endedAt = System.currentTimeMillis()))
        HuntNotifier.cancel(app)
    }

    fun logHarvest(harvest: Harvest, countAsBagged: Boolean) = viewModelScope.launch {
        db.harvests().insert(harvest)
        val hunt = activeHunt.value
        if (countAsBagged && hunt != null) tally(hunt, Tally.BAGGED, 1)
    }

    fun deleteHarvest(id: Long) = viewModelScope.launch { db.harvests().delete(id) }

    fun markFall(point: LatLon) = viewModelScope.launch {
        db.fallMarks().insert(FallMark(huntId = activeHunt.value?.id, lat = point.lat, lon = point.lon, createdAt = System.currentTimeMillis()))
    }

    fun setFound(mark: FallMark, found: Boolean) = viewModelScope.launch { db.fallMarks().setFound(mark.id, found) }
    fun deleteMark(mark: FallMark) = viewModelScope.launch { db.fallMarks().delete(mark.id) }
}
