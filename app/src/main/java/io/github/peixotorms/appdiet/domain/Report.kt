package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import kotlin.math.roundToInt

const val REPORT_DAYS = 30L
private const val MONTHS = 6

/** Logged days from which 30 days say enough about someone's habits. */
private const val ENOUGH_DAYS = 20

/** Logged days from which a month can be compared with others. */
private const val DAYS_TO_COMPARE = 5

/** Smaller differences between months are chance. */
private const val REAL_CHANGE = 4

enum class Trend { BETTER, STEADY, WORSE }

data class MonthScore(val from: LocalDate, val to: LocalDate, val points: Int)

/** A food eaten in the period of a report. */
data class EatenFood(
    val name: String, val brand: String, val foodId: Long?, val points: Int?, val dates: Set<LocalDate>, val amount: Double, val unit: String, val nutrients: Nutrients,
) {
    val fullName get() = if (brand.isBlank()) name else "$name, $brand"
}

/** What a report is made from: everything that can be counted, so that the AI only has to judge it. */
data class ReportBasis(
    val from: LocalDate,
    val to: LocalDate,
    val score: HabitScore,
    /** Whether the period says enough for a full report. */
    val isFull: Boolean,
    /** Up to six periods of 30 days, the oldest first and this one last. Those with only a few logged days are left out. */
    val months: List<MonthScore>,
    val foods: List<EatenFood>,
) {
    /** Points above or below the average of the earlier months, or null when there is nothing to compare. */
    val change: Int? = months.takeIf { it.size > 1 && it.last().to == to }?.let { all -> all.last().points - all.dropLast(1).map { it.points }.average().roundToInt() }
}

fun trendOf(change: Int) = when {
    change >= REAL_CHANGE -> Trend.BETTER
    change <= -REAL_CHANGE -> Trend.WORSE
    else -> Trend.STEADY
}

/** Null when nothing with a score was eaten in the last 30 days. */
fun AppData.reportBasis(today: LocalDate): ReportBasis? {
    val from = today.minusDays(REPORT_DAYS - 1)
    val score = habitScore(from, today) ?: return null
    val months = (MONTHS - 1 downTo 0).mapNotNull { back ->
        val end = today.minusDays(back * REPORT_DAYS)
        val start = end.minusDays(REPORT_DAYS - 1)
        habitScore(start, end)?.takeIf { it.loggedDays >= DAYS_TO_COMPARE }?.let { MonthScore(start, end, it.points) }
    }
    val foods = entries.filter { it.date in from..today }.groupBy { it.foodId ?: it.name }.values
        .sortedByDescending { list -> list.sumOf { portions(it.nutrients, it.amount, it.unit) } }
        .map { list ->
            val last = list.last()
            EatenFood(
                last.name, last.brand, last.foodId, last.points, list.map { it.date }.toSet(),
                list.sumOf { it.amount }, last.unit, list.fold(Nutrients()) { sum, e -> sum + e.nutrients },
            )
        }
    return ReportBasis(from, today, score, score.loggedDays >= ENOUGH_DAYS, months, foods)
}

/** A food to eat less of, and what to have instead. */
data class Replacement(
    val food: String, val points: Int?, val days: Int, val amount: Double, val unit: String,
    /** It works against the calorie or weight goal, instead of being unhealthy. */
    val forGoal: Boolean,
    val problem: String, val replaceWith: String, val how: String,
)

/** An ingredient that adds up over the foods of a month. */
data class Alert(val name: String, val level: Concern.Level, val days: Int, val foods: List<String>, val effect: String)

/** The recommendations for 30 days. The numbers are the app's own, the words are the AI's. */
data class Report(
    val date: LocalDate,
    val points: Int,
    val loggedDays: Int,
    val isFull: Boolean,
    val change: Int?,
    val months: List<MonthScore>,
    /** Percentage of what was eaten that has a D or an E. */
    val unhealthyShare: Int,
    val summary: String,
    val processed: String,
    val replacements: List<Replacement>,
    val alerts: List<Alert>,
)
