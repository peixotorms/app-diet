package io.github.peixotorms.appdiet.ai

import io.github.peixotorms.appdiet.domain.Alert
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.Replacement
import io.github.peixotorms.appdiet.domain.Report
import io.github.peixotorms.appdiet.domain.ReportBasis
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.bodyWeights
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONException
import org.json.JSONObject

/** One food the AI found, and how much of it was eaten. */
data class FoundFood(val existingId: Long?, val food: Food, val amount: Double, val amountNote: String)

data class Skipped(val what: String, val why: String)

data class FoodReply(val items: List<FoundFood>, val weights: List<Weight>, val skipped: List<Skipped>)

/** The JSON object in a reply, even when the model wrapped it in a code block or added words around it. */
fun extractJson(text: String): JSONObject {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start == -1 || end < start) throw AiException("The AI did not answer in the expected format: ${text.trim().take(200)}")
    return try {
        JSONObject(text.substring(start, end + 1))
    } catch (_: JSONException) {
        throw AiException("The AI's answer could not be read. Try again.")
    }
}

/** [date] is the day to use for a body weight without a date. [known] are the foods the AI was told about. */
fun parseFoodReply(text: String, date: LocalDate, today: LocalDate, known: Map<Long, Food> = emptyMap()): FoodReply {
    val json = extractJson(text)
    val skipped = json.optJSONArray("skipped")?.objects().orEmpty()
        .map { Skipped(it.text("what"), it.text("why")) }
        .filter { it.what.isNotEmpty() || it.why.isNotEmpty() }
        .toMutableList()
    val items = json.optJSONArray("items")?.objects().orEmpty().mapNotNull { item ->
        parseItem(item, known) ?: run {
            skipped += Skipped(item.text("name").ifEmpty { "One item" }, "The AI gave no usable nutrition values or amount for it.")
            null
        }
    }
    val weights = json.optJSONArray("weights")?.objects().orEmpty().mapNotNull { weight ->
        parseWeight(weight, date, today) ?: run {
            skipped += Skipped("Your weight", "The AI gave no usable weight or date for it. Use the scale button instead.")
            null
        }
    }
    return FoodReply(items, weights.associateBy { it.date }.values.toList(), skipped)
}

private fun parseWeight(json: JSONObject, date: LocalDate, today: LocalDate): Weight? {
    val kg = json.number("kg")?.takeIf { it in bodyWeights } ?: return null
    val day = try {
        json.text("date").ifEmpty { null }?.let(LocalDate::parse) ?: date
    } catch (_: DateTimeParseException) {
        return null
    }
    return if (day > today) null else Weight(day, (kg * 100).roundToInt() / 100.0)
}

private fun parseItem(json: JSONObject, known: Map<Long, Food>): FoundFood? {
    val existing = json.number("existing_id")?.toLong()?.let(known::get)
    val name = json.text("name").ifEmpty { existing?.name ?: return null }
    val amount = json.number("amount")?.takeIf { it > 0 && it <= 10_000 } ?: return null
    // The AI leaves the values of a known food to the app.
    val read = json.optJSONObject("per_100")?.takeIf { it.length() > 0 }?.let(::parseNutrients)
    val per100 = read ?: existing?.per100 ?: return null
    val concerns = json.optJSONArray("concerns")?.objects().orEmpty().mapNotNull { c ->
        c.text("name").takeIf { it.isNotEmpty() }?.let { Concern(it, c.text("why"), level(c)) }
    }
    return FoundFood(
        existingId = json.number("existing_id")?.toLong(),
        food = Food(
            name = name,
            brand = json.text("brand"),
            barcode = json.text("barcode").filter(Char::isDigit),
            category = json.text("category").lowercase(),
            unit = json.text("unit").lowercase().let { if (it.isEmpty() && existing != null) existing.unit else if (it == "ml") "ml" else "g" },
            per100 = per100,
            serving = json.number("serving_size")?.takeIf { it > 0 },
            packageSize = json.number("package_size")?.takeIf { it > 0 },
            piece = json.number("piece_weight")?.takeIf { it > 0 },
            ingredients = json.text("ingredients"),
            concerns = concerns,
            points = json.number("health_points")?.toInt()?.coerceIn(0, 100),
            reason = json.text("health_reason"),
            source = if (read != null && json.text("nutrition_source").equals("label", ignoreCase = true)) NutritionSource.LABEL else NutritionSource.ESTIMATE,
        ),
        amount = amount,
        amountNote = json.text("amount_note"),
    )
}

