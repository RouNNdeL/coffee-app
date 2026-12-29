@file:UseSerializers(DaySerializer::class)
package coffee.app.data

import androidx.room.*
import coffee.core.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.time.LocalDate

val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** What a coffee is, however often it's bought. What's different every time belongs to the [Purchase]. Written as [Facts] does. [altitude] in metres, up to [altitudeTo] if it's a range. */
@Serializable @Entity data class Coffee(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String,
    val taste: List<String> = emptyList(), val process: String = "", /** What else was done to it, like "Co-fermented with jasmine". */ val processDetails: String = "", val country: String = "", val region: String = "", val farm: String = "",
    val variety: List<String> = emptyList(), val altitude: Int? = null, val altitudeTo: Int? = null, val roaster: String = "", val roastedFor: String = "",
    val decaf: Boolean = false, val score: Double? = null, /** The user's own words, never read from anywhere. */ val note: String = "",
    /** The main taste, picked by hand. Null: it goes by the notes. */ val wheel: TasteGroup? = null, /** Where notes belong on the flavor wheel. */ val placed: Map<String, TasteGroup> = emptyMap(),
) {
    /** Its taste words, each with its group if that's known. */
    val notes get() = taste.map { it to placed[it.lowercase()] }
    /** The colour of its card. Null: nobody said. */
    val main get() = wheel ?: TasteGroup.most(notes.mapNotNull { it.second }.ifEmpty { placed.values })
    /** What's bright on its wheel. */
    val lit get() = (notes.map { it.second } + main).filterNotNull().toSet()
    fun look(sites: Set<String>) = Look(name, roaster, country, process, variety, sites, processDetails)
    /** "Washed, co-fermented with jasmine", for the cards. */
    val processed get() = if (process.isEmpty() || processDetails.isEmpty()) process + processDetails else "$process, ${processDetails.inside()}"
    fun fact(i: Info): String = when (i) { Info.Name -> name; Info.Taste -> taste.joinToString().replaceFirstChar(Char::uppercase); Info.MainTaste -> main?.title.orEmpty(); Info.Process -> process; Info.ProcessDetails -> processDetails; Info.Country -> country; Info.Region -> region; Info.Farm -> farm; Info.Variety -> variety.joinToString()
        Info.Altitude -> listOfNotNull(altitude, altitudeTo).joinToString("-"); Info.Roaster -> roaster; Info.RoastedFor -> roastedFor; Info.Score -> score?.let(Facts::number).orEmpty(); Info.Decaf -> if (decaf) "Decaf" else ""; Info.Date, Info.Weight, Info.Price, Info.Harvest -> "" }
    /** Only what's missing, from what was [found]. A region of another country doesn't count. New notes can always be placed. */
    fun filled(found: Map<Info, String>): Coffee = Info.entries.fold(this) { c, i -> val x = found[i]
        if (x == null || i == Info.Name || c.fact(i).isNotEmpty() && !(i == Info.MainTaste && TasteGroup.placed(x).isNotEmpty()) || i == Info.Region && found[Info.Country].let { it != null && it != c.country }) c else c.with(i, x) }
    /** [v] as it was typed or read. What can't be the fact leaves it empty. */
    fun with(i: Info, v: String): Coffee { val x = Facts.fix(i, v, country).orEmpty(); fun parts(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return when (i) { Info.Name -> copy(name = v.trim()); Info.Taste -> copy(taste = parts(v).map { it.replaceFirstChar(Char::lowercase) }.distinct()); Info.MainTaste -> TasteGroup.placed(x).let { p -> if (p.isNotEmpty()) copy(placed = p + placed) else copy(wheel = TasteGroup.of(x).takeIf { it != copy(wheel = null).main }) }; Info.Process -> copy(process = x); Info.ProcessDetails -> copy(processDetails = x); Info.Country -> copy(country = x); Info.Region -> copy(region = x); Info.Farm -> copy(farm = v.trim()); Info.Variety -> copy(variety = parts(x))
            Info.Altitude -> Facts.metres(v).let { copy(altitude = it.firstOrNull(), altitudeTo = it.getOrNull(1)) }; Info.Roaster -> copy(roaster = v.trim()); Info.RoastedFor -> copy(roastedFor = x); Info.Score -> copy(score = x.toDoubleOrNull()); Info.Decaf -> copy(decaf = x.isNotEmpty()); Info.Date, Info.Weight, Info.Price, Info.Harvest -> this } }
}

/** One time a coffee was bought: [bags] equal ones with [tenths] in each. */
@Serializable @Entity(indices = [Index("coffeeId")],
    foreignKeys = [ForeignKey(Coffee::class, ["id"], ["coffeeId"], onDelete = ForeignKey.CASCADE)])
data class Purchase(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val coffeeId: Long = 0, val tenths: Int, val bags: Int = 1,
    val roasted: LocalDate? = null, val bought: LocalDate? = null, /** For one bag. */ val price: Price? = null, val shop: String = "", val harvest: String = "", /** Where it was read. */ val website: String = "",
) {
    /** [text]: "18.50 EUR", or empty for none. */
    fun priced(text: String, today: LocalDate): Purchase { val d = bought ?: today; return copy(price = price?.with(text, d) ?: Price.of(text, d)) }
    /** Another day has another exchange rate. */
    fun on(day: LocalDate) = copy(bought = day, price = price?.let { if (it.day == day.toEpochDay()) it else it.copy(day = day.toEpochDay(), to = "", rate = 0.0) })
    fun harvested(v: String) = copy(harvest = Facts.fix(Info.Harvest, v) ?: v.trim())
}

/** With its bags, both from the same moment. */
data class Bagged(@Embedded val purchase: Purchase, @Relation(parentColumn = "id", entityColumn = "purchaseId") val bags: List<BagRow>)

/** One bag in the kitchen, as it was bought or split off one. */
@Serializable @Entity(indices = [Index("purchaseId"), Index("tag", unique = true)],
    foreignKeys = [ForeignKey(Purchase::class, ["id"], ["purchaseId"], onDelete = ForeignKey.CASCADE)])
data class BagRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0, val purchaseId: Long, val startTenths: Int, val usedTenths: Int = 0,
    val frozen: LocalDate? = null, val thawed: LocalDate? = null, val emptied: LocalDate? = null,
    val tag: String? = null, val lastUsed: Long = 0,
) { fun bag(p: Purchase) = Bag(id, p.coffeeId, startTenths, usedTenths, p.roasted, frozen, thawed, emptied, tag, lastUsed, p.id) }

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
    /** What the [Person] who made it thinks. */ val rating: Rating? = null, /** Ids of [TasteWord]. */ val words: List<Long> = emptyList(), val note: String = "", val by: Long = Person.FIRST,
)

