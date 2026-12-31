package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class Range(val label: String, val short: String, val days: Long?) {
    WEEK("1 week", "1W", 7),
    MONTH("1 month", "1M", 30),
    QUARTER("3 months", "3M", 91),
    HALF("6 months", "6M", 182),
    YEAR("1 year", "1Y", 365),
    TWO_YEARS("2 years", "2Y", 730),
    ALL("All time", "All", null),
    ;

    fun start(today: LocalDate, first: LocalDate?): LocalDate =
        if (days != null) today.minusDays(days - 1) else minOf(first ?: today, today.minusDays(6))
}

enum class Metric(val label: String, val unit: String) {
    WEIGHT("Weight", "kg"),
    CALORIES("Calories", "kcal"),
    PROTEIN("Protein", "g"),
    CARBS("Carbs", "g"),
    FAT("Fat", "g"),
    SUGAR("Sugar", "g"),
    SALT("Salt", "g"),
    ;

    fun of(n: Nutrients): Double = when (this) {
        WEIGHT -> error("Weight is not a nutrient")
        CALORIES -> n.kcal
        PROTEIN -> n.protein
        CARBS -> n.carbs
        FAT -> n.fat
        SUGAR -> n.sugar
        SALT -> n.salt
    }

    fun goal(t: Targets): Double? = when (this) {
        WEIGHT -> t.goalKg
        CALORIES -> t.kcal.toDouble()
        PROTEIN -> t.protein
        CARBS -> t.carbs
        FAT -> t.fat
        SUGAR -> t.sugar
        SALT -> t.salt
    }
}

/** A value for the days [from]..[to]; a single day when they are the same. */
data class Point(val from: LocalDate, val to: LocalDate, val value: Double)

/** Averages of the logged days since the first one. The points are days on the short ranges, then weeks, then months. */
fun AppData.nutrientSeries(metric: Metric, range: Range, today: LocalDate): List<Point> {
    val first = entries.firstOrNull()?.date ?: return emptyList()
    val span = range.days ?: (ChronoUnit.DAYS.between(first, today) + 1)
    val points = mutableListOf<Point>()
    var to = today
    while (to >= first) {
        val from = when {
            span <= 31 -> to
            span <= 370 -> to.minusDays(6)
            else -> to.withDayOfMonth(1)
        }
        average(metric, from, to)?.let { points += Point(from, to, it) }
        to = from.minusDays(1)
    }
    return points.reversed()
}

/** Average per logged day, or null when nothing was logged. */
fun AppData.average(metric: Metric, from: LocalDate, to: LocalDate): Double? {
    var sum = 0.0
    var days = 0
    var day = from
    while (day <= to) {
        totalsByDay[day]?.let { sum += metric.of(it); days++ }
        day = day.plusDays(1)
    }
    return if (days == 0) null else sum / days
}

fun AppData.weightSeries(today: LocalDate): List<Point> = weights.filter { it.date <= today }.map { Point(it.date, it.date, it.kg) }

/** The weight on a day, drawn as a straight line between the weigh-ins around it. Null before the first one. */
fun AppData.weightOn(date: LocalDate): Double? {
    val after = weights.indexOfFirst { it.date >= date }
    if (after == -1) return weights.lastOrNull()?.kg
    val b = weights[after]
    if (b.date == date) return b.kg
    if (after == 0) return null
    val a = weights[after - 1]
    val t = ChronoUnit.DAYS.between(a.date, date).toDouble() / ChronoUnit.DAYS.between(a.date, b.date)
    return a.kg + (b.kg - a.kg) * t
}

/** [then] against [now]. [better] is null when there is no real change. */
data class Comparison(val label: String, val then: Double?, val now: Double?, val better: Boolean?) {
    val change get() = if (then != null && now != null) now - then else null
    val percent get() = change?.let { if (then == 0.0) null else it / then!! * 100 }
}

fun AppData.compare(metric: Metric, today: LocalDate): List<Comparison> {
    val past = listOf(
        "Previous month" to today.minusMonths(1),
        "6 months ago" to today.minusMonths(6),
        "Previous year" to today.minusYears(1),
    )
    if (metric == Metric.WEIGHT) {
        val now = weightOn(today)
        val rows = past.map { (label, date) -> comparison(metric, label, weightOn(date), now) }
        return if (targets.goalKg == null) rows else rows + comparison(metric, "Since you set your goal", goalStart?.kg, now)
    }
    val now = average(metric, today.minusDays(29), today)
    return past.map { (label, date) -> comparison(metric, label, average(metric, date.minusDays(29), date), now) }
}

private fun AppData.comparison(metric: Metric, label: String, then: Double?, now: Double?): Comparison {
    val better = if (then == null || now == null || abs(now - then) < 0.05) null else isBetter(metric, then, now)
    return Comparison(label, then, now, better)
}

/** The last weigh-in up to a day, and the other one closest to 30 days before that day. [better] is null when there is no real change. */
data class WeightProgress(val now: Weight, val then: Weight?, val better: Boolean?)

fun AppData.weightProgress(date: LocalDate): WeightProgress? {
    val known = weights.filter { it.date <= date }
    val now = known.lastOrNull() ?: return null
    val then = known.dropLast(1).minByOrNull { abs(ChronoUnit.DAYS.between(date.minusDays(30), it.date)) }
    return WeightProgress(now, then, comparison(Metric.WEIGHT, "", then?.kg, now.kg).better)
}

/** What the way to the goal counts from: the weight on the day the goal was saved. Older goals have no day and count from the start in the profile. */
val AppData.goalStart: Weight?
    get() {
        val day = targets.goalDate ?: profile?.startDate
        return weights.lastOrNull { day != null && it.date <= day } ?: weights.firstOrNull()
    }

/** Losing weight is progress unless the goal is above the weight it started from. */
val AppData.wantsToGain: Boolean
    get() = targets.goalKg?.let { goal -> goalStart?.let { goal > it.kg } } ?: false

private fun AppData.isBetter(metric: Metric, then: Double, now: Double): Boolean = when (metric) {
    Metric.WEIGHT -> if (wantsToGain) now > then else now < then
    Metric.SUGAR, Metric.SALT -> now < then
    else -> metric.goal(targets)!!.let { goal -> abs(now - goal) < abs(then - goal) }
}

/** Habit score since the first scored day. Each point looks back a week, or a month on the long ranges, so one day never decides it. */
fun AppData.habitSeries(range: Range, today: LocalDate): List<Point> {
    val first = habitDays.keys.minOrNull() ?: return emptyList()
    val span = range.days ?: (ChronoUnit.DAYS.between(first, today) + 1)
    val step = when {
        span <= 92 -> 1L
        span <= 370 -> 7L
        else -> 30L
    }
    val window = if (step == 30L) 30L else 7L
    val points = mutableListOf<Point>()
    var day = today
    while (day >= first) {
        habitScore(day.minusDays(window - 1), day)?.let { points += Point(day.minusDays(window - 1), day, it.points.toDouble()) }
        day = day.minusDays(step)
    }
    return points.reversed()
}
