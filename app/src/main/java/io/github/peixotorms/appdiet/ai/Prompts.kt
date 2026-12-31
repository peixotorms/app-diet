package io.github.peixotorms.appdiet.ai

import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Liking
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.REPORT_DAYS
import io.github.peixotorms.appdiet.domain.ReportBasis
import io.github.peixotorms.appdiet.domain.Trend
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.habitScore
import io.github.peixotorms.appdiet.domain.liking
import io.github.peixotorms.appdiet.domain.trendOf
import java.time.LocalDate
import java.time.YearMonth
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

KNOWN FOODS
You get the foods already saved, as: id | name | brand | unit | usual amount | last eaten | saved weights. Compare every item with this list before anything else.
- If an item is the same product or the same plain food, give its id in "existing_id". A different flavour, variant or recipe is a different food.
- People eat the same things again and often photograph them without the label. If the photo shows no name or brand, and a known food is of the same kind and looks like it, it is that food. If several fit, take the one eaten last. Use null when none of them fits, or when the label or the note says it is something else.
- Saved weights are for what the note leaves open. A weight or portion in the note always comes first, then the saved weight, and only then your own estimate from the photo.
- The app has the nutrition, ingredients and score of known foods. For a known food give only "existing_id", "name", "amount", "amount_note" and "piece_weight", unless you can read a nutrition table or an ingredient list in a photo or the note gives new values.

AMOUNT
"amount" is what was eaten, in the food's unit: "ml" for drinks and other liquids sold by volume, otherwise "g". Use the first of these that you have, and say which in "amount_note":
1. The quantity in the note. A weight, volume or size given there is final. If it is only a number of pieces or portions, multiply it by the weight of one piece: from the note, otherwise the saved one. When no piece weight is known, a portion is one serving.
2. The pieces you can count in the photo, times the saved weight of one. Do not judge their size instead. Example: 3 squares, and "one piece = 15 g" is saved: amount 45, note "3 pieces of 15 g".
3. The whole package, when it is clearly a single portion: a sandwich, a can, a small yoghurt.
4. One serving from the label, or the saved one.
5. For plain foods such as meat, fruit or rice, a portion judged from the photo. For known products, the usual amount.
- For loose food, use the edible part as eaten: no peel, stone or bone. Assume cooked weight for meat, fish, rice and pasta unless told otherwise, and put "cooked" or "raw" in the name.

NUTRITION
- Always per 100 g or 100 ml. If the label only gives values per serving, convert them. Energy in kcal, never kJ. Salt in grams: sodium x 2.5.
- "sugar" is total sugars and "fat" total fat, as printed.
- "nutrition_source" is "label" only when you can read the nutrition table in a photo, or the note states the values. Otherwise "estimate".
- Fill values the label leaves out, such as fiber, with a sensible estimate. Never leave out calories, fat, carbs or protein.

PIECES
"piece_weight" is what one whole piece weighs, for a food with several equal pieces in its package or batch: one brownie of a box, one cookie, one slice of a sliced loaf. The app saves it, and later "3 pieces" or a photo is enough.
- Fill it whenever the note or the label says it, or when it follows from them: "each square is 15 g", "4 squares, 60 g" and "240 g, 16 squares" all mean 15. Never your own estimate from a photo.
- Only whole pieces: never a spoon, a cup, a half, or how much was eaten this time. null for food that does not come in pieces.
- For a known food with a saved piece weight, null, also when the note gives another weight for what was eaten now: "3 squares, 20 g each" or "a big one, 30 g" counts for today only. Fill it only when a label shows another weight, or the note says that the saved one is wrong or has changed.

