package io.github.peixotorms.appdiet

import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat
import io.github.peixotorms.appdiet.data.BackupException
import io.github.peixotorms.appdiet.data.backupOf
import io.github.peixotorms.appdiet.data.knownFoods
import io.github.peixotorms.appdiet.data.parseBackup
import io.github.peixotorms.appdiet.data.restoredAi
import io.github.peixotorms.appdiet.data.toJson
import io.github.peixotorms.appdiet.domain.Activity
import io.github.peixotorms.appdiet.domain.Advice
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Sex
import io.github.peixotorms.appdiet.domain.Swap
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import java.time.LocalDate
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val today = LocalDate.of(2026, 12, 30)
    private val ai = AiSettings("https://api.example.com/v1", ApiFormat.RESPONSES, "secret-key", "some-model", "low")
    private val yoghurt = Food(
        id = 4, name = "Iogurte \"grego\"\nnatural", brand = "Açor", barcode = "5601234567890", category = "dairy", per100 = Nutrients(97.3, 5.0, 3.4, 3.9, 3.9, 0.0, 9.0, 0.1),
        serving = 170.0, ingredients = "milk", concerns = listOf(Concern("Sugar", "a lot", Concern.Level.HIGH)), points = 86, reason = "ok", source = NutritionSource.LABEL, rating = 1,
    )
    private val cola = Food(id = 9, name = "Cola", unit = "ml", per100 = Nutrients(kcal = 42.0), packageSize = 330.0)
    private val data = AppData(
        Profile("Zoë", Sex.FEMALE, LocalDate.of(1990, 2, 28), 165.5, today.minusYears(1), 80.25, Activity.LIGHT),
        Targets(kcal = 1850, goalKg = 72.5, goalDate = today.minusDays(9)), listOf(yoghurt, cola),
        listOf(
            Entry(1, 4, yoghurt.name, "Açor", today.minusDays(1), 170.0, "g", yoghurt.per100 * 1.7, 86),
            Entry(2, null, "Deleted food", "", today, 33.3, "ml", Nutrients(kcal = 1.0 / 3), null),
        ),
        listOf(Weight(today, 78.4)), Advice(today, "Good", listOf(Swap("Cola", "sugar", "Water", "Drink it"))),
    )
    private val file = backupOf(data, ai, withKey = true, today).toJson()

    @Test
    fun `everything comes back exactly as it was`() {
        val backup = parseBackup(file)
        assertEquals(today, backup.date)
        assertEquals(data.profile, backup.profile)
        assertEquals(data.savedTargets, backup.targets)
        assertEquals(data.foods, backup.foods)
        assertEquals(data.entries.map { it.copy(id = 0) }, backup.entries)
        assertEquals(data.loggedWeights, backup.weights)
        assertEquals(data.advice, backup.advice)
        assertEquals(ai, backup.ai)
        assertEquals(2, backup.days)
    }

    @Test
    fun `a goal of an older version has no day`() {
        val old = JSONObject(file).apply { getJSONObject("targets").remove("goalDate") }.toString()
        assertEquals(data.savedTargets!!.copy(goalDate = null), parseBackup(old).targets)
    }

    @Test
    fun `the key is only in the file when asked for`() {
        val without = backupOf(data, ai, withKey = false, today).toJson()
        assertFalse(without.contains("secret-key"))
        assertEquals(ai.copy(apiKey = ""), parseBackup(without).ai)
    }

    @Test
    fun `an empty phone makes a valid backup`() {
        val backup = parseBackup(backupOf(AppData(null, null, emptyList(), emptyList(), emptyList(), null), AiSettings(), false, today).toJson())
        assertNull(backup.profile)
        assertNull(backup.targets)
        assertEquals(0, backup.days)
    }

    @Test
    fun `wrong and damaged files are refused with a reason`() {
        fun message(text: String) = assertThrows(BackupException::class.java) { parseBackup(text) }.message!!
        assertTrue(message("").contains("not a Diet backup"))
        assertTrue(message("{}").contains("not a Diet backup"))
        assertTrue(message("PK\u0003\u0004 a zip").contains("not a Diet backup"))
        assertTrue(message(file.take(file.length / 2)).contains("not complete"))
        assertTrue(message(file.replace("\"version\": 1", "\"version\": 2")).contains("newer version"))
        assertTrue(message(file.replace("\"kg\": 78.4", "\"kg\": 784")).contains("weight 1: 784"))
        assertTrue(message(file.replace("\"amount\": 170", "\"amount\": -170")).contains("entry 1"))
        assertTrue(message(file.replace("\"food\": 4", "\"food\": 5")).contains("not in the file"))
        assertTrue(message(file.replace("2026-12-29", "2026-02-30")).contains("entry 1"))
        assertTrue(message(file.replace("\"proteinPct\": 25", "\"proteinPct\": 95")).contains("target"))
        assertTrue(message(file.replace("\"foods\"", "\"fods\"")).contains("damaged"))
    }

    @Test
    fun `foods are recognized by barcode or by name and brand`() {
        val phone = listOf(yoghurt.copy(id = 70, name = "Greek yoghurt"), cola.copy(id = 71, name = "COLA "), cola.copy(id = 72, name = "Cola", brand = "Other"))
        assertEquals(mapOf(4L to 70L, 9L to 71L), knownFoods(listOf(yoghurt, cola), phone))
        assertTrue(knownFoods(listOf(cola.copy(name = "Cola light")), phone).isEmpty())
        assertTrue(knownFoods(listOf(yoghurt), emptyList()).isEmpty())
    }

    @Test
    fun `a key never goes to a server it was not typed in for`() {
        val noKey = ai.copy(apiKey = "", model = "new")
        assertEquals(ai, restoredAi(ai, noKey, overwrite = false))
        assertEquals(noKey.copy(apiKey = "secret-key"), restoredAi(ai, noKey, overwrite = true))
        val elsewhere = noKey.copy(endpoint = "https://other.example.com/v1")
        assertEquals("", restoredAi(ai, elsewhere, overwrite = true).apiKey)
        assertEquals(ai, restoredAi(ai, null, overwrite = true))
        assertEquals(noKey, restoredAi(AiSettings(), noKey, overwrite = false))
    }
}
