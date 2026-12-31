package io.github.peixotorms.appdiet.data

import io.github.peixotorms.appdiet.ai.objects
import io.github.peixotorms.appdiet.domain.Activity
import io.github.peixotorms.appdiet.domain.Advice
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Sex
import io.github.peixotorms.appdiet.domain.Swap
import io.github.peixotorms.appdiet.domain.Targets
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

// How these look as JSON, both in the database and in backup files. Reading throws when something is missing or wrong.

fun Profile.toJson(): JSONObject = JSONObject().put("name", name).put("sex", sex.name).put("birthDate", birthDate.toString())
    .put("heightCm", heightCm).put("startDate", startDate.toString()).put("startKg", startKg).put("activity", activity.name)

fun profileFrom(j: JSONObject) = Profile(
    name = j.getString("name"),
    sex = Sex.valueOf(j.getString("sex")),
    birthDate = LocalDate.parse(j.getString("birthDate")),
    heightCm = j.getDouble("heightCm"),
    startDate = LocalDate.parse(j.getString("startDate")),
    startKg = j.getDouble("startKg"),
    activity = Activity.valueOf(j.getString("activity")),
)

fun Targets.toJson(): JSONObject = JSONObject().put("kcal", kcal).put("proteinPct", proteinPct).put("carbsPct", carbsPct)
    .put("fatPct", fatPct).put("sugar", sugar).put("salt", salt).putOpt("goalKg", goalKg)
    .putOpt("goalDate", goalDate?.toString())

fun targetsFrom(j: JSONObject) = Targets(
    kcal = j.getInt("kcal"),
    proteinPct = j.getInt("proteinPct"),
    carbsPct = j.getInt("carbsPct"),
    fatPct = j.getInt("fatPct"),
    sugar = j.getDouble("sugar"),
    salt = j.getDouble("salt"),
    goalKg = j.doubleOrNull("goalKg"),
    goalDate = if (j.isNull("goalDate")) null else LocalDate.parse(j.getString("goalDate")),
)

fun Advice.toJson(): JSONObject = JSONObject().put("date", date.toString()).put("summary", summary).put(
    "swaps",
    JSONArray(swaps.map { JSONObject().put("food", it.food).put("problem", it.problem).put("with", it.replaceWith).put("how", it.how) }),
)

fun adviceFrom(j: JSONObject) = Advice(
    date = LocalDate.parse(j.getString("date")),
    summary = j.getString("summary"),
    swaps = j.getJSONArray("swaps").objects()
        .map { Swap(it.getString("food"), it.getString("problem"), it.getString("with"), it.getString("how")) },
)

fun concernsJson(concerns: List<Concern>) = JSONArray(
    concerns.map { JSONObject().put("name", it.name).put("why", it.why).put("level", it.level.name) },
)

fun concernsFrom(j: JSONArray): List<Concern> =
    j.objects().map { Concern(it.getString("name"), it.getString("why"), Concern.Level.valueOf(it.getString("level"))) }

fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key)) null else getDouble(key)
