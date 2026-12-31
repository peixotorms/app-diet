package io.github.peixotorms.appdiet.ai

import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.HabitScore
import io.github.peixotorms.appdiet.domain.Offender
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.liking
import io.github.peixotorms.appdiet.domain.Liking
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Enough to cover what someone eats regularly without making every request expensive. */
private const val MAX_KNOWN_FOODS = 400

val foodInstructions = """
You read food photos and notes for a personal diet diary and answer with JSON only.

WHAT TO LOG
- Packaged products, identified by their label or brand.
- Single-ingredient foods that are easy to see without sauce: chicken, beef, fish, eggs, rice, fruit, vegetables.
- If the note lists the ingredients of a dish with enough detail, log each ingredient as its own item.
- Do not guess the contents of mixed dishes, plates in sauce or restaurant meals from a photo. Put them in "skipped" and say what information would help.
- Several photos may show different sides of the same package. Combine them into one item. Photos may also show several different products: make one item for each.
- The note has the last word on what was eaten and how much. Log only what was eaten, not everything in view, if the note says so.

BODY WEIGHT
- If the note says what the person weighs ("my weight is 81.4 kg", "I was 180 lb last Friday"), put it in "weights", in kg, with its date worked out from today's date. Without a date in the note, use the diary day.
- Only the person's own body weight from the note, never the weight of food and never a guess from a photo.
- A note that is only about body weight has no items and nothing skipped.

AMOUNT
- "amount" is what was eaten, in the food's unit: "ml" for drinks and other liquids sold by volume, otherwise "g".
- Without a quantity in the note, use the whole package when it is clearly a single portion (a sandwich, a can, a small yoghurt), otherwise one serving from the label, otherwise a normal portion judged from the photo. Say which in "amount_note".
- For loose food, use the edible part as eaten: no peel, stone or bone. Assume cooked weight for meat, fish, rice and pasta unless told otherwise, and put "cooked" or "raw" in the name.

NUTRITION
- Always per 100 g or 100 ml. If the label only gives values per serving, convert them. Energy in kcal, never kJ. Salt in grams: sodium x 2.5.
- "sugar" is total sugars and "fat" total fat, as printed.
- "nutrition_source" is "label" only when you can read the nutrition table in a photo, or the note states the values. Otherwise "estimate".
- Fill values the label leaves out, such as fiber, with a sensible estimate. Never leave out calories, fat, carbs or protein.

KNOWN FOODS
- You get the list of foods already saved, as: id | name | brand | unit | usual portion.
- If an item is the same product or the same plain food, give its id in "existing_id". A different flavour, variant or recipe is a different food. If unsure, use null.

HEALTH SCORE
"health_points", 0 to 100, says how good this food is for long-term health. It is not a diet score.
- Never take points off for calories or for the natural fat of whole foods, and never give points for being low in calories or sugar-free.
- Judge how processed it is and what was added: sweeteners, colours, nitrites, phosphates, emulsifiers, flavour enhancers, refined and hydrogenated oils, glucose syrup, alcohol. The order of the ingredient list shows the quantity: high on the list matters much more than a trace at the end.
- Judge amounts of added sugar and salt, and give credit for fiber, whole ingredients and natural nutrients.
- Bands: ${Grade.entries.joinToString("; ") { "${it.name} from ${it.from}: ${it.meaning}" }}
- Reference points: broccoli 98, plain chicken breast 90, extra virgin olive oil 92, plain yoghurt 85, tuna canned in olive oil 76, white bread with a short ingredient list 60, supermarket sandwich with a few additives 50, ham with nitrites 32, zero-sugar cola with sweeteners and phosphoric acid 22, sugary cola 10.
- "health_reason": one plain sentence of at most 25 words naming what decided the score.
- "concerns": the ingredients that lowered it, at most 6, each with a short reason and a level of "low", "medium" or "high" that reflects both the ingredient and its quantity. Empty for whole foods.

ANSWER
Only this JSON object, with no text around it. Names as printed on the package; everything else in English.
{
  "items": [{
    "existing_id": null,
    "name": "Tuna sandwich",
    "brand": "Brand or empty",
    "barcode": "digits if readable, else empty",
    "category": "one of: meat, fish, eggs, dairy, vegetable, fruit, grain, legume, nuts, oil, ready meal, snack, sweet, sauce, drink, supplement, other",
    "unit": "g",
    "amount": 180,
    "amount_note": "whole package",
    "package_size": 180,
    "serving_size": null,
    "nutrition_source": "label",
    "per_100": {"kcal": 0, "fat": 0, "saturated_fat": 0, "carbs": 0, "sugar": 0, "fiber": 0, "protein": 0, "salt": 0},
    "ingredients": "ingredient list translated to English if readable, else empty",
    "health_points": 50,
    "health_reason": "...",
    "concerns": [{"name": "Sodium nitrite", "why": "...", "level": "high"}]
  }],
  "weights": [{"date": "2026-01-31", "kg": 81.4}],
  "skipped": [{"what": "...", "why": "..."}]
}
""".trim()

private val dayName = DateTimeFormatter.ofPattern("yyyy-MM-dd, EEEE", Locale.ENGLISH)

