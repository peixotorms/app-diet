package io.github.peixotorms.appdiet.domain

import java.time.LocalDate

/** Energy in kcal, everything else in grams. */
data class Nutrients(
    val kcal: Double = 0.0,
    val fat: Double = 0.0,
    val satFat: Double = 0.0,
    val carbs: Double = 0.0,
    val sugar: Double = 0.0,
    val fiber: Double = 0.0,
    val protein: Double = 0.0,
    val salt: Double = 0.0,
) {
    operator fun plus(o: Nutrients) = Nutrients(
        kcal + o.kcal, fat + o.fat, satFat + o.satFat, carbs + o.carbs,
        sugar + o.sugar, fiber + o.fiber, protein + o.protein, salt + o.salt,
    )

    operator fun times(f: Double) = Nutrients(
        kcal * f, fat * f, satFat * f, carbs * f, sugar * f, fiber * f, protein * f, salt * f,
    )
}

/**
 * An ingredient worth knowing about, such as an artificial sweetener. [why] is a few words from when the food was read.
 * [effect] is a paragraph on what it does to health, empty until the food is opened for the first time.
 */
data class Concern(val name: String, val why: String, val level: Level, val effect: String = "") {
    enum class Level { LOW, MEDIUM, HIGH }
}

enum class NutritionSource { LABEL, ESTIMATE, MANUAL }

data class Food(
    val id: Long = 0,
    val name: String,
    val brand: String = "",
    val barcode: String = "",
    val category: String = "",
    /** "g" or "ml": what amounts of this food are measured in. */
    val unit: String = "g",
    /** Per 100 g or 100 ml. */
    val per100: Nutrients,
    val serving: Double? = null,
    val packageSize: Double? = null,
    /** What one of several equal parts in the package weighs, like one brownie. The AI saves it and gets it with every request. */
    val piece: Double? = null,
    val ingredients: String = "",
    val concerns: List<Concern> = emptyList(),
    /** 0 (harmful) to 100 (whole food), or null when it was never scored. */
    val points: Int? = null,
    val reason: String = "",
    val source: NutritionSource = NutritionSource.ESTIMATE,
    /** What the user said: 1 liked, -1 disliked, 0 no opinion. */
    val rating: Int = 0,
) {
    val fullName get() = if (brand.isBlank()) name else "$name, $brand"
    val isDrink get() = unit == "ml"
}

/** Something eaten. Nutrients are for the whole amount, as they were on that day. */
data class Entry(
    val id: Long = 0,
    val foodId: Long?,
    val name: String,
    val brand: String,
    val date: LocalDate,
    val amount: Double,
    val unit: String,
    val nutrients: Nutrients,
    val points: Int?,
)

data class Weight(val date: LocalDate, val kg: Double)

enum class Sex { FEMALE, MALE }

enum class Activity(val factor: Double, val label: String, val detail: String) {
    SITTING(1.2, "Mostly sitting", "Desk work, little exercise"),
    LIGHT(1.375, "Lightly active", "Exercise 1 to 3 days a week"),
    MODERATE(1.55, "Active", "Exercise 3 to 5 days a week"),
    HIGH(1.725, "Very active", "Exercise 6 to 7 days a week"),
}

data class Profile(
    val name: String,
    val sex: Sex,
    val birthDate: LocalDate,
    val heightCm: Double,
    val startDate: LocalDate,
    val startKg: Double,
    val activity: Activity,
)

data class Targets(
    val kcal: Int = 2000,
    val proteinPct: Int = 25,
    val carbsPct: Int = 45,
    val fatPct: Int = 30,
    val sugar: Double = 90.0,
    val salt: Double = 5.0,
    val goalKg: Double? = null,
    /** The day this goal weight was saved. Null for goals of versions before 1.2.5. */
    val goalDate: LocalDate? = null,
) {
    val protein get() = kcal * proteinPct / 100.0 / 4
    val carbs get() = kcal * carbsPct / 100.0 / 4
    val fat get() = kcal * fatPct / 100.0 / 9
}

/** Everything the app knows, loaded in one go. Rebuilt after each change. */
class AppData(
    val profile: Profile?,
    /** Null until the user saves their own. */
    val savedTargets: Targets?,
    val foods: List<Food>,
    /** Oldest first. */
    val entries: List<Entry>,
    val loggedWeights: List<Weight>,
    val report: Report?,
) {
    val targets = savedTargets ?: Targets()
    val foodsById = foods.associateBy { it.id }
    val entriesByDay: Map<LocalDate, List<Entry>> = entries.groupBy { it.date }
    val totalsByDay: Map<LocalDate, Nutrients> =
        entriesByDay.mapValues { (_, list) -> list.fold(Nutrients()) { sum, e -> sum + e.nutrients } }
    val habitDays: Map<LocalDate, HabitDay> = entriesByDay.mapValues { (_, list) -> habitDay(list) }

    /** Logged weights, with the starting weight from the profile in its place. Oldest first. */
    val weights: List<Weight> = run {
        val start = profile?.let { Weight(it.startDate, it.startKg) }
        if (start == null || loggedWeights.any { it.date == start.date }) loggedWeights
        else (loggedWeights + start).sortedBy { it.date }
    }
    val usage: Map<Long, FoodUsage> = foodUsage(entries)

    fun totals(date: LocalDate) = totalsByDay[date] ?: Nutrients()
}
