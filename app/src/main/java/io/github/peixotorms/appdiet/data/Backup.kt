package io.github.peixotorms.appdiet.data

import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat
import io.github.peixotorms.appdiet.ai.foodKey
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Report
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.bodyWeights
import java.time.DateTimeException
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val APP = "app-diet"

/** Goes up when older versions of the app could no longer read the file. */
private const val VERSION = 1

class BackupException(message: String) : Exception(message)

/** Everything the app stores. The ids of [foods] only tie [entries] to them inside this backup. */
data class Backup(
    val date: LocalDate,
    val profile: Profile?,
    val targets: Targets?,
    /** The key is empty unless the user asked to have it in the file. */
    val ai: AiSettings?,
    val report: Report?,
    val foods: List<Food>,
    val entries: List<Entry>,
    val weights: List<Weight>,
) {
    val days get() = entries.distinctBy { it.date }.size
}

fun backupOf(data: AppData, ai: AiSettings, withKey: Boolean, today: LocalDate) = Backup(
    today, data.profile, data.savedTargets, if (withKey) ai else ai.copy(apiKey = ""), data.report, data.foods, data.entries, data.loggedWeights,
)

fun Backup.toJson(): String = JSONObject()
    .put("app", APP).put("version", VERSION).put("date", date.toString())
    .putOpt("profile", profile?.toJson())
    .putOpt("targets", targets?.toJson())
    .putOpt("ai", ai?.toJson())
    .putOpt("report", report?.toJson())
    .put("foods", JSONArray(foods.map { it.toJson() }))
    .put("entries", JSONArray(entries.map { it.toJson() }))
    .put("weights", JSONArray(weights.map { JSONObject().put("date", it.date.toString()).put("kg", it.kg) }))
    .toString(1)

/** Reads the whole file and checks every value, so that nothing on the phone changes because of a damaged one. */
fun parseBackup(text: String): Backup {
    val json = try {
        JSONObject(text)
    } catch (_: JSONException) {
        throw BackupException("This file is not a Diet backup, or it is not complete.")
    }
    if (json.optString("app") != APP) throw BackupException("This file is not a Diet backup.")
    if (json.optInt("version") > VERSION) throw BackupException("This backup was made by a newer version of the app. Update the app first.")
    return try {
        Backup(
            date = LocalDate.parse(json.getString("date")),
            profile = json.optJSONObject("profile")?.let(::profileFrom)?.also(::check),
            targets = json.optJSONObject("targets")?.let(::targetsFrom)?.also(::check),
            ai = json.optJSONObject("ai")?.let(::aiFrom),
            report = json.optJSONObject("report")?.let(::reportFrom),
            foods = json.getJSONArray("foods").map("food", ::foodFrom),
            entries = json.getJSONArray("entries").map("entry", ::entryFrom),
            weights = json.getJSONArray("weights").map("weight") { Weight(LocalDate.parse(it.getString("date")), it.getDouble("kg")).also(::check) },
        ).also { backup ->
            val ids = backup.foods.map { it.id }.toSet()
            require(ids.size == backup.foods.size) { "two foods have the same id" }
            require(backup.entries.all { it.foodId == null || it.foodId in ids }) { "an entry belongs to a food that is not in the file" }
        }
    } catch (e: JSONException) {
        throw damaged(e)
    } catch (e: DateTimeException) {
        throw damaged(e)
    } catch (e: IllegalArgumentException) {
        throw damaged(e)
    }
}

private fun damaged(e: Exception) = BackupException("This backup is damaged, so nothing was changed. (${e.message?.take(160)})")

/** Names the row that is wrong. */
private fun <T> JSONArray.map(what: String, read: (JSONObject) -> T): List<T> = List(length()) { i ->
    try {
        read(getJSONObject(i))
    } catch (e: Exception) {
        throw IllegalArgumentException("$what ${i + 1}: ${e.message}")
    }
}

private fun check(p: Profile) = require(p.heightCm in 100.0..250.0 && p.startKg in bodyWeights) { "the profile has impossible values" }

private fun check(t: Targets) = require(
    t.kcal in 800..10_000 && listOf(t.proteinPct, t.carbsPct, t.fatPct).all { it in 0..100 } && t.proteinPct + t.carbsPct + t.fatPct == 100 &&
        t.sugar > 0 && t.salt > 0 && (t.goalKg == null || t.goalKg in bodyWeights),
) { "the target has impossible values" }

private fun check(w: Weight) = require(w.kg in bodyWeights) { "${w.kg} kg is not a possible weight" }