/** What someone else who had a brew thinks of it. */
@Serializable @Entity(primaryKeys = ["brewId", "person"], foreignKeys = [ForeignKey(BrewRow::class, ["id"], ["brewId"], onDelete = ForeignKey.CASCADE)])
data class Review(val brewId: Long, val person: Long, val rating: Rating, val words: List<Long> = emptyList(), val note: String = "")

/** Whether [person] would buy this coffee again. It's about the coffee, a brew's rating is about the brew. */
@Serializable @Entity(primaryKeys = ["coffeeId", "person"], foreignKeys = [ForeignKey(Coffee::class, ["id"], ["coffeeId"], onDelete = ForeignKey.CASCADE)])
data class Opinion(val coffeeId: Long, val person: Long, val again: Again)

/** Someone in the household, with what's set for them on whichever phone they use. The first one is there from the start and has no [name] until there's a server. */
@Serializable @Entity data class Person(@PrimaryKey val id: Long, val name: String = "", val motion: Boolean = true, val reminderMin: Int? = 10, val everyone: Boolean = true) { companion object { const val FIRST = 1L } }

/** Which bag gave how much to a brew. [finished]: it was empty after that. */
@Serializable @Entity(primaryKeys = ["brewId", "bagId"], indices = [Index("bagId")], foreignKeys = [
    ForeignKey(BrewRow::class, ["id"], ["brewId"], onDelete = ForeignKey.CASCADE), ForeignKey(BagRow::class, ["id"], ["bagId"], onDelete = ForeignKey.CASCADE)])
