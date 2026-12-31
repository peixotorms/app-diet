package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/** Health letter of a food, or of eating habits over a period. */
enum class Grade(val from: Int, val title: String, val meaning: String) {
    A(85, "Whole food", "Whole or barely processed, nothing added that worries. Fruit, vegetables, plain meat and fish, eggs, nuts, extra virgin olive oil."),
    B(70, "Good", "Simply made from a short list of kitchen ingredients. Cheese, plain yoghurt, wholegrain bread, fish canned in olive oil."),
    C(55, "Fair", "Processed, with some refined ingredients, or a moderate amount of salt or sugar, and few mild additives."),
    D(40, "Poor", "Heavily processed, with several additives or a lot of sugar, salt or refined oil. Keep it occasional."),
    E(0, "Bad", "Made mostly from industrial ingredients such as sweeteners, colours and nitrites, or very high in sugar or salt. Soft drinks, candy, chips, many cured meats."),
    ;

    companion object {
        fun of(points: Int): Grade = entries.first { points >= it.from }
    }
}

val Food.grade get() = points?.let(Grade::of)
val Entry.grade get() = points?.let(Grade::of)

/** Foods below C are the ones that count against habits. */
private const val UNHEALTHY_BELOW = 55

/** Bites this small (in portions) do not make a day an unhealthy one. */
private const val TRACE_PORTION = 0.05

/** How much one unhealthy portion weighs. Within E, the worst foods such as sugary cola weigh more than the rest. */
private fun harm(points: Int): Double = when {
    points >= UNHEALTHY_BELOW -> 0.0
    points >= Grade.D.from -> 0.4
    points >= 20 -> 0.7
    else -> 1.0
}

/**
 * Size of what was eaten, in portions. Calories alone would make a can of diet soda weigh nothing, and grams alone
 * would make a spoon of oil weigh nothing, so the larger of the two counts: 100 kcal, 200 g or 250 ml is one portion.
 */
fun portions(nutrients: Nutrients, amount: Double, unit: String): Double =
    max(nutrients.kcal / 100, amount / if (unit == "ml") 250 else 200)

/** Water, plain tea and the like are healthy but would drown everything else, so they are left out. */
private fun isPlainDrink(e: Entry) =
    e.unit == "ml" && e.nutrients.kcal / max(e.amount, 1.0) < 0.05 && (e.points ?: 0) >= Grade.A.from

/** One day's contribution to the habit score. */
data class HabitDay(
    val portions: Double,
    val pointPortions: Double,
    /** Unhealthy portions, weighted by how bad they are. */
    val load: Double,
    /** The worst food of the day, 0 to 1. */
    val worst: Double,
    val byGrade: Map<Grade, Double>,
)

fun habitDay(entries: List<Entry>): HabitDay {
    var portions = 0.0
    var pointPortions = 0.0
    var load = 0.0
    var worst = 0.0
    val byGrade = mutableMapOf<Grade, Double>()
    for (e in entries) {
        val points = e.points ?: continue
        if (isPlainDrink(e)) continue
        val size = portions(e.nutrients, e.amount, e.unit)
        portions += size
        pointPortions += size * points
        byGrade.merge(Grade.of(points), size, Double::plus)
        load += size * harm(points)
        if (size >= TRACE_PORTION) worst = max(worst, harm(points))
    }
    return HabitDay(portions, pointPortions, load, worst, byGrade)
}

/**
 * How healthy the eating was over a period, 0 to 100.
 *
 * It starts from the average score of everything eaten, weighted by quantity, and then takes points off for two
 * different problems:
 *  - [quantityPenalty], up to 30: large amounts of unhealthy food in a day. About one small portion a day is free, so
 *    a treat now and then costs nothing and a binge does.
 *  - [habitPenalty], up to 25: how many days a week include unhealthy food, whatever the amount. Up to about one and
 *    a half days a week is free, every day costs the most.
 */
data class HabitScore(
    val points: Int,
    val quality: Int,
    val quantityPenalty: Int,
    val habitPenalty: Int,
    val loggedDays: Int,
    val unhealthyDays: Int,
    /** Share of what was eaten per letter, adding up to 1. */
    val shares: Map<Grade, Double>,
) {
    val grade get() = Grade.of(points)

    /** Percentage of what was eaten that has a D or an E. */
    val unhealthyShare get() = (((shares[Grade.D] ?: 0.0) + (shares[Grade.E] ?: 0.0)) * 100).roundToInt()
}

