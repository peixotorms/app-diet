package io.github.peixotorms.appdiet.data

import io.github.peixotorms.appdiet.ai.objects
import io.github.peixotorms.appdiet.domain.Activity
import io.github.peixotorms.appdiet.domain.Alert
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.MonthScore
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Replacement
import io.github.peixotorms.appdiet.domain.Report
import io.github.peixotorms.appdiet.domain.Sex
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

fun Report.toJson(): JSONObject = JSONObject().put("date", date.toString()).put("points", points).put("loggedDays", loggedDays).put("isFull", isFull)
    .putOpt("change", change).put("unhealthyShare", unhealthyShare).put("summary", summary).put("processed", processed)
    .put("months", JSONArray(months.map { JSONObject().put("from", it.from.toString()).put("to", it.to.toString()).put("points", it.points) }))
    .put(
        "replacements",
        JSONArray(
            replacements.map {
                JSONObject().put("food", it.food).putOpt("points", it.points).put("days", it.days).put("amount", it.amount).put("unit", it.unit)
                    .put("forGoal", it.forGoal).put("problem", it.problem).put("with", it.replaceWith).put("how", it.how)
            },
        ),
    )
    .put(
        "alerts",
        JSONArray(
            alerts.map {
                JSONObject().put("name", it.name).put("level", it.level.name).put("days", it.days).put("foods", JSONArray(it.foods)).put("effect", it.effect)
            },
        ),
    )

fun reportFrom(j: JSONObject) = Report(
    date = LocalDate.parse(j.getString("date")),
    points = j.getInt("points"),
    loggedDays = j.getInt("loggedDays"),
    isFull = j.getBoolean("isFull"),
    change = if (j.isNull("change")) null else j.getInt("change"),
    months = j.getJSONArray("months").objects().map { MonthScore(LocalDate.parse(it.getString("from")), LocalDate.parse(it.getString("to")), it.getInt("points")) },
    unhealthyShare = j.getInt("unhealthyShare"),
    summary = j.getString("summary"),
    processed = j.getString("processed"),
    replacements = j.getJSONArray("replacements").objects().map {
        Replacement(
            it.getString("food"), if (it.isNull("points")) null else it.getInt("points"), it.getInt("days"), it.getDouble("amount"), it.getString("unit"),
            it.getBoolean("forGoal"), it.getString("problem"), it.getString("with"), it.getString("how"),
        )
    },
    alerts = j.getJSONArray("alerts").objects().map { a ->
        val foods = a.getJSONArray("foods")
        Alert(a.getString("name"), Concern.Level.valueOf(a.getString("level")), a.getInt("days"), List(foods.length(), foods::getString), a.getString("effect"))
    },
)

fun concernsJson(concerns: List<Concern>) = JSONArray(
    concerns.map { JSONObject().put("name", it.name).put("why", it.why).put("level", it.level.name).putOpt("effect", it.effect.ifEmpty { null }) },
)

fun concernsFrom(j: JSONArray): List<Concern> =
    j.objects().map { Concern(it.getString("name"), it.getString("why"), Concern.Level.valueOf(it.getString("level")), it.optString("effect")) }

fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key)) null else getDouble(key)
