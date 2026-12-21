package app.greenhead.android.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import app.greenhead.core.HuntingPressure
import app.greenhead.core.LatLon
import app.greenhead.core.Quarry
import kotlinx.coroutines.flow.Flow

enum class SpotKind(val label: String) { BLIND("Blind"), LAYOUT("Layout field"), PIT("Pit"), BOAT("Boat"), OTHER("Other") }

enum class Sex(val label: String) { DRAKE("Drake / Gander"), HEN("Hen"), UNKNOWN("Unknown") }

@Entity(tableName = "spots")
data class Spot(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lat: Double,
    val lon: Double,
    val kind: SpotKind = SpotKind.BLIND,
    /** Direction the hunter faces from the blind, degrees true. */
    val facingDeg: Double = 0.0,
    val quarry: Quarry = Quarry.DUCKS,
    val pressure: HuntingPressure = HuntingPressure.MEDIUM,
    val notes: String = "",
) {
    val latLon get() = LatLon(lat, lon)
}

@Entity(tableName = "hunts")
data class Hunt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val spotId: Long?,
    val spotName: String,
    val lat: Double,
    val lon: Double,
    val startedAt: Long,
    val endedAt: Long? = null,
    val seen: Int = 0,
    val worked: Int = 0,
    val bagged: Int = 0,
    val dailyLimit: Int = 6,
    val notes: String = "",
)

@Entity(tableName = "harvests")
data class Harvest(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val huntId: Long?,
    val species: String,
    val sex: Sex,
    val takenAt: Long,
    val bandNumber: String = "",
    val spotName: String = "",
    val notes: String = "",
)

@Entity(tableName = "fall_marks")
data class FallMark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val huntId: Long?,
    val lat: Double,
    val lon: Double,
    val createdAt: Long,
    val found: Boolean = false,
)

@Entity(tableName = "weather_cache")
data class WeatherCache(
    @PrimaryKey val key: String,
    val json: String,
    val fetchedAt: Long,
)

class Converters {
    @TypeConverter fun kind(v: SpotKind): String = v.name
    @TypeConverter fun kind(v: String): SpotKind = SpotKind.valueOf(v)
    @TypeConverter fun quarry(v: Quarry): String = v.name
    @TypeConverter fun quarry(v: String): Quarry = Quarry.valueOf(v)
    @TypeConverter fun pressure(v: HuntingPressure): String = v.name
    @TypeConverter fun pressure(v: String): HuntingPressure = HuntingPressure.valueOf(v)
    @TypeConverter fun sex(v: Sex): String = v.name
    @TypeConverter fun sex(v: String): Sex = Sex.valueOf(v)
}

@Dao
interface SpotDao {
    @Query("SELECT * FROM spots ORDER BY name") fun all(): Flow<List<Spot>>
    @Query("SELECT * FROM spots WHERE id = :id") suspend fun get(id: Long): Spot?
    @Insert suspend fun insert(spot: Spot): Long
    @Update suspend fun update(spot: Spot)
    @Query("DELETE FROM spots WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface HuntDao {
    @Query("SELECT * FROM hunts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1") fun active(): Flow<Hunt?>
    @Query("SELECT * FROM hunts WHERE endedAt IS NULL ORDER BY startedAt DESC LIMIT 1") suspend fun activeNow(): Hunt?
    @Query("SELECT * FROM hunts ORDER BY startedAt DESC") fun all(): Flow<List<Hunt>>
    @Insert suspend fun insert(hunt: Hunt): Long
    @Update suspend fun update(hunt: Hunt)
    @Query("UPDATE hunts SET seen = MAX(0, seen + :d) WHERE id = :id") suspend fun addSeen(id: Long, d: Int)
    @Query("UPDATE hunts SET worked = MAX(0, worked + :d) WHERE id = :id") suspend fun addWorked(id: Long, d: Int)
    @Query("UPDATE hunts SET bagged = MAX(0, bagged + :d) WHERE id = :id") suspend fun addBagged(id: Long, d: Int)
}

enum class Tally { SEEN, WORKED, BAGGED }

/** Atomic counter change, so quick taps (or a tap on the lock screen) never overwrite each other. */
suspend fun HuntDao.tally(id: Long, what: Tally, delta: Int) = when (what) {
    Tally.SEEN -> addSeen(id, delta)
    Tally.WORKED -> addWorked(id, delta)
    Tally.BAGGED -> addBagged(id, delta)
}

@Dao
interface HarvestDao {
    @Query("SELECT * FROM harvests ORDER BY takenAt DESC") fun all(): Flow<List<Harvest>>
    @Insert suspend fun insert(h: Harvest): Long
    @Query("DELETE FROM harvests WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface FallMarkDao {
    @Query("SELECT * FROM fall_marks WHERE huntId IS :huntId ORDER BY createdAt") fun forHunt(huntId: Long?): Flow<List<FallMark>>
    @Insert suspend fun insert(m: FallMark): Long
    @Query("UPDATE fall_marks SET found = :found WHERE id = :id") suspend fun setFound(id: Long, found: Boolean)
    @Query("DELETE FROM fall_marks WHERE id = :id") suspend fun delete(id: Long)
}

/** A scouting count: how many birds were using a spot, for tracking trends over days. */
@Entity(tableName = "scout_counts")
data class ScoutCount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val spotId: Long,
    val count: Int,
    val notes: String = "",
    val takenAt: Long,
)

@Dao
interface ScoutDao {
    @Query("SELECT * FROM scout_counts ORDER BY takenAt DESC") fun all(): Flow<List<ScoutCount>>
    @Insert suspend fun insert(c: ScoutCount): Long
    @Query("DELETE FROM scout_counts WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM scout_counts WHERE spotId = :spotId") suspend fun deleteForSpot(spotId: Long)
}

@Dao
interface WeatherDao {
    @Query("SELECT * FROM weather_cache WHERE `key` = :key") suspend fun get(key: String): WeatherCache?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(c: WeatherCache)
}

@Database(
    entities = [Spot::class, Hunt::class, Harvest::class, FallMark::class, WeatherCache::class, ScoutCount::class],
    version = 2,
    exportSchema = true,
    // Version 2 only adds the scout_counts table, so Room can migrate it automatically and keep everyone's data.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class GreenheadDatabase : RoomDatabase() {
    abstract fun spots(): SpotDao
    abstract fun hunts(): HuntDao
    abstract fun harvests(): HarvestDao
    abstract fun fallMarks(): FallMarkDao
    abstract fun weather(): WeatherDao
    abstract fun scouting(): ScoutDao

    companion object {
        fun create(context: Context) =
            Room.databaseBuilder(context, GreenheadDatabase::class.java, "greenhead.db").build()
    }
}