private fun AiSettings.toJson() = JSONObject().put("endpoint", endpoint).put("format", format.name).put("model", model).put("effort", effort)
    .putOpt("key", apiKey.ifEmpty { null })

private fun aiFrom(j: JSONObject) =
    AiSettings(j.getString("endpoint"), ApiFormat.valueOf(j.getString("format")), j.optString("key"), j.getString("model"), j.getString("effort"))

private fun Nutrients.toJson() = JSONObject().put("kcal", kcal).put("fat", fat).put("satFat", satFat).put("carbs", carbs)
    .put("sugar", sugar).put("fiber", fiber).put("protein", protein).put("salt", salt)

private fun nutrientsFrom(j: JSONObject): Nutrients {
    fun value(key: String) = j.getDouble(key).also { require(it >= 0 && it.isFinite()) { "$key is $it" } }
    return Nutrients(value("kcal"), value("fat"), value("satFat"), value("carbs"), value("sugar"), value("fiber"), value("protein"), value("salt"))
}

private fun Food.toJson() = JSONObject().put("id", id).put("name", name).put("brand", brand).put("barcode", barcode)
    .put("category", category).put("unit", unit).put("per100", per100.toJson()).putOpt("serving", serving).putOpt("packageSize", packageSize)
    .put("ingredients", ingredients).put("concerns", concernsJson(concerns)).putOpt("points", points).put("reason", reason)
    .put("source", source.name).putOpt("piece", piece).put("rating", rating)

private fun foodFrom(j: JSONObject) = Food(
    id = j.getLong("id"),
    name = name(j),
    brand = j.getString("brand"),
    barcode = j.getString("barcode"),
    category = j.getString("category"),
    unit = unit(j),
    per100 = nutrientsFrom(j.getJSONObject("per100")),
    serving = j.doubleOrNull("serving")?.also(::positive),
    packageSize = j.doubleOrNull("packageSize")?.also(::positive),
    ingredients = j.getString("ingredients"),
    concerns = concernsFrom(j.getJSONArray("concerns")),
    points = points(j),
    reason = j.getString("reason"),
    source = NutritionSource.valueOf(j.getString("source")),
    // Missing in backups of versions before 1.4.0.
    piece = j.doubleOrNull("piece")?.also(::positive),
    rating = j.getInt("rating").also { require(it in -1..1) { "rating is $it" } },
)

private fun Entry.toJson() = JSONObject().put("date", date.toString()).putOpt("food", foodId).put("name", name).put("brand", brand)
    .put("amount", amount).put("unit", unit).put("nutrients", nutrients.toJson()).putOpt("points", points)

private fun entryFrom(j: JSONObject) = Entry(
    foodId = if (j.isNull("food")) null else j.getLong("food"),
    name = name(j),
    brand = j.getString("brand"),
    date = LocalDate.parse(j.getString("date")),
    amount = j.getDouble("amount").also(::positive),
    unit = unit(j),
    nutrients = nutrientsFrom(j.getJSONObject("nutrients")),
    points = points(j),
)

private fun name(j: JSONObject) = j.getString("name").also { require(it.isNotBlank()) { "it has no name" } }
private fun unit(j: JSONObject) = j.getString("unit").also { require(it == "g" || it == "ml") { "unit is $it" } }
private fun points(j: JSONObject) = if (j.isNull("points")) null else j.getInt("points").also { require(it in 0..100) { "points is $it" } }
private fun positive(value: Double) = require(value > 0 && value.isFinite()) { "an amount is $value" }

/** Foods of a backup that are on the phone already, by barcode or by name and brand: the id in the backup to the id here. */
fun knownFoods(backup: List<Food>, saved: List<Food>): Map<Long, Long> {
    val byBarcode = saved.filter { it.barcode.length >= 8 }.associate { it.barcode to it.id }
    val byName = saved.associate { foodKey(it) to it.id }
    return backup.mapNotNull { food -> (byBarcode[food.barcode] ?: byName[foodKey(food)])?.let { food.id to it } }.toMap()
}

/** The AI settings after a restore. A key that is not in the file is only kept for the server it was typed in for. */
fun restoredAi(phone: AiSettings, backup: AiSettings?, overwrite: Boolean): AiSettings = when {
    backup == null || !overwrite && phone.isReady -> phone
    backup.apiKey.isEmpty() && backup.endpoint.trim() == phone.endpoint.trim() -> backup.copy(apiKey = phone.apiKey)
    else -> backup
}