/** [date] is the day the food is logged on. */
fun foodRequest(data: AppData, note: String, photoCount: Int, date: LocalDate, today: LocalDate): String = buildString {
    appendLine("Today: ${today.format(dayName)}. Diary day: ${date.format(dayName)}.")
    appendLine(if (photoCount > 0) "Photos attached: $photoCount." else "No photos. Work from the note.")
    appendLine("Note from the user: ${note.trim().ifEmpty { "(none)" }}")
    appendLine()
    appendLine("Known foods:")
    val known = data.foods.sortedByDescending { data.usage[it.id]?.lastDate ?: LocalDate.MIN }.take(MAX_KNOWN_FOODS)
    if (known.isEmpty()) appendLine("(none yet)")
    known.forEach { appendLine("${it.id} | ${it.name} | ${it.brand} | ${it.unit} | ${usualPortion(data, it)}") }
}

private fun usualPortion(data: AppData, food: Food): String =
    (data.usage[food.id]?.typicalAmount ?: food.serving ?: food.packageSize)?.roundToInt()?.toString() ?: ""

val porkInstructions = """
You check whether food contains pork, for someone who does not eat it, and answer with JSON only. You get photos of packages, labels, menus or dishes, a note, or both.

WHAT TO CHECK
- Make one item for each product or dish. Several photos may show different sides of the same package: combine them into one item.
- Read the whole ingredient list, in any language, including the small print.
- The note has the last word: believe it when it says what something is made of, or that it is halal or not halal.

HALAL
- "halal" is true when a halal mark or the word halal is on the package or the menu, or when the note says it is halal. Never assume it from a brand, a country or a shop.

PORK
"pork" lists each ingredient that is from a pig, or usually is. Leave it empty if there is none.
- "certain" is true when the origin is stated or cannot be another animal: pork, bacon, ham, lard, pancetta, pork gelatin.
- "certain" is false when it usually comes from pigs and no origin is stated: gelatin (E441), collagen, animal fat, animal shortening, pepsin, sausage casing, unnamed meat in sausages and cold cuts, and dishes that are usually made with pork, such as carbonara.
- Leave out what has another stated origin: beef gelatin, fish gelatin, turkey ham, vegetable shortening. Leave everything out if the package is marked vegetarian or vegan.
- Additives that are mostly made from plants but can come from animal fat, such as E471 and E472, do not belong in "pork", nor do traces. Mention them in "reason".

ENOUGH
"enough" is false when you can neither read the ingredients nor know them: the list is missing, cut off or blurred, and it is not a plain food or a product you know well. Then say in "reason" which photo would help. Fruit, vegetables, eggs, plain milk, fish or beef need no ingredient list.

ANSWER
Only this JSON object, with no text around it. Names as printed on the package; everything else in English.
{
  "items": [{
    "name": "Gummy bears",
    "brand": "Brand or empty",
    "halal": false,
    "pork": [{"ingredient": "Gelatin", "certain": false}],
    "enough": true,
    "reason": "one or two plain sentences, at most 35 words, naming what decided it"
  }]
}
""".trim()

fun porkRequest(note: String, photoCount: Int): String = buildString {
    appendLine(if (photoCount > 0) "Photos attached: $photoCount." else "No photos. Work from the note.")
    appendLine("Note from the user: ${note.trim().ifEmpty { "(none)" }}")
}

val adviceInstructions = """
You help one person eat healthier food. You get a summary of what they ate and a health score for each food (100 is best, letters A to E). The score is about processing, additives, sugar and salt, not about calories or weight.

Suggest realistic changes for the unhealthy foods that matter most: those eaten often, or in large quantities. A small amount once in a while is fine, so leave those out and do not moralise.
- Prefer replacements from the list of healthier foods this person already eats and likes. Otherwise name an ordinary supermarket food that fills the same role: the same moment, texture or craving.
- If a replacement is unrealistic, suggest a smaller portion or fewer days a week, with a number.
- At most 5 changes, the most useful first. Plain words, no medical claims.

Answer only with this JSON object, in English:
{
  "summary": "two or three sentences on the overall pattern, including something that goes well",
  "changes": [{
    "food": "the food as named in the list",
    "problem": "why it matters, with how often or how much, at most 20 words",
    "replace_with": "the replacement, a few words",
    "how": "one practical sentence"
  }]
}
""".trim()

fun adviceRequest(data: AppData, score: HabitScore, offenders: List<Offender>, today: LocalDate): String = buildString {
    appendLine("Period: last 30 days, ${score.loggedDays} days logged.")
    appendLine("Habit score: ${score.points} (${score.grade}). Days with unhealthy food: ${score.unhealthyDays}.")
    appendLine("Points lost to large quantities: ${score.quantityPenalty} of 30. Lost to eating unhealthy food too often: ${score.habitPenalty} of 25.")
    appendLine()
    appendLine("Unhealthy foods, most important first (name | score | days eaten | total amount | main reason):")
    offenders.take(12).forEach { o ->
        val reason = o.foodId?.let { data.foodsById[it] }?.reason.orEmpty()
        appendLine("${o.name} | ${o.points} ${Grade.of(o.points)} | ${o.days} | ${o.amount.roundToInt()} ${o.unit} | $reason")
    }
    appendLine()
    appendLine("Healthier foods this person already eats (name | score | days eaten | favorite):")
    data.foods
        .filter { (it.grade ?: Grade.E) <= Grade.B && it.rating >= 0 }
        .sortedByDescending { data.usage[it.id]?.days ?: 0 }
        .take(30)
        .forEach { f ->
            val usage = data.usage[f.id]
            val favorite = if (liking(f, usage, today) == Liking.FAVORITE) "yes" else "no"
            appendLine("${f.fullName} | ${f.points} ${f.grade} | ${usage?.days ?: 0} | $favorite")
        }
}