private fun level(json: JSONObject) =
    Concern.Level.entries.find { it.name.equals(json.text("level"), ignoreCase = true) } ?: Concern.Level.MEDIUM

/** Null when the values cannot be true for any food. */
private fun parseNutrients(json: JSONObject): Nutrients? {
    fun value(key: String) = (json.number(key) ?: 0.0).coerceAtLeast(0.0)
    val fat = value("fat")
    val carbs = value("carbs")
    val protein = value("protein")
    if (fat > 100 || carbs > 100 || protein > 100 || fat + carbs + protein > 108) return null
    val fromMacros = fat * 9 + carbs * 4 + protein * 4
    var kcal = json.number("kcal")?.coerceAtLeast(0.0) ?: fromMacros
    // Labels print kJ next to kcal. A value about 4.2 times too high is the wrong one of the two.
    if (fromMacros > 20 && kcal / fromMacros in 3.4..5.0) kcal /= 4.184
    if (kcal > 930) return null
    return Nutrients(
        kcal = kcal,
        fat = fat,
        satFat = value("saturated_fat").coerceAtMost(fat),
        carbs = carbs,
        sugar = value("sugar").coerceAtMost(carbs),
        fiber = value("fiber").coerceAtMost(100.0),
        protein = protein,
        salt = value("salt").coerceAtMost(100.0),
    )
}

/** The ingredients of [food] with what they do. Those the AI forgot keep their short reason, so that they are not asked about again. */
fun parseExplanation(text: String, food: Food): List<Concern> {
    val explained = extractJson(text).optJSONArray("ingredients")?.objects().orEmpty().mapNotNull { c ->
        val name = c.text("name")
        val saved = food.concerns.find { sameIngredient(it.name, name) }
        Concern(name, saved?.why.orEmpty(), level(c), c.text("effect")).takeIf { name.isNotEmpty() && it.effect.isNotEmpty() }
    }
    if (explained.isEmpty()) throw AiException("The AI did not explain the ingredients. Try again.")
    val forgotten = food.concerns.filter { saved -> saved.why.isNotEmpty() && explained.none { sameIngredient(it.name, saved.name) } }
    return explained + forgotten.map { it.copy(effect = it.why) }
}

/** "Aspartame" and "Aspartame (E951)" are the same. */
private fun sameIngredient(a: String, b: String): Boolean {
    val (x, y) = plain(a) to plain(b)
    return x.isNotEmpty() && y.isNotEmpty() && (x in y || y in x)
}

/** Logged days from which an ingredient has to come back on more than [RARE] days to be worth an alert. */
private const val DAYS_TO_JUDGE = 10
private const val RARE = 2

/** Everything that can be counted comes from [basis]. What the AI says about a food that was not eaten is dropped. */
fun parseReport(text: String, basis: ReportBasis): Report {
    val json = extractJson(text)
    fun eaten(number: Double?) = number?.toInt()?.let { basis.foods.getOrNull(it - 1) }
    val replacements = json.optJSONArray("changes")?.objects().orEmpty().mapNotNull { c ->
        val food = eaten(c.number("food")) ?: return@mapNotNull null
        Replacement(
            food.fullName, food.points, food.dates.size, food.amount, food.unit, c.text("reason").equals("goal", ignoreCase = true),
            c.text("problem"), c.text("replace_with").replaceFirstChar(Char::uppercase), c.text("how"),
        ).takeIf { it.replaceWith.isNotEmpty() }
    }
    val alerts = json.optJSONArray("ingredients")?.objects().orEmpty().mapNotNull { a ->
        val numbers = a.optJSONArray("foods") ?: return@mapNotNull null
        val foods = (0 until numbers.length()).mapNotNull { eaten(numbers.optDouble(it).takeIf(Double::isFinite)) }.distinct()
        val days = foods.flatMap { it.dates }.distinct().size
        Alert(a.text("name"), level(a), days, foods.map { it.name }.distinct(), a.text("effect"))
            .takeIf { it.name.isNotEmpty() && foods.isNotEmpty() && (days > RARE || basis.score.loggedDays < DAYS_TO_JUDGE) }
    }
    val summary = json.text("summary").ifEmpty { throw AiException("The AI's answer could not be read. Try again.") }
    return Report(
        basis.to, basis.score.points, basis.score.loggedDays, basis.isFull, basis.change, basis.months,
        basis.score.unhealthyShare, summary, json.text("processed"), replacements, alerts,
    )
}

fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key).trim()

/** Accepts 12.5, "12.5", "12,5 g" and "<0.5". */
fun JSONObject.number(key: String): Double? = when (val value = opt(key)) {
    is Number -> value.toDouble().takeIf { it.isFinite() }
    is String -> Regex("""-?\d+(?:[.,]\d+)?""").find(value)?.value?.replace(',', '.')?.toDoubleOrNull()
    else -> null
}

/** The saved food that [found] is, by the AI's own match, then barcode, then name and brand. */
fun findExisting(found: FoundFood, foods: List<Food>): Food? {
    val food = found.food
    return foods.find { it.id == found.existingId }
        ?: foods.find { food.barcode.length >= 8 && it.barcode == food.barcode }
        ?: foodKey(food).let { key -> foods.find { foodKey(it) == key } }
}

/** The same for two spellings of one product. */
fun foodKey(food: Food) = plain(food.name) to plain(food.brand)

private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).lowercase().filter { it.isLetterOrDigit() }

data class Change(val label: String, val from: String, val to: String)

data class Merge(val food: Food, val changes: List<Change>)

/**
 * Brings a saved food up to date with what was just seen.
 *
 * Only values read from a label replace saved values: a guess must never overwrite a label, nor move the numbers of a
 * plain food every time it is eaten. In the same way, the health score only changes when a new ingredient list was read.
 */
fun merge(saved: Food, seen: Food): Merge {
    val changes = mutableListOf<Change>()
    var food = saved.copy(
        barcode = saved.barcode.ifEmpty { seen.barcode },
        category = saved.category.ifEmpty { seen.category },
        serving = saved.serving ?: seen.serving,
        packageSize = saved.packageSize ?: seen.packageSize,
        // Only given when the note or the label says it, so the newest is right.
        piece = seen.piece ?: saved.piece,
    )
    if (seen.source == NutritionSource.LABEL) {
        nutrientLabels.forEach { (label, unit, get) ->
            val old = get(saved.per100)
            val new = get(seen.per100)
            if (abs(old - new) >= if (unit == "kcal") 0.5 else 0.05) {
                changes += Change(label, "${formatValue(old)} $unit", "${formatValue(new)} $unit")
            }
        }
        food = food.copy(per100 = seen.per100, unit = seen.unit, source = NutritionSource.LABEL)
    }
    val newIngredients = seen.ingredients.isNotEmpty() && plain(seen.ingredients) != plain(saved.ingredients)
    if (seen.points != null && (saved.points == null || newIngredients)) {
        if (saved.points != null && saved.points != seen.points) {
            changes += Change("Health score", saved.points.toString(), seen.points.toString())
        }
        food = food.copy(points = seen.points, reason = seen.reason, concerns = seen.concerns)
    }
    if (newIngredients) food = food.copy(ingredients = seen.ingredients)
    return Merge(food, changes)
}

val nutrientLabels: List<Triple<String, String, (Nutrients) -> Double>> = listOf(
    Triple("Calories", "kcal") { it.kcal },
    Triple("Fat", "g") { it.fat },
    Triple("Saturated fat", "g") { it.satFat },
    Triple("Carbs", "g") { it.carbs },
    Triple("Sugar", "g") { it.sugar },
    Triple("Fiber", "g") { it.fiber },
    Triple("Protein", "g") { it.protein },
    Triple("Salt", "g") { it.salt },
)

/** One decimal, or two for small values such as salt, and none when it is a whole number. */
fun formatValue(value: Double): String {
    val decimals = if (abs(value) < 1) 2 else 1
    return "%.${decimals}f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
}
