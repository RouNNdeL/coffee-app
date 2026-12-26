@file:UseSerializers(DaySerializer::class)
package coffee.app.data

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import coffee.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** What a coffee is, whatever the bag. Roast date and weight belong to the bags. Written as [Facts] does. [altitude] in metres, up to [altitudeTo] if it's a range. */
@Serializable @Entity data class Coffee(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String,
    val taste: List<String> = emptyList(), val process: String = "", val country: String = "", val region: String = "", val farm: String = "",
    val variety: List<String> = emptyList(), val altitude: Int? = null, val altitudeTo: Int? = null, val harvest: String = "", val roaster: String = "", val roastedFor: String = "",
    val decaf: Boolean = false, val score: Double? = null, /** Where it was read. */ @ColumnInfo(defaultValue = "") val website: String = "",
) {
    fun fact(i: Info): String = when (i) { Info.Name -> name; Info.Taste -> taste.joinToString().replaceFirstChar(Char::uppercase); Info.Process -> process; Info.Country -> country; Info.Region -> region; Info.Farm -> farm; Info.Variety -> variety.joinToString()
        Info.Altitude -> listOfNotNull(altitude, altitudeTo).joinToString("-"); Info.Harvest -> harvest; Info.Roaster -> roaster; Info.RoastedFor -> roastedFor; Info.Score -> score?.let(Facts::number).orEmpty(); Info.Decaf -> if (decaf) "Decaf" else ""; Info.Date, Info.Weight -> "" }
    /** [v] as it was typed or read. What can't be the fact leaves it empty. */
    fun with(i: Info, v: String): Coffee { val x = Facts.fix(i, v, country).orEmpty(); fun parts(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return when (i) { Info.Name -> copy(name = v.trim()); Info.Taste -> copy(taste = parts(v).map { it.replaceFirstChar(Char::lowercase) }.distinct()); Info.Process -> copy(process = x); Info.Country -> copy(country = x); Info.Region -> copy(region = x); Info.Farm -> copy(farm = v.trim()); Info.Variety -> copy(variety = parts(x))
            Info.Altitude -> Facts.metres(v).let { copy(altitude = it.firstOrNull(), altitudeTo = it.getOrNull(1)) }; Info.Harvest -> copy(harvest = x.ifEmpty { v.trim() }); Info.Roaster -> copy(roaster = v.trim()); Info.RoastedFor -> copy(roastedFor = x); Info.Score -> copy(score = x.toDoubleOrNull()); Info.Decaf -> copy(decaf = x.isNotEmpty()); Info.Date, Info.Weight -> this } }
    companion object {
        private val OLD = mapOf(Info.Country to "country", Info.Taste to "taste", Info.Process to "process", Info.Region to "region", Info.Farm to "farm", Info.Variety to "variety", Info.Altitude to "altitude", Info.Harvest to "harvest", Info.Roaster to "roaster", Info.RoastedFor to "roastedFor", Info.Score to "score")
        /** Until version 2 every fact was text, in any language. */
        fun old(id: Long, name: String, decaf: Boolean, text: (String) -> String?) = OLD.entries.fold(Coffee(id, name, decaf = decaf)) { c, (i, k) -> c.with(i, text(k).orEmpty()) }
    }
}

@Serializable @Entity(indices = [Index("coffeeId"), Index("tag", unique = true)],
    foreignKeys = [ForeignKey(Coffee::class, ["id"], ["coffeeId"], onDelete = ForeignKey.CASCADE)])
data class BagRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val coffeeId: Long, val startTenths: Int, val usedTenths: Int = 0,
    val roasted: LocalDate? = null, val frozen: LocalDate? = null, val thawed: LocalDate? = null, val emptied: LocalDate? = null,
    val tag: String? = null, val lastUsed: Long = 0,
) { fun bag() = Bag(id, coffeeId, startTenths, usedTenths, roasted, frozen, thawed, emptied, tag, lastUsed) }

/** A finished brew. It keeps its own copy of the profile. Wanted: [strength], [target]. Measured, or null: [mixed], [kettle]. */
@Serializable @Entity(indices = [Index("coffeeId"), Index("at")],
    foreignKeys = [ForeignKey(Coffee::class, ["id"], ["coffeeId"], onDelete = ForeignKey.CASCADE)])
data class BrewRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val coffeeId: Long, val at: Long,
    val brewer: Brewer, val grinder: Grinder, val grind: Int, val profile: Profile,
    val dose: Int, val purge: Int, val ground: Int?,
    val strength: Int, val mixed: Int?, val leftover: Boolean, val target: Int, val kettle: Int?,
    val seconds: Double, val tenths: Int, val atLeast: Boolean, val pours: List<Poured>,
    val ageDays: Int?, val wasFrozen: Boolean,
    val rating: Rating? = null, val words: List<String> = emptyList(), val note: String = "",
)

/** Which bag gave how much to a brew. [finished]: it was empty after that. */
@Serializable @Entity(primaryKeys = ["brewId", "bagId"], indices = [Index("bagId")], foreignKeys = [
    ForeignKey(BrewRow::class, ["id"], ["brewId"], onDelete = ForeignKey.CASCADE), ForeignKey(BagRow::class, ["id"], ["bagId"], onDelete = ForeignKey.CASCADE)])
data class DrawRow(val brewId: Long, val bagId: Long, val tenths: Int, val finished: Boolean)

@Serializable @Entity data class ProfileRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val pours: List<Pour>, val position: Int)
@Serializable @Entity data class SettingRow(@PrimaryKey val name: String, val value: String)

