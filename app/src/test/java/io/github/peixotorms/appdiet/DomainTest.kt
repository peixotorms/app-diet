package io.github.peixotorms.appdiet

import io.github.peixotorms.appdiet.domain.Activity
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Liking
import io.github.peixotorms.appdiet.domain.Metric
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Range
import io.github.peixotorms.appdiet.domain.Sex
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.bandOf
import io.github.peixotorms.appdiet.domain.bmi
import io.github.peixotorms.appdiet.domain.bmiBands
import io.github.peixotorms.appdiet.domain.bodyMetrics
import io.github.peixotorms.appdiet.domain.bodyOn
import io.github.peixotorms.appdiet.domain.compare
import io.github.peixotorms.appdiet.domain.goalStart
import io.github.peixotorms.appdiet.domain.habitScore
import io.github.peixotorms.appdiet.domain.habitSeries
import io.github.peixotorms.appdiet.domain.liking
import io.github.peixotorms.appdiet.domain.nutrientSeries
import io.github.peixotorms.appdiet.domain.offenders
import io.github.peixotorms.appdiet.domain.stepAmount
import io.github.peixotorms.appdiet.domain.suggest
import io.github.peixotorms.appdiet.domain.suggestedKcal
import io.github.peixotorms.appdiet.domain.wantsToGain
import io.github.peixotorms.appdiet.domain.weightOn
import io.github.peixotorms.appdiet.domain.weightProgress
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    private val today = LocalDate.of(2026, 12, 30)
    private var nextId = 1L

    private fun data(
        entries: List<Entry> = emptyList(), weights: List<Weight> = emptyList(), foods: List<Food> = emptyList(),
        targets: Targets = Targets(), profile: Profile? = null,
    ) = AppData(profile, targets, foods, entries.sortedBy { it.date }, weights, null)

    private fun ate(name: String, daysAgo: Long, points: Int?, kcal: Double, amount: Double = 100.0, unit: String = "g", foodId: Long? = null) =
        Entry(nextId++, foodId, name, "", today.minusDays(daysAgo), amount, unit, Nutrients(kcal = kcal), points)

    // Body

    @Test
    fun `body metrics follow the published formulas`() {
        assertEquals(24.69, bmi(80.0, 180.0), 0.01)
        assertEquals("Balanced", bmiBands.bandOf(24.9).label)
        assertEquals("Overweight", bmiBands.bandOf(25.0).label)
        assertEquals("Obese", bmiBands.bandOf(60.0).label)
        val p = Profile("", Sex.MALE, LocalDate.of(1986, 12, 31), 180.0, today, 80.0, Activity.SITTING)
        val m = bodyMetrics(p, 80.0, today)
        assertEquals(39, m.age) // birthday is tomorrow
        assertEquals(1735, m.restingKcal) // 800 + 1125 - 195 + 5
        assertEquals(2082, m.maintenanceKcal)
        assertEquals(1650, suggestedKcal(m, Sex.MALE, 72.0))
        assertEquals(2100, suggestedKcal(m, Sex.MALE, null))
        assertEquals(2400, suggestedKcal(m, Sex.MALE, 90.0))
    }

    @Test
    fun `calories burned at rest follow the weight of that day`() {
        val p = Profile("", Sex.MALE, LocalDate.of(1986, 12, 31), 180.0, today.minusDays(10), 90.0, Activity.SITTING)
        val d = data(weights = listOf(Weight(today, 80.0)), profile = p)
        assertEquals(1735, d.bodyOn(today)!!.restingKcal)
        assertEquals(1785, d.bodyOn(today.minusDays(5))!!.restingKcal) // 85 kg, halfway
        assertEquals(1835, d.bodyOn(today.minusDays(30))!!.restingKcal) // before the first one: the starting weight
        assertNull(data().bodyOn(today))
    }

    // Habits

    private fun goodDays(count: Long) = (0 until count).map { ate("Chicken and vegetables", it, 90, 1800.0, 900.0) }

    private fun score(vararg extra: Entry): Int = data(goodDays(28) + extra).habitScore(today.minusDays(27), today)!!.points

    @Test
    fun `small treats now and then are nearly free`() {
        assertEquals(90, score())
        val monthly = score(ate("Chocolate", 3, 25, 110.0, 20.0), ate("Chocolate", 17, 25, 110.0, 20.0))
        assertTrue("$monthly", monthly >= 88)
    }

    @Test
    fun `a daily bad habit costs more than the same food now and then`() {
        val daily = score(*(0L..27).map { ate("Chocolate", it, 25, 80.0, 15.0) }.toTypedArray())
        val weekly = score(*(0L..27 step 7).map { ate("Chocolate", it, 25, 80.0, 15.0) }.toTypedArray())
        assertTrue("daily $daily weekly $weekly", daily <= weekly - 12)
        assertTrue("weekly $weekly", weekly >= 86)
    }

    @Test
    fun `a few binges cost more than the same number of small portions`() {
        val days = listOf(2L, 9L, 16L, 23L)
        val small = score(*days.map { ate("Chips", it, 25, 110.0, 20.0) }.toTypedArray())
        val binge = score(*days.map { ate("Chips", it, 25, 1100.0, 200.0) }.toTypedArray())
        assertTrue("small $small binge $binge", binge <= small - 12)
    }

    @Test
    fun `diet soda every day counts although it has no calories`() {
        val soda = score(*(0L..27).map { ate("Zero cola", it, 22, 1.0, 330.0, "ml") }.toTypedArray())
        assertTrue("$soda", soda <= 72)
    }

    @Test
    fun `olive oil does no harm and water does not dilute`() {
        assertTrue(score(*(0L..27).map { ate("Olive oil", it, 92, 180.0, 20.0) }.toTypedArray()) >= 90)
        val soda = (0L..27).map { ate("Zero cola", it, 22, 1.0, 330.0, "ml") }
        val water = (0L..27).map { ate("Water", it, 100, 0.0, 2000.0, "ml") }
        assertEquals(score(*soda.toTypedArray()), score(*(soda + water).toTypedArray()))
    }

    @Test
    fun `one bad day at the start is not a daily habit`() {
        val score = data(listOf(ate("Chicken", 0, 90, 600.0), ate("Chocolate", 0, 25, 80.0, 15.0))).habitScore(today, today)!!
        assertEquals(0, score.habitPenalty)
        assertNull(data().habitScore(today, today))
        assertNull(data(listOf(ate("Unknown", 0, null, 600.0))).habitScore(today, today))
    }

    @Test
    fun `letters cover the whole scale`() {
        assertEquals(listOf(Grade.E, Grade.E, Grade.D, Grade.D, Grade.C, Grade.B, Grade.A, Grade.A), listOf(0, 39, 40, 54, 55, 70, 85, 100).map(Grade::of))
        val shares = data(listOf(ate("a", 0, 90, 300.0), ate("b", 0, 10, 100.0))).habitScore(today, today)!!.shares
        assertEquals(0.75, shares[Grade.A]!!, 1e-9)
        assertEquals(1.0, shares.values.sum(), 1e-9)
    }

    @Test
    fun `offenders are ranked and explained`() {
        val list = data(
            goodDays(28) + (0L..20).map { ate("Cola", it, 10, 140.0, 330.0, "ml", 1) } +
                ate("Chips", 5, 30, 1100.0, 200.0, "g", 2) + ate("Candy", 6, 10, 40.0, 10.0, "g", 3),
        ).offenders(today.minusDays(29), today)
        assertEquals(listOf("Cola", "Chips", "Candy"), list.map { it.name })
        assertTrue(list[0].isHabit)
        assertTrue(list[1].isLarge && !list[1].isHabit)
        assertTrue(!list[2].isLarge && !list[2].isHabit)
    }

    // Charts and comparisons

    private val weights = listOf(
        Weight(today.minusYears(1), 100.0), Weight(today.minusMonths(6), 90.0), Weight(today.minusDays(40), 86.0),
        Weight(today.minusDays(20), 84.0), Weight(today.minusDays(1), 80.0),
    )

    @Test
    fun `weight is compared with a month, six months and a year ago`() {
        val rows = data(weights = weights).compare(Metric.WEIGHT, today)
        assertEquals(listOf("Previous month", "6 months ago", "Previous year"), rows.map { it.label })
        assertEquals(-20.0, rows[2].percent!!, 1e-9)
        assertEquals(-11.11, rows[1].percent!!, 0.01)
        assertTrue(rows.all { it.better == true })
        val gaining = data(weights = weights, targets = Targets(goalKg = 110.0)).compare(Metric.WEIGHT, today)
        assertTrue(gaining.all { it.better == false })
    }

    @Test
    fun `weight is also compared with the day the goal was set`() {
        fun row(goalDaysAgo: Long) = data(weights = weights, targets = Targets(goalKg = 75.0, goalDate = today.minusDays(goalDaysAgo)))
            .compare(Metric.WEIGHT, today).last()
        assertEquals("Since you set your goal", row(20).label)
        assertEquals(84.0, row(20).then!!, 0.0)
        assertEquals(-4.0, row(20).change!!, 1e-9)
        assertEquals(true, row(20).better)
        // Set today: nothing has changed yet.
        assertEquals(0.0, row(0).change!!, 0.0)
        assertNull(row(0).better)
    }

    @Test
    fun `progress compares the last weigh-in with the one closest to 30 days ago`() {
        fun weighed(vararg days: Pair<Long, Double>, goal: Double? = null) =
            data(weights = days.map { (ago, kg) -> Weight(today.minusDays(ago), kg) }, targets = Targets(goalKg = goal))
        val d = weighed(90L to 90.0, 38L to 86.0, 24L to 85.0, 2L to 82.0)
        val p = d.weightProgress(today)!!
        assertEquals(82.0, p.now.kg, 0.0)
        assertEquals(85.0, p.then!!.kg, 0.0)
        assertEquals(true, p.better)
        // On an earlier day, only what was known then.
        assertEquals(90.0, d.weightProgress(today.minusDays(38))!!.then!!.kg, 0.0)
        assertNull(d.weightProgress(today.minusDays(91)))
        // The last weigh-in is never compared with itself, even when it is the closest one.
        val old = weighed(75L to 80.0, 30L to 81.0).weightProgress(today)!!
        assertEquals(80.0, old.then!!.kg, 0.0)
        assertEquals(false, old.better)
        assertEquals(true, weighed(75L to 80.0, 30L to 81.0, goal = 90.0).weightProgress(today)!!.better)
        assertNull(weighed(3L to 80.0).weightProgress(today)!!.then)
        assertNull(weighed(30L to 80.0, 0L to 80.0).weightProgress(today)!!.better)
    }

    @Test
    fun `the goal counts from the weight on the day it was saved`() {
        val years = listOf(Weight(today.minusYears(6), 104.7), Weight(today.minusYears(2), 126.0), Weight(today.minusDays(9), 112.0), Weight(today, 111.0))
        fun start(goalDaysAgo: Long?, weights: List<Weight> = years, profile: Profile? = null) =
            data(weights = weights, targets = Targets(goalKg = 105.0, goalDate = goalDaysAgo?.let(today::minusDays)), profile = profile)
        assertEquals(111.0, start(0).goalStart!!.kg, 0.0)
        assertEquals(112.0, start(9).goalStart!!.kg, 0.0)
        assertEquals(112.0, start(3).goalStart!!.kg, 0.0) // no weigh-in that day: the last one before it
        assertEquals(104.7, start(3000).goalStart!!.kg, 0.0) // before the first one
        assertNull(start(0, emptyList()).goalStart)
        // The lighter weights from years ago do not turn losing into gaining.
        assertFalse(start(0).wantsToGain)
        assertTrue(start(3000).wantsToGain)
        // A goal of an older version counts from the start in the profile.
        val p = Profile("", Sex.MALE, LocalDate.of(1986, 12, 31), 180.0, today.minusDays(20), 113.5, Activity.SITTING)
        assertEquals(113.5, start(null, profile = p).goalStart!!.kg, 0.0)
        assertEquals(104.7, start(null).goalStart!!.kg, 0.0)
    }

    @Test
    fun `weight between weigh-ins is on a straight line`() {
        val d = data(weights = weights)
        assertEquals(85.0, d.weightOn(today.minusDays(30))!!, 1e-9)
        assertEquals(80.0, d.weightOn(today)!!, 0.0)
        assertNull(d.weightOn(today.minusYears(2)))
        assertNull(data().compare(Metric.WEIGHT, today).first().percent)
    }

    @Test
    fun `starting weight is part of the series unless that day was weighed`() {
        val p = Profile("", Sex.FEMALE, LocalDate.of(1990, 1, 1), 165.0, today.minusDays(50), 88.0, Activity.LIGHT)
        assertEquals(88.0, data(weights = weights.takeLast(3), profile = p).weights.first().kg, 0.0)
        val weighed = listOf(Weight(p.startDate, 87.5))
        assertEquals(weighed, data(weights = weighed, profile = p).weights)
    }

    @Test
    fun `calories are better when closer to the goal`() {
        val then = (365L..380).map { ate("x", it, 80, 3000.0) }
        val now = (0L..10).map { ate("x", it, 80, 2100.0) }
        val rows = data(then + now).compare(Metric.CALORIES, today)
        assertNull(rows[0].change)
        assertEquals(-30.0, rows[2].percent!!, 1e-9)
        assertEquals(true, rows[2].better)
    }

    @Test
    fun `long ranges are grouped and average only logged days`() {
        val d = data((0L..800 step 2).map { ate("x", it, 80, 2000.0) })
        // Every range has all the days, so the chart can be moved back to the first one.
        assertEquals(401, d.nutrientSeries(Metric.CALORIES, Range.WEEK, today).size)
        val weeks = d.nutrientSeries(Metric.CALORIES, Range.QUARTER, today)
        assertEquals(115, weeks.size)
        assertTrue(weeks.zipWithNext().all { (a, b) -> a.to.plusDays(1) == b.from })
        val all = d.nutrientSeries(Metric.CALORIES, Range.ALL, today)
        assertEquals(27, all.size)
        assertTrue(all.all { it.value == 2000.0 })
        assertEquals(today, all.last().to)
        Range.entries.forEach { assertEquals(today, d.habitSeries(it, today).last().to) }
        assertTrue(data().nutrientSeries(Metric.CALORIES, Range.ALL, today).isEmpty())
    }

    // Suggestions

    private fun food(id: Long, name: String, per100: Nutrients, points: Int, rating: Int = 0, unit: String = "g") =
        Food(id = id, name = name, per100 = per100, points = points, rating = rating, unit = unit, serving = 100.0)

    private val foods = listOf(
        food(1, "Chicken", Nutrients(kcal = 165.0, protein = 31.0, fat = 3.6), 90),
        food(2, "Rice", Nutrients(kcal = 130.0, carbs = 28.0, protein = 2.7), 80),
        food(3, "Candy", Nutrients(kcal = 400.0, carbs = 98.0, sugar = 90.0), 8),
        food(4, "Liver", Nutrients(kcal = 135.0, protein = 21.0), 88, rating = -1),
        food(5, "Ham", Nutrients(kcal = 110.0, protein = 20.0, salt = 3.0), 30),
    )

    @Test
    fun `suggestions fit what is left`() {
        val eaten = Nutrients(kcal = 1600.0, protein = 90.0, carbs = 180.0, fat = 60.0, sugar = 85.0, salt = 4.8)
        val d = data(foods = foods)
        val ideas = suggest(d, eaten, today)
        assertTrue(ideas.isNotEmpty())
        assertTrue(ideas.all { it.total.kcal <= 400.0 })
        assertTrue(ideas.none { idea -> idea.portions.any { it.food.name == "Liver" } })
        assertTrue(ideas.none { idea -> idea.portions.any { it.food.name in listOf("Candy", "Ham") } })
        // With nothing better at hand, they are still offered.
        assertEquals(setOf("Candy", "Ham"), suggest(data(foods = foods.filter { it.points!! < 40 }), eaten, today).flatMap { i -> i.portions.map { it.food.name } }.toSet())
        assertEquals(ideas.size, ideas.map { i -> i.portions.map { it.food.id }.toSet() }.toSet().size)
    }

    @Test
    fun `plus and minus use steps that suit the amount`() {
        assertEquals(listOf(6.0, 20.0, 25.0, 100.0, 110.0, 180.0), listOf(5.0, 19.0, 20.0, 98.0, 100.0, 178.0).map { stepAmount(it, up = true) })
        assertEquals(listOf(1.0, 19.0, 20.0, 95.0, 100.0, 170.0), listOf(1.0, 20.0, 25.0, 100.0, 110.0, 178.0).map { stepAmount(it, up = false) })
    }

    @Test
    fun `no suggestions once the day is full`() {
        assertTrue(suggest(data(foods = foods), Nutrients(kcal = 1990.0), today).isEmpty())
        assertTrue(suggest(data(), Nutrients(), today).isEmpty())
    }

    @Test
    fun `favorites follow habits and the thumbs win`() {
        val entries = (0L..5).map { ate("Chicken", it, 90, 165.0, foodId = 1) } + ate("Rice", 120, 80, 130.0, foodId = 2) + ate("Candy", 1, 8, 40.0, foodId = 3)
        val usage = data(entries, foods = foods).usage
        fun like(f: Food) = liking(f, usage[f.id], today)
        assertEquals(Liking.FAVORITE, like(foods[0]))
        assertEquals(Liking.LESS, like(foods[1]))
        assertEquals(Liking.NEUTRAL, like(foods[2]))
        assertEquals(Liking.LESS, like(foods[0].copy(rating = -1)))
        assertEquals(Liking.FAVORITE, like(foods[1].copy(rating = 1)))
        assertNotNull(usage[1])
        assertEquals(6, usage[1]!!.days)
    }
}