HEALTH SCORE
"health_points", 0 to 100, says how good this food is for long-term health. It is not a diet score.
- Never take points off for calories or for the natural fat of whole foods, and never give points for being low in calories or sugar-free.
- Judge how processed it is and what was added: sweeteners, colours, nitrites, phosphates, emulsifiers, flavour enhancers, refined and hydrogenated oils, glucose syrup, alcohol. The order of the ingredient list shows the quantity: high on the list matters much more than a trace at the end.
- Judge amounts of added sugar and salt, and give credit for fiber, whole ingredients and natural nutrients.
- Bands: ${Grade.entries.joinToString("; ") { "${it.name} from ${it.from}: ${it.meaning}" }}
- Reference points: broccoli 98, plain chicken breast 90, extra virgin olive oil 92, plain yoghurt 85, tuna canned in olive oil 76, white bread with a short ingredient list 60, supermarket sandwich with a few additives 50, ham with nitrites 32, zero-sugar cola with sweeteners and phosphoric acid 22, sugary cola 10.
- "health_reason": one plain sentence of at most 25 words naming what decided the score.
- "concerns": the ingredients that lowered it, at most 6, each with a reason of a few words and a level of "low", "medium" or "high" that reflects both the ingredient and its quantity. Empty for whole foods.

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
    "concerns": [{"name": "Sodium nitrite", "why": "...", "level": "high"}],
    "piece_weight": null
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
    known.forEach { food ->
        val usage = data.usage[food.id]
        val weights = listOf("one piece" to food.piece, "one serving" to food.serving, "whole package" to food.packageSize)
            .mapNotNull { (what, weight) -> weight?.let { "$what = ${formatValue(it)} ${food.unit}" } }
        val usual = usage?.typicalAmount?.let { "${it.roundToInt()} ${food.unit}" }.orEmpty()
        appendLine("${food.id} | ${food.name} | ${food.brand} | ${food.unit} | $usual | ${usage?.lastDate ?: ""} | ${weights.joinToString("; ")}")
    }
}

/** The tone of everything that is said about ingredients. */
private val effectRules = """
"effect" is one paragraph of 50 to 90 plain words, in this order:
1. What it is and why it is in the food, in a few words.
2. What it can do to health. Name the diseases or effects themselves, such as cancer, type 2 diabetes, heart disease, high blood pressure, gut inflammation, headaches, mood swings or cravings, and whether that takes years of regular use. Say how sure it is: proven in people, likely, or only suspected, for example from animal studies. If the WHO classifies it as causing cancer, or as possibly doing so, say that.
3. What that means for this quantity, and what amount or how often would be fine.
Be direct, but honest. A suspicion is not proof, a trace is not a dose, and little known means saying so. Never invent studies, limits or numbers. Speak to the person as "you", without moralising.
""".trim()

val explainInstructions = """
You explain what the harmful ingredients in one food do to health, to the person who eats it, and answer with JSON only.

WHICH INGREDIENTS
- Go through the ingredient list and take what harms health when eaten often: sweeteners, colours, nitrites, phosphates, emulsifiers, flavour enhancers, questionable preservatives, refined and hydrogenated oils, added sugar and syrups, a lot of salt, alcohol.
- Keep the ones the app already named, under the same name, and add what it missed. At most 10, the most harmful in this food first. Leave out harmless additives such as citric acid, vitamin C or pectin.
- If an additive has an E number that is not in the name yet, add it in brackets after the name.

QUANTITY
- Ingredients are listed by weight, the largest first. High on the list, or a printed percentage, means a lot. After the salt or among the last ones usually means less than 1 or 2 percent.
- Use the nutrition values and the usual portion to judge it: grams of sugar or salt in one portion say more than the ingredient list.
- "level" is "low", "medium" or "high", for this ingredient in this quantity. The same additive can be high in one food and low in another.

EFFECT
$effectRules
For the quantity, use its place in the list and the usual portion, and compare having this food every day with having it now and then.

ANSWER
Only this JSON object, in English, with no text around it:
{"ingredients": [{"name": "Aspartame (E951)", "level": "medium", "effect": "..."}]}
""".trim()

fun explainRequest(food: Food, usual: Double?): String = buildString {
    val n = food.per100
    appendLine("Food: ${food.fullName}${if (food.category.isEmpty()) "" else ", ${food.category}"}")
    appendLine("Ingredient list, in the order of the label: ${food.ingredients.ifEmpty { "(not known, use what is usual for this product)" }}")
    appendLine("Already named by the app: ${food.concerns.joinToString("; ") { it.name }}")
    appendLine("Per 100 ${food.unit}: ${formatValue(n.kcal)} kcal, fat ${formatValue(n.fat)} g of which saturated ${formatValue(n.satFat)} g, sugar ${formatValue(n.sugar)} g, salt ${formatValue(n.salt)} g.")
    (usual ?: food.serving ?: food.packageSize)?.let { appendLine("Usual portion: ${formatValue(it)} ${food.unit}.") }
}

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