data class DrawRow(val brewId: Long, val bagId: Long, val tenths: Int, val finished: Boolean)

/** What the devices said during a brew. Not part of the [Library]: it's long, and only read for one brew. */
@Serializable @Entity(foreignKeys = [ForeignKey(BrewRow::class, ["id"], ["brewId"], onDelete = ForeignKey.CASCADE)])
data class RecordRow(@PrimaryKey val brewId: Long, val record: Record)

@Serializable @Entity data class ProfileRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val pours: List<Pour>, val position: Int)
@Serializable @Entity data class SettingRow(@PrimaryKey val name: String, val value: String)

class Converters {
    @TypeConverter fun day(v: Long?) = v?.let(LocalDate::ofEpochDay)
    @TypeConverter fun day(v: LocalDate?) = v?.toEpochDay()
    @TypeConverter fun placed(v: String) = json.decodeFromString<Map<String, TasteGroup>>(v)
    @TypeConverter fun placed(v: Map<String, TasteGroup>) = json.encodeToString(v)
    @TypeConverter fun profile(v: String) = json.decodeFromString<Profile>(v)
    @TypeConverter fun profile(v: Profile) = json.encodeToString(Profile.serializer(), v)
    @TypeConverter fun record(v: String) = json.decodeFromString<Record>(v)
    @TypeConverter fun record(v: Record) = json.encodeToString(Record.serializer(), v)
    @TypeConverter fun price(v: String?) = v?.let { json.decodeFromString<Price>(it) }
    @TypeConverter fun price(v: Price?) = v?.let { json.encodeToString(Price.serializer(), it) }
    @TypeConverter fun pours(v: String) = json.decodeFromString(ListSerializer(Pour.serializer()), v)
    @TypeConverter fun pours(v: List<Pour>) = json.encodeToString(ListSerializer(Pour.serializer()), v)
    @TypeConverter fun poured(v: String) = json.decodeFromString(ListSerializer(Poured.serializer()), v)
    @TypeConverter fun poured(v: List<Poured>) = json.encodeToString(ListSerializer(Poured.serializer()), v)
    @TypeConverter fun words(v: String) = json.decodeFromString(ListSerializer(String.serializer()), v)
    @TypeConverter fun ids(v: String) = json.decodeFromString(ListSerializer(Long.serializer()), v)
    @TypeConverter fun ids(v: List<Long>) = json.encodeToString(ListSerializer(Long.serializer()), v)
    @TypeConverter fun words(v: List<String>) = json.encodeToString(ListSerializer(String.serializer()), v)
}

@Dao interface Rows {
    @Query("select * from Coffee") fun coffees(): Flow<List<Coffee>>
    @Transaction @Query("select * from Purchase") fun bagged(): Flow<List<Bagged>>
    @Query("select * from Purchase") fun purchases(): Flow<List<Purchase>>
    @Query("select * from BagRow") fun bags(): Flow<List<BagRow>>
    @Query("select * from BrewRow order by at desc") fun brews(): Flow<List<BrewRow>>
    @Query("select * from ProfileRow order by position, id") fun profiles(): Flow<List<ProfileRow>>
    @Query("select * from TasteWord order by position, id") fun words(): Flow<List<TasteWord>>
    @Query("select * from SettingRow") fun settings(): Flow<List<SettingRow>>
    @Query("select * from Person") fun people(): Flow<List<Person>>
    @Query("select * from Review order by brewId, person") fun reviews(): Flow<List<Review>>