private const val FREE_DAILY_LOAD = 0.75
private const val FREE_DAYS_PER_WEEK = 1.5

fun habitScore(days: Collection<HabitDay>): HabitScore? {
    val logged = days.filter { it.portions > 0 }
    if (logged.isEmpty()) return null
    val portions = logged.sumOf { it.portions }
    val quality = logged.sumOf { it.pointPortions } / portions

    // With only a few days logged, one bad day must not read as "every day".
    val weeks = max(logged.size, 7) / 7.0
    val excessPerWeek = logged.sumOf { max(0.0, it.load - FREE_DAILY_LOAD) } / weeks
    val quantityPenalty = 30 * (1 - exp(-excessPerWeek / 12))
    val harmfulDaysPerWeek = logged.sumOf { it.worst } / weeks
    val habitPenalty = 25 * ((harmfulDaysPerWeek - FREE_DAYS_PER_WEEK) / (7 - FREE_DAYS_PER_WEEK)).coerceIn(0.0, 1.0)

    return HabitScore(
        points = (quality - quantityPenalty - habitPenalty).roundToInt().coerceIn(0, 100),
        quality = quality.roundToInt(),
        quantityPenalty = quantityPenalty.roundToInt(),
        habitPenalty = habitPenalty.roundToInt(),
        loggedDays = logged.size,
        unhealthyDays = logged.count { it.worst > 0 },
        shares = Grade.entries.associateWith { g -> logged.sumOf { it.byGrade[g] ?: 0.0 } / portions },
    )
}

fun AppData.habitScore(from: LocalDate, to: LocalDate): HabitScore? =
    habitScore(generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.mapNotNull(habitDays::get).toList())

/** An unhealthy food eaten in the period, and why it matters. */
data class Offender(
    val name: String,
    val foodId: Long?,
    val points: Int,
    val days: Int,
    val amount: Double,
    val unit: String,
    val daysPerWeek: Double,
    /** Weighted portions beyond what is harmless, plus a share for being a habit. Larger is worse. */
    val impact: Double,
) {
    val isHabit get() = daysPerWeek >= 3
    val isLarge get() = days > 0 && impact / days > 1.5
}

fun AppData.offenders(from: LocalDate, to: LocalDate): List<Offender> {
    val inRange = entries.filter { it.date in from..to }
    val loggedDays = inRange.distinctBy { it.date }.size
    return inRange
        .filter { (it.points ?: 100) < UNHEALTHY_BELOW }
        .groupBy { it.foodId ?: it.name }
        .map { (_, list) ->
            val last = list.last()
            val days = list.distinctBy { it.date }.size
            val load = list.sumOf { portions(it.nutrients, it.amount, it.unit) * harm(it.points!!) }
            Offender(
                name = if (last.brand.isBlank()) last.name else "${last.name}, ${last.brand}",
                foodId = last.foodId,
                points = last.points!!,
                days = days,
                amount = list.sumOf { it.amount },
                unit = last.unit,
                daysPerWeek = days / (max(loggedDays, 7) / 7.0),
                impact = load + days * harm(last.points) * 0.5,
            )
        }
        .sortedByDescending { it.impact }
}

data class FoodUsage(val days: Int, val lastDate: LocalDate, val typicalAmount: Double, val recentDates: List<LocalDate>)

fun foodUsage(entries: List<Entry>): Map<Long, FoodUsage> =
    entries.filter { it.foodId != null }.groupBy { it.foodId!! }.mapValues { (_, list) ->
        val dates = list.map { it.date }.distinct().sortedDescending()
        val amounts = list.takeLast(9).map { it.amount }.sorted()
        FoodUsage(dates.size, dates.first(), amounts[amounts.size / 2], dates.take(60))
    }

enum class Liking { FAVORITE, NEUTRAL, LESS }

/** The user's own thumbs up or down wins. Otherwise it follows how often, and how recently, a food was eaten. */
fun liking(food: Food, usage: FoodUsage?, today: LocalDate): Liking {
    if (food.rating > 0) return Liking.FAVORITE
    if (food.rating < 0) return Liking.LESS
    usage ?: return Liking.NEUTRAL
    val frequency = usage.recentDates.sumOf { d ->
        Math.pow(0.5, ChronoUnit.DAYS.between(d, today).coerceAtLeast(0) / 45.0)
    }
    return when {
        usage.days >= 3 && frequency >= 1.5 -> Liking.FAVORITE
        frequency < 0.5 -> Liking.LESS
        else -> Liking.NEUTRAL
    }
}