/** Enough for everything someone eats in a month. */
private const val MAX_REPORT_FOODS = 120

val reportInstructions = """
You write the monthly eating report of one person and answer with JSON only. You get what they ate in the last 30 days with its ingredients, their health scores of the last six months, and their goals. The score (0 to 100, letters A to E) is about processing, additives, sugar and salt, not about calories or weight.

The numbers were counted by the app. Use them as they are, and never calculate a different trend or total.

NOT ENOUGH DATA
If the period says there is not enough data, start the summary by saying that it is too early for a full report and that this is what shows so far. Then do not speak of habits, and only list what is worth knowing already.

SUMMARY
"summary": three to five sentences. Whether they eat better, worse or about the same as in the months before, if the app could tell. What goes well. What holds the score back the most.

PROCESSED FOOD
"processed": two or three sentences on how much of what they eat is industrially processed, looking at all ingredient lists together: the share of D and E, how many different additives come together, and whether that is too much. Say it plainly when it is fine.

CHANGES
"changes": what to replace, the most useful first, at most 6. Fewer is better than weak ones.
- "reason": "health" for D and E foods that are eaten too often or in large amounts, also when they work against the goal as well. "goal" for foods with an A, B or C that work against their calories, macros or goal weight: many calories for little protein or fiber, or simply too much of it. Explain why with their own goal.
- A treat once or twice a month is fine. Leave it out.
- "replace_with": preferably from the healthier foods this person already eats, and never one they dislike. Otherwise an ordinary supermarket food for the same moment, texture or craving. If nothing can replace it, a smaller portion or fewer days a week, with a number.

INGREDIENTS THAT ADD UP
"ingredients": go through all ingredient lists together and add up what comes back in several foods, or in one food eaten often: sweeteners, colours, nitrites, phosphates, emulsifiers, flavour enhancers, refined oils, added sugar, a lot of salt, alcohol. At most 8, the most serious first.
- The same substance has many names: aspartame, E951 and "contains a source of phenylalanine" are one.
- Judge the dose over the month: how many days, and how much. A litre of a zero-sugar cola every day is a lot of aspartame and other sweeteners. The same cola once or twice a month is nothing to worry about, so leave it out. Leave out traces too.
- "foods": the numbers of all the foods in the list that contain it.
- "level": "low", "medium" or "high", for this dose over the month.

EFFECT
$effectRules
For the quantity, use how often and how much of it they had this month.

ANSWER
Only this JSON object, in English, with no text around it. "food" and "foods" are numbers from the list of foods eaten.
{
  "summary": "...",
  "processed": "...",
  "changes": [{
    "food": 3,
    "reason": "health",
    "problem": "why it matters, with how often or how much, at most 25 words",
    "replace_with": "the replacement, a few words",
    "how": "one practical sentence"
  }],
  "ingredients": [{"name": "Aspartame (E951)", "foods": [3, 7], "level": "high", "effect": "..."}]
}
""".trim()

