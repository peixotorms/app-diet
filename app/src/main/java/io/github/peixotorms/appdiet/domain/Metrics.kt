package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import java.time.Period
import kotlin.math.roundToInt

/** A band of a colored scale. [tone] says how good it is, never which color it gets. */
data class Band(val label: String, val from: Double, val to: Double, val tone: Tone)

enum class Tone { GOOD, CAUTION, WARNING, BAD, EXTREME }

/** What a person can weigh, in kg. Anything else is a typing mistake. */
val bodyWeights = 20.0..400.0

fun age(birthDate: LocalDate, today: LocalDate): Int = Period.between(birthDate, today).years

fun bmi(kg: Double, heightCm: Double): Double = kg / ((heightCm / 100) * (heightCm / 100))

/** World Health Organization classes for adults. */
val bmiBands = listOf(
    Band("Underweight", 15.0, 18.5, Tone.WARNING),
    Band("Healthy", 18.5, 25.0, Tone.GOOD),
    Band("Overweight", 25.0, 30.0, Tone.CAUTION),
    Band("Obese I", 30.0, 35.0, Tone.WARNING),
    Band("Obese II", 35.0, 40.0, Tone.BAD),
    Band("Obese III", 40.0, 45.0, Tone.EXTREME),
)

fun healthyWeightRange(heightCm: Double): ClosedFloatingPointRange<Double> {
    val m2 = (heightCm / 100) * (heightCm / 100)
    return 18.5 * m2..24.9 * m2
}

/** Deurenberg estimate from BMI, age and sex. Off by several points for muscular people. */
fun bodyFat(bmi: Double, age: Int, sex: Sex): Double =
    (1.20 * bmi + 0.23 * age - (if (sex == Sex.MALE) 10.8 else 0.0) - 5.4).coerceAtLeast(3.0)

/** Healthy ranges by age and sex from Gallagher et al. (2000). */
fun bodyFatBands(age: Int, sex: Sex): List<Band> {
    val (low, high, obese) = when (sex) {
        Sex.FEMALE -> when {
            age < 40 -> Triple(21.0, 33.0, 39.0)
            age < 60 -> Triple(23.0, 34.0, 40.0)
            else -> Triple(24.0, 36.0, 42.0)
        }
        Sex.MALE -> when {
            age < 40 -> Triple(8.0, 20.0, 25.0)
            age < 60 -> Triple(11.0, 22.0, 28.0)
            else -> Triple(13.0, 25.0, 30.0)
        }
    }
    return listOf(
        Band("Low", low - 6, low, Tone.WARNING),
        Band("Healthy", low, high, Tone.GOOD),
        Band("High", high, obese, Tone.CAUTION),
        Band("Very high", obese, obese + 12, Tone.BAD),
    )
}

fun List<Band>.bandOf(value: Double): Band = firstOrNull { value < it.to } ?: last()

/** Energy burned at rest, Mifflin-St Jeor. */
fun restingKcal(kg: Double, heightCm: Double, age: Int, sex: Sex): Double =
    10 * kg + 6.25 * heightCm - 5 * age + if (sex == Sex.MALE) 5 else -161

data class BodyMetrics(
    val kg: Double,
    val age: Int,
    val bmi: Double,
    val bodyFat: Double,
    val restingKcal: Int,
    val maintenanceKcal: Int,
    val healthyKg: ClosedFloatingPointRange<Double>,
)

fun bodyMetrics(profile: Profile, currentKg: Double, today: LocalDate): BodyMetrics {
    val age = age(profile.birthDate, today)
    val bmi = bmi(currentKg, profile.heightCm)
    val resting = restingKcal(currentKg, profile.heightCm, age, profile.sex)
    return BodyMetrics(
        kg = currentKg,
        age = age,
        bmi = bmi,
        bodyFat = bodyFat(bmi, age, profile.sex),
        restingKcal = resting.roundToInt(),
        maintenanceKcal = (resting * profile.activity.factor).roundToInt(),
        healthyKg = healthyWeightRange(profile.heightCm),
    )
}

/** The body on a day, or null without a profile. */
fun AppData.bodyOn(date: LocalDate): BodyMetrics? = profile?.let { bodyMetrics(it, weightOn(date) ?: it.startKg, date) }

/** Eating less than this for long needs a doctor's eye. */
fun lowestSafeKcal(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200

/** A daily calorie target that moves the weight towards the goal by roughly 0.5 kg a week or less. */
fun suggestedKcal(metrics: BodyMetrics, sex: Sex, goalKg: Double?): Int {
    val change = when {
        goalKg == null -> 0.0
        goalKg < metrics.kg - 0.5 -> -minOf(500.0, metrics.maintenanceKcal * 0.2)
        goalKg > metrics.kg + 0.5 -> 300.0
        else -> 0.0
    }
    val kcal = (metrics.maintenanceKcal + change).coerceAtLeast(lowestSafeKcal(sex).toDouble())
    return (kcal / 50).roundToInt() * 50
}