class Converters {
    @TypeConverter fun day(v: Long?) = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun day(v: LocalDate?) = v?.toEpochDay()
    @TypeConverter fun profile(v: String) = json.decodeFromString<Profile>(v)
    @TypeConverter fun profile(v: Profile) = json.encodeToString(Profile.serializer(), v)
    @TypeConverter fun pours(v: String) = json.decodeFromString(ListSerializer(Pour.serializer()), v)
    @TypeConverter fun pours(v: List<Pour>) = json.encodeToString(ListSerializer(Pour.serializer()), v)
    @TypeConverter fun poured(v: String) = json.decodeFromString(ListSerializer(Poured.serializer()), v)
    @TypeConverter fun poured(v: List<Poured>) = json.encodeToString(ListSerializer(Poured.serializer()), v)
    @TypeConverter fun words(v: String) = json.decodeFromString(ListSerializer(String.serializer()), v)
    @TypeConverter fun words(v: List<String>) = json.encodeToString(ListSerializer(String.serializer()), v)
}

@Dao interface Rows {
    @Query("select * from Coffee") fun coffees(): Flow<List<Coffee>>
    @Query("select * from BagRow") fun bags(): Flow<List<BagRow>>
    @Query("select * from BrewRow order by at desc") fun brews(): Flow<List<BrewRow>>
    @Query("select * from ProfileRow order by position, id") fun profiles(): Flow<List<ProfileRow>>
    @Query("select * from SettingRow") fun settings(): Flow<List<SettingRow>>

    @Query("select * from DrawRow") suspend fun draws(): List<DrawRow>
    @Query("delete from DrawRow") suspend fun dropDraws()
    @Query("select * from DrawRow where brewId = :id") suspend fun draws(id: Long): List<DrawRow>
    @Query("delete from DrawRow where brewId = :id") suspend fun dropDraws(id: Long)
    @Query("delete from BrewRow where id = :id") suspend fun dropBrew(id: Long)
    @Query("delete from BrewRow") suspend fun dropBrews()
    @Query("delete from BagRow") suspend fun dropBags()
    @Query("delete from Coffee") suspend fun dropCoffees()
    @Query("delete from ProfileRow") suspend fun dropProfiles()
    @Query("delete from SettingRow") suspend fun dropSettings()

    @Query("select * from BagRow where id = :id") suspend fun bag(id: Long): BagRow?
    @Query("select * from BagRow where tag = :tag") suspend fun tagged(tag: String): BagRow?
    @Query("select * from Coffee where name = :name collate nocase limit 1") suspend fun named(name: String): Coffee?
    @Query("select * from Coffee where id = :id") suspend fun coffee(id: Long): Coffee?
    @Query("select * from BrewRow where id = :id") suspend fun brew(id: Long): BrewRow?
    @Query("select id from BrewRow where mixed is not null order by at desc limit 1") suspend fun mixedLast(): Long?
    @Query("select * from ProfileRow where id = :id") suspend fun profile(id: Long): ProfileRow?
    @Query("select count(*) from ProfileRow") suspend fun profileCount(): Int

    @Insert suspend fun add(c: Coffee): Long
    @Insert suspend fun add(b: BagRow): Long
    @Insert suspend fun add(b: BrewRow): Long
    @Insert suspend fun add(d: List<DrawRow>)
    @Insert suspend fun add(p: ProfileRow): Long
    @Update suspend fun set(c: Coffee)
    @Update suspend fun set(b: BagRow)
    @Update suspend fun set(b: BrewRow)
    @Update suspend fun set(p: ProfileRow)
    @Upsert suspend fun set(s: SettingRow)
    @Query("delete from ProfileRow where id = :id") suspend fun dropProfile(id: Long)
}

@Database(entities = [Coffee::class, BagRow::class, BrewRow::class, DrawRow::class, ProfileRow::class, SettingRow::class], version = 4, autoMigrations = [AutoMigration(1, 2), AutoMigration(3, 4)])
@TypeConverters(Converters::class)
abstract class Db : RoomDatabase() { abstract fun rows(): Rows }

/** Facts become lists and numbers. */
object StructuredFacts : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val all = db.query("select * from Coffee").use { q -> buildList { while (q.moveToNext()) { fun s(k: String): String? { return q.getString(q.getColumnIndexOrThrow(k)) }; add(Coffee.old(q.getLong(q.getColumnIndexOrThrow("id")), s("name").orEmpty(), s("decaf") == "1", ::s)) } } }
        db.execSQL("create table `new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `taste` TEXT NOT NULL, `process` TEXT NOT NULL, `country` TEXT NOT NULL, `region` TEXT NOT NULL, `farm` TEXT NOT NULL, `variety` TEXT NOT NULL, `altitude` INTEGER, `altitudeTo` INTEGER, `harvest` TEXT NOT NULL, `roaster` TEXT NOT NULL, `roastedFor` TEXT NOT NULL, `decaf` INTEGER NOT NULL, `score` REAL)")
        val c = Converters(); all.forEach { x -> db.execSQL("insert into `new` values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", arrayOf<Any?>(x.id, x.name, c.words(x.taste), x.process, x.country, x.region, x.farm, c.words(x.variety), x.altitude, x.altitudeTo, x.harvest, x.roaster, x.roastedFor, if (x.decaf) 1 else 0, x.score)) }
        db.execSQL("drop table Coffee"); db.execSQL("alter table `new` rename to Coffee")
    }
}