    @Query("select * from DrawRow") fun drawn(): Flow<List<DrawRow>>
    @Query("select * from DrawRow") suspend fun draws(): List<DrawRow>
    @Query("delete from DrawRow") suspend fun dropDraws()
    @Query("select * from RecordRow order by brewId") suspend fun records(): List<RecordRow>
    @Query("select * from RecordRow where brewId = :id") suspend fun record(id: Long): RecordRow?
    @Query("select * from DrawRow where brewId = :id") suspend fun draws(id: Long): List<DrawRow>
    @Query("delete from DrawRow where brewId = :id") suspend fun dropDraws(id: Long)
    @Query("delete from BrewRow where id = :id") suspend fun dropBrew(id: Long)
    @Query("delete from BrewRow") suspend fun dropBrews()
    @Query("delete from BagRow") suspend fun dropBags()
    @Query("delete from BagRow where id = :id") suspend fun dropBag(id: Long)
    @Query("delete from Purchase") suspend fun dropPurchases()
    @Query("delete from Coffee") suspend fun dropCoffees()
    @Query("delete from Coffee where id = :id") suspend fun dropCoffee(id: Long)
    @Query("delete from Purchase where id = :id") suspend fun dropPurchase(id: Long)
    @Query("update Purchase set coffeeId = :to where coffeeId = :from") suspend fun movePurchases(from: Long, to: Long)
    @Query("update BrewRow set coffeeId = :to where coffeeId = :from") suspend fun moveBrews(from: Long, to: Long)
    @Query("delete from ProfileRow") suspend fun dropProfiles()
    @Query("delete from TasteWord") suspend fun dropWords()
    @Query("delete from SettingRow where name = :name") suspend fun dropSetting(name: String)
    @Query("delete from Person") suspend fun dropPeople()
    @Query("delete from Review where brewId = :brew and person = :person") suspend fun dropReview(brew: Long, person: Long)

    @Query("select * from Purchase where id = :id") suspend fun purchase(id: Long): Purchase?
    @Query("select * from BagRow where id = :id") suspend fun bag(id: Long): BagRow?
    @Query("select * from BagRow where tag = :tag") suspend fun tagged(tag: String): BagRow?
    @Query("select * from Coffee where name = :name collate nocase limit 1") suspend fun named(name: String): Coffee?
    @Query("select * from Coffee where id = :id") suspend fun coffee(id: Long): Coffee?
    @Query("select * from BrewRow where id = :id") suspend fun brew(id: Long): BrewRow?
    @Query("select * from Review where brewId = :brew and person = :person") suspend fun review(brew: Long, person: Long): Review?
    @Query("select value from SettingRow where name = :name") suspend fun setting(name: String): String?
    @Query("select id from BrewRow where mixed is not null order by at desc limit 1") suspend fun mixedLast(): Long?
    @Query("select * from ProfileRow where id = :id") suspend fun profile(id: Long): ProfileRow?
    @Query("select count(*) from ProfileRow") suspend fun profileCount(): Int

    @Insert suspend fun add(c: Coffee): Long
    @Insert suspend fun add(p: Purchase): Long
    @Insert suspend fun add(b: BagRow): Long
    @Insert suspend fun add(b: BrewRow): Long
    @Insert suspend fun add(d: List<DrawRow>)
    @Insert suspend fun add(r: RecordRow)
    @Insert suspend fun add(p: ProfileRow): Long
    @Update suspend fun set(c: Coffee)
    @Update suspend fun set(p: Purchase)
    @Update suspend fun set(b: BagRow)
    @Update suspend fun set(b: BrewRow)
    @Update suspend fun set(p: ProfileRow)
    @Upsert suspend fun set(s: SettingRow)
    @Upsert suspend fun set(p: Person)
    @Upsert suspend fun set(r: Review)
    @Upsert suspend fun set(o: Opinion)
    @Query("select * from Opinion order by coffeeId, person") fun opinions(): Flow<List<Opinion>>
    @Query("delete from Opinion where coffeeId = :coffee and person = :person") suspend fun dropOpinion(coffee: Long, person: Long)
    /** How many bags of it aren't empty. */
    @Query("select count(*) from BagRow join Purchase on Purchase.id = purchaseId where coffeeId = :coffee and emptied is null") suspend fun full(coffee: Long): Int
    @Upsert suspend fun set(w: List<TasteWord>)
    @Query("delete from ProfileRow where id = :id") suspend fun dropProfile(id: Long)
}

/** Until 1.0 another version starts empty, nothing is converted. */
@Database(entities = [Coffee::class, Purchase::class, BagRow::class, BrewRow::class, DrawRow::class, RecordRow::class, ProfileRow::class, SettingRow::class, TasteWord::class, Person::class, Review::class, Opinion::class], version = 14, exportSchema = false)
@TypeConverters(Converters::class)
abstract class Db : RoomDatabase() { abstract fun rows(): Rows }