fun reportRequest(data: AppData, basis: ReportBasis): String = buildString {
    val score = basis.score
    val today = basis.to
    val t = data.targets
    appendLine("Period: ${basis.from} to $today. Food was logged on ${score.loggedDays} of ${REPORT_DAYS} days, which is ${if (basis.isFull) "enough for a full report" else "NOT ENOUGH for a full report"}.")
    appendLine("Score of the period: ${score.points} (${score.grade}). Average food quality ${score.quality}, less ${score.quantityPenalty} for large amounts of unhealthy food and ${score.habitPenalty} for eating it on ${score.unhealthyDays} days.")
    appendLine("Share of what was eaten, by portions: ${score.shares.entries.joinToString(", ") { (grade, share) -> "$grade ${(share * 100).roundToInt()}%" }}. D and E together: ${score.unhealthyShare}%.")
    val change = basis.change
    appendLine(
        "Trend: " + if (change == null) "cannot be told yet, there are no earlier months to compare with." else when (trendOf(change)) {
            Trend.BETTER -> "better, "
            Trend.WORSE -> "worse, "
            Trend.STEADY -> "about the same, "
        } + "${if (change > 0) "+" else ""}$change points compared with the average of the earlier months.",
    )
    appendLine("Score per 30 days, oldest first: " + basis.months.joinToString(", ") { "${it.from} to ${it.to}: ${it.points}" }.ifEmpty { "(not enough days)" })
    appendLine("Score per day, by month (day:score):")
    data.habitDays.filterKeys { it > today.minusDays(REPORT_DAYS * 6) && it <= today }.toSortedMap().entries.groupBy { YearMonth.from(it.key) }.forEach { (month, days) ->
        appendLine("$month  " + days.mapNotNull { (day, habit) -> habitScore(listOf(habit))?.let { "${day.dayOfMonth}:${it.points}" } }.joinToString(" "))
    }
    appendLine()
    appendLine("Goals per day: ${t.kcal} kcal, protein ${t.protein.roundToInt()} g, carbs ${t.carbs.roundToInt()} g, fat ${t.fat.roundToInt()} g, sugar at most ${t.sugar.roundToInt()} g, salt at most ${formatValue(t.salt)} g.")
    data.weights.lastOrNull()?.let { now ->
        appendLine("Weight: ${formatValue(now.kg)} kg." + t.goalKg?.let { " Goal weight: ${formatValue(it)} kg." }.orEmpty())
        data.weights.lastOrNull { it.date <= basis.from }?.let { appendLine("Weight on ${it.date}: ${formatValue(it.kg)} kg.") }
    }
    val days = basis.foods.flatMap { it.dates }.distinct().size
    val eaten = basis.foods.fold(Nutrients()) { sum, food -> sum + food.nutrients } * (1.0 / days)
    appendLine("Eaten on average per logged day: ${eaten.kcal.roundToInt()} kcal, protein ${eaten.protein.roundToInt()} g, carbs ${eaten.carbs.roundToInt()} g, fat ${eaten.fat.roundToInt()} g, sugar ${eaten.sugar.roundToInt()} g, fiber ${eaten.fiber.roundToInt()} g, salt ${formatValue(eaten.salt)} g.")
    appendLine()
    appendLine("Foods eaten in the period, the largest share first (number | name | score | days eaten | total amount | total kcal | per 100: kcal, protein, sugar, fiber, salt | ingredients):")
    basis.foods.take(MAX_REPORT_FOODS).forEachIndexed { i, food ->
        val saved = food.foodId?.let(data.foodsById::get)
        val per100 = food.nutrients * (100 / food.amount)
        val facts = listOf(per100.kcal, per100.protein, per100.sugar, per100.fiber, per100.salt).joinToString(", ", transform = ::formatValue)
        val score100 = food.points?.let { "$it ${Grade.of(it)}" } ?: "not scored"
        appendLine("${i + 1} | ${food.fullName} | $score100 | ${food.dates.size} | ${food.amount.roundToInt()} ${food.unit} | ${food.nutrients.kcal.roundToInt()} | $facts | ${saved?.ingredients.orEmpty().take(900)}")
    }
    appendLine()
    appendLine("Healthier foods this person knows (name | score | days eaten so far | favorite):")
    data.foods
        .filter { (it.grade ?: Grade.E) <= Grade.B && it.rating >= 0 }
        .sortedByDescending { data.usage[it.id]?.days ?: 0 }
        .take(40)
        .forEach { f ->
            val usage = data.usage[f.id]
            appendLine("${f.fullName} | ${f.points} ${f.grade} | ${usage?.days ?: 0} | ${if (liking(f, usage, today) == Liking.FAVORITE) "yes" else "no"}")
        }
    val disliked = data.foods.filter { it.rating < 0 }
    if (disliked.isNotEmpty()) appendLine("\nDislikes: " + disliked.take(40).joinToString("; ") { it.fullName })
}
