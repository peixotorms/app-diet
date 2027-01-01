package io.github.peixotorms.appdiet.domain

import java.time.LocalDate
import java.time.Period
import kotlin.math.roundToInt

/** A band of a colored scale. [tone] says how good it is, never which color it gets. */
data class Band(val label: String, val from: Double, val to: Double, val tone: Tone)

enum class Tone { LOW, GOOD, WARNING, BAD }

/** What a person can weigh, in kg. Anything else is a typing mistake. */
val bodyWeights = 20.0..400.0

fun age(birthDate: LocalDate, today: LocalDate): Int = Period.between(birthDate, today).years

fun bmi(kg: Double, heightCm: Double): Double = kg / ((heightCm / 100) * (heightCm / 100))

/** World Health Organization limits for adults. */
val bmiBands = listOf(
    Band("Underweight", 15.0, 18.5, Tone.LOW),
    Band("Balanced", 18.5, 25.0, Tone.GOOD),
    Band("Overweight", 25.0, 30.0, Tone.WARNING),
    Band("Obese", 30.0, 40.0, Tone.BAD),
)

/** Deurenberg estimate from BMI, age and sex. Off by several points for muscular people. */
fun bodyFat(bmi: Double, age: Int, sex: Sex): Double =
    (1.20 * bmi + 0.23 * age - (if (sex == Sex.MALE) 10.8 else 0.0) - 5.4).coerceAtLeast(3.0)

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
    )
}

/** The body on a day, or null without a profile. */
fun AppData.bodyOn(date: LocalDate): BodyMetrics? = profile?.let { bodyMetrics(it, weightOn(date) ?: it.startKg, date) }

/** Eating less than this for long needs a doctor's eye. */
fun lowestSafeKcal(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200
