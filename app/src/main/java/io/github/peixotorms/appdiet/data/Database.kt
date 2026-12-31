package io.github.peixotorms.appdiet.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Report
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

private const val NUTRIENT_COLUMNS =
    "kcal REAL NOT NULL, fat REAL NOT NULL, sat_fat REAL NOT NULL, carbs REAL NOT NULL, " +
        "sugar REAL NOT NULL, fiber REAL NOT NULL, protein REAL NOT NULL, salt REAL NOT NULL"

/**
 * The SQLite file. Dates are days since 1970, nutrients are per 100 g/ml in `foods` and for the whole amount in
 * `entries`. Profile, targets and settings are JSON values in `settings`.
 *
 * An update of the app keeps this file. A new table or column needs a higher version here and an ALTER TABLE in
 * [onUpgrade], never a DROP TABLE, so that everything logged so far stays.
 */
class Database(context: Context) : SQLiteOpenHelper(context, "diet.db", null, 2) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE foods(
                id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, brand TEXT NOT NULL, barcode TEXT NOT NULL,
                category TEXT NOT NULL, unit TEXT NOT NULL, $NUTRIENT_COLUMNS, serving REAL, package_size REAL,
                ingredients TEXT NOT NULL, concerns TEXT NOT NULL, points INTEGER, reason TEXT NOT NULL,
                source TEXT NOT NULL, rating INTEGER NOT NULL, piece REAL)""",
        )
        db.execSQL(
            """CREATE TABLE entries(
                id INTEGER PRIMARY KEY AUTOINCREMENT, food_id INTEGER REFERENCES foods(id) ON DELETE SET NULL,
                name TEXT NOT NULL, brand TEXT NOT NULL, day INTEGER NOT NULL, amount REAL NOT NULL, unit TEXT NOT NULL,
                $NUTRIENT_COLUMNS, points INTEGER)""",
        )
        db.execSQL("CREATE INDEX entries_day ON entries(day)")
        db.execSQL("CREATE INDEX entries_food ON entries(food_id)")
        db.execSQL("CREATE TABLE weights(day INTEGER PRIMARY KEY, kg REAL NOT NULL)")
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE foods ADD COLUMN piece REAL")
            // The swaps of versions before 1.4.0, which the report replaces.
            db.execSQL("DELETE FROM settings WHERE key = 'advice'")
        }
    }

    fun load(): AppData = AppData(
        profile = setting("profile")?.let(::profileFrom),
        savedTargets = setting("targets")?.let(::targetsFrom),
        foods = query("SELECT * FROM foods ORDER BY name COLLATE NOCASE") { it.food() },
        entries = query("SELECT * FROM entries ORDER BY day, id") { it.entry() },
        loggedWeights = weights(),
        report = setting("report")?.let(::reportFrom),
    )

    fun <T> transaction(block: () -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        try {
            return block().also { db.setTransactionSuccessful() }
        } finally {
            db.endTransaction()
        }
    }

    // Foods

    fun foods(): List<Food> = query("SELECT * FROM foods") { it.food() }

    /** Inserts when the id is 0. Returns the id. */
    fun saveFood(food: Food): Long {
        val values = ContentValues().apply {
            put("name", food.name)
            put("brand", food.brand)
            put("barcode", food.barcode)
            put("category", food.category)
            put("unit", food.unit)
            put(food.per100)
            put("serving", food.serving)
            put("package_size", food.packageSize)
            put("ingredients", food.ingredients)
            put("concerns", concernsJson(food.concerns).toString())
            put("points", food.points)
            put("reason", food.reason)
            put("source", food.source.name)
            put("rating", food.rating)
            put("piece", food.piece)
        }
        if (food.id == 0L) return writableDatabase.insertOrThrow("foods", null, values)
        writableDatabase.update("foods", values, "id = ?", arrayOf(food.id.toString()))
        return food.id
    }

    /** Recalculates everything eaten of this food from its current values. */
    fun correctEntries(food: Food) = transaction {
        query("SELECT * FROM entries WHERE food_id = ${food.id}") { it.entry() }.forEach { saveEntry(it.of(food)) }
    }

    /** The diary keeps what was eaten, only without the link to the food. */
    fun deleteFood(id: Long) {
        writableDatabase.delete("foods", "id = ?", arrayOf(id.toString()))
    }

    // Diary

    fun saveEntry(entry: Entry): Long {
        val values = ContentValues().apply {
            put("food_id", entry.foodId)
            put("name", entry.name)
            put("brand", entry.brand)
            put("day", entry.date.toEpochDay())
            put("amount", entry.amount)
            put("unit", entry.unit)
            put(entry.nutrients)
            put("points", entry.points)
        }
        if (entry.id == 0L) return writableDatabase.insertOrThrow("entries", null, values)
        writableDatabase.update("entries", values, "id = ?", arrayOf(entry.id.toString()))
        return entry.id
    }

    fun deleteEntry(id: Long) {
        writableDatabase.delete("entries", "id = ?", arrayOf(id.toString()))
    }

    fun weights(): List<Weight> = query("SELECT * FROM weights ORDER BY day") { Weight(it.day(), it.double("kg")) }

    fun saveWeight(weight: Weight) {
        val values = ContentValues().apply {
            put("day", weight.date.toEpochDay())
            put("kg", weight.kg)
        }
        writableDatabase.insertWithOnConflict("weights", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteWeight(date: LocalDate) {
        writableDatabase.delete("weights", "day = ?", arrayOf(date.toEpochDay().toString()))
    }

    // Settings

    fun saveProfile(p: Profile) = saveSetting("profile", p.toJson())

    fun saveTargets(t: Targets) = saveSetting("targets", t.toJson())

    fun saveReport(r: Report) = saveSetting("report", r.toJson())

    fun saveAiSettings(s: AiSettings) = saveSetting(
        "ai",
        JSONObject().put("endpoint", s.endpoint).put("format", s.format.name).put("model", s.model)
            .put("effort", s.effort).put("key", Secrets.encrypt(s.apiKey)),
    )

    fun aiSettings(): AiSettings = setting("ai")?.let { j ->
        AiSettings(
            endpoint = j.getString("endpoint"),
            format = ApiFormat.valueOf(j.getString("format")),
            apiKey = Secrets.decrypt(j.getString("key")),
            model = j.getString("model"),
            effort = j.getString("effort"),
        )
    } ?: AiSettings()

    /**
     * Brings a backup in, all or nothing. With [overwrite] the phone is emptied first. Otherwise everything on the phone
     * stays as it is, and only the days, foods, weights and settings it does not have are added.
     */
    fun restore(backup: Backup, overwrite: Boolean): Restored = transaction {
        val ai = restoredAi(aiSettings(), backup.ai, overwrite)
        if (overwrite) listOf("entries", "foods", "weights", "settings").forEach { writableDatabase.delete(it, null, null) }
        val phone = load()
        val known = knownFoods(backup.foods, phone.foods)
        val ids = backup.foods.associate { it.id to (known[it.id] ?: saveFood(it.copy(id = 0))) }
        val entries = backup.entries.filter { it.date !in phone.entriesByDay }
        entries.forEach { saveEntry(it.copy(foodId = ids[it.foodId])) }
        val weighed = phone.loggedWeights.map { it.date }.toSet()
        val weights = backup.weights.filter { it.date !in weighed }
        weights.forEach(::saveWeight)
        if (phone.profile == null) backup.profile?.let(::saveProfile)
        if (phone.savedTargets == null) backup.targets?.let(::saveTargets)
        if (phone.report == null) backup.report?.let(::saveReport)
        saveAiSettings(ai)
        Restored(entries.distinctBy { it.date }.size, backup.foods.size - known.size, weights.size)
    }

    private fun setting(key: String): JSONObject? =
        readableDatabase.rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf(key))
            .use { if (it.moveToFirst()) JSONObject(it.getString(0)) else null }

    private fun saveSetting(key: String, value: JSONObject) {
        val values = ContentValues().apply {
            put("key", key)
            put("value", value.toString())
        }
        writableDatabase.insertWithOnConflict("settings", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    // Rows

    private fun <T> query(sql: String, row: (Cursor) -> T): List<T> =
        readableDatabase.rawQuery(sql, null).use { c -> List(c.count) { c.moveToNext(); row(c) } }

    private fun Cursor.string(column: String) = getString(getColumnIndexOrThrow(column))
    private fun Cursor.long(column: String) = getLong(getColumnIndexOrThrow(column))
    private fun Cursor.double(column: String) = getDouble(getColumnIndexOrThrow(column))
    private fun Cursor.day(): LocalDate = LocalDate.ofEpochDay(long("day"))
    private fun <T> Cursor.orNull(column: String, read: Cursor.(String) -> T): T? =
        if (isNull(getColumnIndexOrThrow(column))) null else read(column)

    private fun Cursor.nutrients() = Nutrients(
        kcal = double("kcal"), fat = double("fat"), satFat = double("sat_fat"), carbs = double("carbs"),
        sugar = double("sugar"), fiber = double("fiber"), protein = double("protein"), salt = double("salt"),
    )

    private fun ContentValues.put(n: Nutrients) {
        put("kcal", n.kcal)
        put("fat", n.fat)
        put("sat_fat", n.satFat)
        put("carbs", n.carbs)
        put("sugar", n.sugar)
        put("fiber", n.fiber)
        put("protein", n.protein)
        put("salt", n.salt)
    }

    private fun Cursor.food() = Food(
        id = long("id"),
        name = string("name"),
        brand = string("brand"),
        barcode = string("barcode"),
        category = string("category"),
        unit = string("unit"),
        per100 = nutrients(),
        serving = orNull("serving") { double(it) },
        packageSize = orNull("package_size") { double(it) },
        ingredients = string("ingredients"),
        concerns = concernsFrom(JSONArray(string("concerns"))),
        points = orNull("points") { long(it).toInt() },
        reason = string("reason"),
        source = NutritionSource.valueOf(string("source")),
        rating = long("rating").toInt(),
        piece = orNull("piece") { double(it) },
    )

    private fun Cursor.entry() = Entry(
        id = long("id"),
        foodId = orNull("food_id") { long(it) },
        name = string("name"),
        brand = string("brand"),
        date = day(),
        amount = double("amount"),
        unit = string("unit"),
        nutrients = nutrients(),
        points = orNull("points") { long(it).toInt() },
    )
}

/** What a restore added. */
data class Restored(val days: Int, val foods: Int, val weights: Int)

/** The same thing eaten, with the values [food] has now. */
fun Entry.of(food: Food) = copy(
    foodId = food.id,
    name = food.name,
    brand = food.brand,
    unit = food.unit,
    nutrients = food.per100 * (amount / 100),
    points = food.points,
)

fun newEntry(food: Food, date: LocalDate, amount: Double) =
    Entry(foodId = food.id, name = "", brand = "", date = date, amount = amount, unit = "", nutrients = Nutrients(), points = null).of(food)
