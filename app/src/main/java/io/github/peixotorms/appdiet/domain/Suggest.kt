package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

data class Portion(val food: Food, val amount: Double) {
    val nutrients get() = food.per100 * (amount / 100)
}

/** One or two foods that fit in what is left of the day. */
data class Suggestion(val portions: List<Portion>) {
    val total = portions.fold(Nutrients()) { sum, p -> sum + p.nutrients }
}

/** Below this there is no room for a meaningful portion. */
const val MIN_KCAL_LEFT = 40.0

/**
 * Picks foods the user already knows that fit the calories, macros, sugar and salt left today. It never goes over the
 * calories. Healthier foods and favorites come first. Disliked foods are left out, and so are E foods as long as there
 * is anything else.
 */
fun suggest(data: AppData, eaten: Nutrients, today: LocalDate, limit: Int = 8): List<Suggestion> {
    val t = data.targets
    val left = Nutrients(
        kcal = t.kcal - eaten.kcal,
        fat = t.fat - eaten.fat,
        carbs = t.carbs - eaten.carbs,
        protein = t.protein - eaten.protein,
        sugar = t.sugar - eaten.sugar,
        salt = t.salt - eaten.salt,
    )
    if (left.kcal < MIN_KCAL_LEFT) return emptyList()

    class Candidate(val portion: Portion, val bonus: Double)

    val edible = data.foods.filter { it.rating >= 0 && it.per100.kcal > 5 }
    val candidates = edible.filter { (it.points ?: Grade.D.from) >= Grade.D.from }.ifEmpty { edible }
        .flatMap { food ->
            val usage = data.usage[food.id]
            val typical = usage?.typicalAmount ?: food.serving ?: if (food.isDrink) 250.0 else 100.0
            val liked = liking(food, usage, today) == Liking.FAVORITE
            val health = ((food.points ?: 50) - 60) / 100.0
            listOf(0.5, 0.75, 1.0, 1.25, 1.5)
                .map { roundAmount(typical * it) }
                .distinct()
                .map { Candidate(Portion(food, it), health * 0.6 + (if (liked) 0.12 else 0.0) - abs(it / typical - 1) * 0.1) }
        }
        .filter { it.portion.nutrients.kcal <= left.kcal }

    // Lower is better: how far the day would still be from its targets.
    fun cost(n: Nutrients, bonus: Double): Double {
        val gap = abs(left.protein - n.protein) * 4 + abs(left.carbs - n.carbs) * 4 + abs(left.fat - n.fat) * 9
        val overSugar = max(0.0, n.sugar - max(0.0, left.sugar)) / max(t.sugar, 1.0)
        val overSalt = max(0.0, n.salt - max(0.0, left.salt)) / max(t.salt, 0.1)
        return gap / left.kcal + (left.kcal - n.kcal) / left.kcal * 0.5 + overSugar * 3 + overSalt * 3 - bonus
    }

    val singles = candidates.map { cost(it.portion.nutrients, it.bonus) to it }.sortedBy { it.first }
    // Pairs are built from the usual portion of each food, best foods first, to keep the search small.
    val pool = singles.map { it.second }.groupBy { it.portion.food.id }.values.take(40).flatMap { it.take(3) }
    val scored = singles.map { (c, one) -> c to Suggestion(listOf(one.portion)) }.toMutableList()
    for (i in pool.indices) for (j in i + 1 until pool.size) {
        val a = pool[i]
        val b = pool[j]
        if (a.portion.food.id == b.portion.food.id) continue
        val total = a.portion.nutrients + b.portion.nutrients
        if (total.kcal > left.kcal) continue
        scored += cost(total, (a.bonus + b.bonus) / 2) to Suggestion(listOf(a.portion, b.portion))
    }

    // Show variety: no food more than twice, and no pair of foods twice.
    val uses = mutableMapOf<Long, Int>()
    val seen = mutableSetOf<Set<Long>>()
    val picked = mutableListOf<Suggestion>()
    for ((_, s) in scored.sortedBy { it.first }) {
        val ids = s.portions.map { it.food.id }
        if (ids.any { (uses[it] ?: 0) >= 2 } || !seen.add(ids.toSet())) continue
        ids.forEach { uses.merge(it, 1, Int::plus) }
        picked += s
        if (picked.size == limit) break
    }
    return picked
}

/** Amounts people can measure: to the gram when small, to 5 or 10 g when larger. */
fun roundAmount(amount: Double): Double {
    val step = when {
        amount < 20 -> 1
        amount < 150 -> 5
        else -> 10
    }
    return max(1, (amount / step).roundToInt()) * step.toDouble()
}

/** The next amount up or down when tapping plus or minus: small steps for small amounts. */
fun stepAmount(amount: Double, up: Boolean): Double {
    val step = when {
        amount < 20 || amount == 20.0 && !up -> 1.0
        amount < 100 || amount == 100.0 && !up -> 5.0
        else -> 10.0
    }
    val next = if (up) floor(amount / step + 1e-9) * step + step else ceil(amount / step - 1e-9) * step - step
    return max(1.0, next)
}
