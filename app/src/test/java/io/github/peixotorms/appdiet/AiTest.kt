package io.github.peixotorms.appdiet

import io.github.peixotorms.appdiet.ai.AiException
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat
import io.github.peixotorms.appdiet.ai.Pork
import io.github.peixotorms.appdiet.ai.findExisting
import io.github.peixotorms.appdiet.ai.foodRequest
import io.github.peixotorms.appdiet.ai.formatValue
import io.github.peixotorms.appdiet.ai.httpError
import io.github.peixotorms.appdiet.ai.merge
import io.github.peixotorms.appdiet.ai.parseExplanation
import io.github.peixotorms.appdiet.ai.parseFoodReply
import io.github.peixotorms.appdiet.ai.parsePorkReply
import io.github.peixotorms.appdiet.ai.parseReport
import io.github.peixotorms.appdiet.ai.porkRequest
import io.github.peixotorms.appdiet.ai.replyText
import io.github.peixotorms.appdiet.ai.reportRequest
import io.github.peixotorms.appdiet.ai.requestBody
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.Trend
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.reportBasis
import io.github.peixotorms.appdiet.domain.trendOf
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTest {
    private val settings = AiSettings("https://api.example.com/v1", ApiFormat.CHAT, "key", "some-model", "high")
    private val today = LocalDate.of(2026, 12, 30)
    private fun parse(text: String) = parseFoodReply(text, today.minusDays(2), today)
    private val photo = "data:image/jpeg;base64,AAAA"

    @Test
    fun `endpoint accepts a base address or a full one`() {
        val chat = "https://api.example.com/v1/chat/completions"
        assertEquals(chat, settings.url)
        assertEquals(chat, settings.copy(endpoint = " https://api.example.com/v1/ ").url)
        assertEquals(chat, settings.copy(endpoint = chat).url)
        assertEquals(chat, settings.copy(endpoint = "https://api.example.com/v1/responses").url)
        assertEquals(chat, settings.copy(endpoint = "api.example.com/v1").url)
        assertEquals("http://10.0.0.5:1234/v1/responses", AiSettings("http://10.0.0.5:1234/v1", ApiFormat.RESPONSES).url)
    }

    @Test
    fun `chat request has the photo and the effort`() {
        val body = requestBody(settings, "rules", "note", listOf(photo))
        assertEquals("some-model", body.getString("model"))
        assertEquals("high", body.getString("reasoning_effort"))
        val messages = body.getJSONArray("messages")
        assertEquals("rules", messages.getJSONObject(0).getString("content"))
        val content = messages.getJSONObject(1).getJSONArray("content")
        assertEquals("note", content.getJSONObject(0).getString("text"))
        assertEquals(photo, content.getJSONObject(1).getJSONObject("image_url").getString("url"))
    }

    @Test
    fun `responses request has the photo and the effort and is not stored`() {
        val body = requestBody(settings.copy(format = ApiFormat.RESPONSES), "rules", "note", listOf(photo))
        assertEquals("rules", body.getString("instructions"))
        assertEquals("high", body.getJSONObject("reasoning").getString("effort"))
        assertFalse(body.getBoolean("store"))
        val content = body.getJSONArray("input").getJSONObject(0).getJSONArray("content")
        assertEquals("input_text", content.getJSONObject(0).getString("type"))
        assertEquals(photo, content.getJSONObject(1).getString("image_url"))
    }

    @Test
    fun `no token limit is sent, nor an effort that was not chosen`() {
        ApiFormat.entries.forEach { format ->
            val body = requestBody(settings.copy(format = format, effort = ""), "rules", "note", listOf(photo)).toString()
            assertFalse(body, body.contains("max") || body.contains("reasoning") || body.contains("effort"))
        }
    }

    @Test
    fun `reads the answer of both formats`() {
        assertEquals("hi", replyText(ApiFormat.CHAT, """{"choices":[{"message":{"role":"assistant","content":"hi"}}]}"""))
        assertEquals("hi", replyText(ApiFormat.CHAT, """{"choices":[{"message":{"content":[{"type":"text","text":"hi"}]}}],"error":null}"""))
        val responses = """{"error":null,"output":[{"type":"reasoning","summary":[]},{"type":"message","content":[{"type":"output_text","text":"hi"}]}]}"""
        assertEquals("hi", replyText(ApiFormat.RESPONSES, responses))
    }

    @Test
    fun `explains bad answers`() {
        fun message(block: () -> Unit) = assertThrows(AiException::class.java) { block() }.message!!
        assertTrue(message { replyText(ApiFormat.CHAT, "<html>") }.contains("endpoint"))
        assertTrue(message { replyText(ApiFormat.CHAT, """{"error":{"message":"no such model"}}""") }.contains("no such model"))
        assertTrue(message { replyText(ApiFormat.CHAT, """{"choices":[{"message":{"content":null}}]}""") }.contains("empty"))
        assertTrue(message { replyText(ApiFormat.RESPONSES, """{"output":[]}""") }.contains("empty"))
        assertTrue(message { parse("I cannot help with that") }.contains("I cannot help"))
        assertEquals("The server refused the API key. (bad key)", httpError(401, """{"error":{"message":"bad key"}}""").message)
        assertTrue(httpError(502, "<html>").message!!.contains("HTTP 502"))
    }

    private fun item(per100: String, extra: String = "") =
        """{"items":[{"name":"Tuna sandwich","brand":"Acme","unit":"g","amount":"180 g","per_100":$per100$extra}]}"""

    @Test
    fun `reads food out of a code block with sloppy numbers`() {
        val reply = parse(
            "Here you go:\n```json\n" + item(
                """{"kcal":"231","fat":"9,5 g","saturated_fat":1.2,"carbs":25,"sugar":"<0.5","fiber":null,"protein":11,"salt":1.1}""",
                ""","existing_id":null,"nutrition_source":"label","health_points":52,"concerns":[{"name":"E472e","why":"x","level":"LOW"},{"name":"E300","why":"y"}]""",
            ) + "\n```",
        )
        val found = reply.items.single()
        assertEquals(180.0, found.amount, 0.0)
        assertNull(found.existingId)
        assertEquals(Nutrients(231.0, 9.5, 1.2, 25.0, 0.5, 0.0, 11.0, 1.1), found.food.per100)
        assertEquals(NutritionSource.LABEL, found.food.source)
        assertEquals(listOf(Concern.Level.LOW, Concern.Level.MEDIUM), found.food.concerns.map { it.level })
    }

    @Test
    fun `turns kilojoules read as kilocalories back`() {
        val kcal = parse(item("""{"kcal":966,"fat":9.5,"carbs":25,"protein":11}""")).items.single().food.per100.kcal
        assertEquals(231.0, kcal, 1.0)
        // Diet soda and wine have calories that do not come from macros. They stay as they are.
        assertEquals(85.0, parse(item("""{"kcal":85,"fat":0,"carbs":2.6,"protein":0.1}""")).items.single().food.per100.kcal, 0.0)
    }

    @Test
    fun `impossible items are reported, not logged`() {
        val reply = parse(item("""{"kcal":500,"fat":80,"carbs":60,"protein":10}"""))
        assertTrue(reply.items.isEmpty())
        assertEquals("Tuna sandwich", reply.skipped.single().what)
        assertTrue(parse("""{"items":[{"name":"X","amount":0,"per_100":{"kcal":1}}]}""").items.isEmpty())
    }

    @Test
    fun `body weight is read with its date`() {
        val reply = parse("""{"items":[],"weights":[{"date":"2026-12-24","kg":"81,45 kg"},{"kg":80.123},{"date":null,"kg":80.5}],"skipped":[]}""")
        assertTrue(reply.items.isEmpty() && reply.skipped.isEmpty())
        // Without a date it belongs to the day chosen on the screen, and the last value for a day counts.
        assertEquals(listOf(Weight(LocalDate.of(2026, 12, 24), 81.45), Weight(today.minusDays(2), 80.5)), reply.weights)
        assertTrue(parse(item("""{"kcal":231,"fat":9.5,"carbs":25,"protein":11}""")).weights.isEmpty())
    }

    @Test
    fun `impossible weights and dates are reported, not logged`() {
        val reply = parse("""{"weights":[{"date":"2026-12-31","kg":81},{"date":"last Friday","kg":81},{"date":"2026-12-30","kg":810},{"date":"2026-12-30"}]}""")
        assertTrue(reply.weights.isEmpty())
        assertEquals(4, reply.skipped.size)
    }

    @Test
    fun `the request names today and the diary day`() {
        val text = foodRequest(AppData(null, null, listOf(saved), emptyList(), emptyList(), null), " 2 eggs ", 0, today.minusDays(1), today)
        assertTrue(text, text.startsWith("Today: 2026-12-30, Wednesday. Diary day: 2026-12-29, Tuesday."))
        assertTrue(text, text.contains("Note from the user: 2 eggs\n") && text.contains("7 | Crème fraîche | Açor | g |"))
    }

    private val saved = Food(
        id = 7, name = "Crème fraîche", brand = "Açor", barcode = "5601234567890", per100 = Nutrients(kcal = 300.0, fat = 30.0, salt = 0.1),
        ingredients = "cream", points = 80, reason = "old", source = NutritionSource.LABEL,
    )

    private fun found(food: Food, id: Long? = null) = io.github.peixotorms.appdiet.ai.FoundFood(id, food, 100.0, "")

    @Test
    fun `finds the saved food by id, barcode or name`() {
        val other = Food(id = 8, name = "Creme fraiche", brand = "Other", per100 = Nutrients())
        val foods = listOf(other, saved)
        assertEquals(saved, findExisting(found(Food(name = "?", per100 = Nutrients()), id = 7), foods))
        assertEquals(saved, findExisting(found(Food(name = "?", barcode = "5601234567890", per100 = Nutrients())), foods))
        assertEquals(saved, findExisting(found(Food(name = "creme  FRAICHE", brand = "acor", per100 = Nutrients()), id = 999), foods))
        assertNull(findExisting(found(Food(name = "Creme fraiche light", brand = "Açor", per100 = Nutrients())), foods))
    }

    @Test
    fun `a label updates saved values and says what changed`() {
        val seen = saved.copy(id = 0, per100 = Nutrients(kcal = 280.0, fat = 28.0, salt = 0.1), points = 60)
        val merge = merge(saved, seen)
        assertEquals(7, merge.food.id)
        assertEquals(280.0, merge.food.per100.kcal, 0.0)
        assertEquals(listOf("Calories", "Fat"), merge.changes.map { it.label })
        assertEquals("30 g", merge.changes[1].from)
        // Same ingredients, so the score stays.
        assertEquals(80, merge.food.points)
    }

    @Test
    fun `an estimate never replaces saved values`() {
        val seen = saved.copy(id = 0, per100 = Nutrients(kcal = 100.0), points = 10, ingredients = "", source = NutritionSource.ESTIMATE)
        val merge = merge(saved, seen)
        assertEquals(saved, merge.food)
        assertTrue(merge.changes.isEmpty())
    }

    @Test
    fun `a new ingredient list brings a new score`() {
        val merge = merge(saved, saved.copy(ingredients = "cream, carrageenan, colour E160", points = 45, reason = "new"))
        assertEquals(45, merge.food.points)
        assertEquals("new", merge.food.reason)
        assertEquals("Health score", merge.changes.single().label)
    }

    // Known foods

    private val brownie = Food(
        id = 3, name = "Brownie squares", brand = "Bakery", per100 = Nutrients(kcal = 450.0, fat = 24.0, carbs = 52.0, protein = 6.0), packageSize = 240.0,
        ingredients = "sugar, flour", points = 30, source = NutritionSource.LABEL, piece = 15.0,
    )

    @Test
    fun `the request has the saved weights of a food`() {
        val eaten = Entry(1, 3, "", "", today.minusDays(1), 45.0, "g", brownie.per100, 30)
        val text = foodRequest(AppData(null, null, listOf(brownie), listOf(eaten), emptyList(), null), "", 1, today, today)
        assertTrue(text, text.contains("3 | Brownie squares | Bakery | g | 45 g | 2026-12-29 | one piece = 15 g; whole package = 240 g\n"))
    }

    @Test
    fun `a known food needs no values from the AI`() {
        val text = """{"items":[{"existing_id":3,"amount":30,"amount_note":"2 pieces of 15 g"}]}"""
        val found = parseFoodReply(text, today, today, mapOf(3L to brownie)).items.single()
        assertEquals(30.0, found.amount, 0.0)
        assertEquals(brownie, merge(brownie, found.food).food)
        // Without the food on the phone there is nothing to fall back on.
        assertTrue(parse(text).items.isEmpty())
    }

    @Test
    fun `the weight of a piece is saved, corrected and never lost`() {
        fun seen(piece: String) = parse(item("""{"kcal":450,"fat":24,"carbs":52,"protein":6}""", ""","piece_weight":$piece""")).items.single().food
        assertEquals(15.0, merge(brownie.copy(piece = null), seen("15")).food.piece!!, 0.0)
        assertEquals(20.0, merge(brownie, seen("20")).food.piece!!, 0.0)
        assertEquals(15.0, merge(brownie, seen("null")).food.piece!!, 0.0)
        assertNull(seen("0").piece)
    }

    // Ingredients

    @Test
    fun `ingredients get their explanation and none is asked about twice`() {
        val cola = brownie.copy(concerns = listOf(Concern("Aspartame", "sweetener", Concern.Level.HIGH), Concern("Colour E150d", "colour", Concern.Level.LOW)))
        val all = parseExplanation("""{"ingredients":[{"name":"Aspartame (E951)","level":"medium","effect":"A sweetener."},{"name":"Phosphoric acid","level":"low"}]}""", cola)
        assertEquals(listOf("Aspartame (E951)" to "A sweetener.", "Colour E150d" to "colour"), all.map { it.name to it.effect })
        assertEquals("sweetener", all[0].why)
        assertThrows(AiException::class.java) { parseExplanation("""{"ingredients":[]}""", cola) }
    }

    // Report

    private fun reportData(days: Long, every: Long = 1): AppData {
        val cola = Food(id = 1, name = "Zero cola", unit = "ml", per100 = Nutrients(kcal = 0.3), ingredients = "water, aspartame", points = 22)
        val rice = Food(id = 2, name = "Rice", per100 = Nutrients(kcal = 130.0, carbs = 28.0), points = 88)
        val entries = (0 until days).flatMap { ago ->
            listOfNotNull(
                Entry(0, 2, "Rice", "", today.minusDays(ago), 600.0, "g", rice.per100 * 6.0, 88),
                Entry(0, 1, "Zero cola", "", today.minusDays(ago), 1000.0, "ml", cola.per100 * 10.0, 22).takeIf { ago % every == 0L },
            )
        }
        return AppData(null, null, listOf(cola, rice), entries.sortedBy { it.date }, emptyList(), null)
    }

    private val answer = """{"summary":"ok","processed":"fine","changes":[{"food":2,"reason":"health","replace_with":"Water"},{"food":9,"replace_with":"Tea"},{"food":1}],
        "ingredients":[{"name":"Aspartame","foods":[2],"level":"high","effect":"x"},{"name":"Invented","foods":[7],"level":"high","effect":"x"}]}"""

    @Test
    fun `the numbers of a report are counted by the app`() {
        val basis = reportData(30).reportBasis(today)!!
        assertEquals(listOf("Rice", "Zero cola"), basis.foods.map { it.name })
        val report = parseReport(answer, basis)
        assertTrue(report.isFull)
        // Foods and ingredients that were not eaten are dropped.
        assertEquals(listOf("Zero cola"), report.replacements.map { it.food })
        assertEquals(30_000.0, report.replacements.single().amount, 0.0)
        assertEquals("Aspartame" to 30, report.alerts.single().let { it.name to it.days })
        val text = reportRequest(reportData(30), basis)
        assertTrue(text, text.contains("2 | Zero cola | 22 E | 30 | 30000 ml |") && text.contains("| water, aspartame\n") && text.contains("on 30 of 30 days, which is enough"))
    }

    @Test
    fun `an ingredient eaten once or twice a month is no alert`() {
        assertTrue(parseReport(answer, reportData(30, every = 20).reportBasis(today)!!).alerts.isEmpty())
        assertEquals(1, parseReport(answer, reportData(30, every = 12).reportBasis(today)!!).alerts.size)
    }

    @Test
    fun `a few days are not enough for a full report`() {
        val data = reportData(3)
        val basis = data.reportBasis(today)!!
        assertFalse(basis.isFull)
        assertNull(basis.change)
        assertTrue(reportRequest(data, basis).contains("on 3 of 30 days, which is NOT ENOUGH"))
        assertEquals(1, parseReport(answer, basis).alerts.size)
        assertNull(AppData(null, null, emptyList(), emptyList(), emptyList(), null).reportBasis(today))
    }

    @Test
    fun `six months show whether eating got better`() {
        val good = reportData(170)
        // Cola every day until a month ago, none since.
        val better = AppData(null, null, good.foods, good.entries.filter { it.foodId == 2L || it.date <= today.minusDays(30) }, emptyList(), null).reportBasis(today)!!
        assertEquals(6, better.months.size)
        assertEquals(Trend.BETTER, trendOf(better.change!!))
        val worse = AppData(null, null, good.foods, good.entries.filter { it.foodId == 2L || it.date > today.minusDays(30) }, emptyList(), null).reportBasis(today)!!
        assertEquals(Trend.WORSE, trendOf(worse.change!!))
        assertEquals(Trend.STEADY, trendOf(good.reportBasis(today)!!.change!!))
    }

    private fun pork(fields: String) = parsePorkReply("""{"items":[{"name":"X",$fields}]}""").single()

    @Test
    fun `halal is safe whatever else was found`() {
        assertEquals(Pork.HALAL, pork(""""halal":true,"pork":[{"ingredient":"Gelatin","certain":false}],"enough":false""").verdict)
        assertEquals(Pork.HALAL, pork(""""halal":true,"pork":[{"ingredient":"Ham","certain":true}]""").verdict)
    }

    @Test
    fun `pork is certain, or likely when no origin is stated`() {
        assertEquals(Pork.YES, pork(""""halal":false,"pork":[{"ingredient":"Gelatin","certain":false},{"ingredient":"Lard","certain":true}],"enough":true""").verdict)
        val likely = pork(""""pork":[{"ingredient":"Gelatin"}],"enough":true""")
        assertEquals(Pork.LIKELY, likely.verdict)
        assertEquals("Gelatin", likely.reason)
    }

    @Test
    fun `no pork is only said when the ingredients are known`() {
        assertEquals(Pork.NONE, pork(""""halal":false,"pork":[],"enough":true,"reason":"Only milk."""").verdict)
        assertEquals(Pork.UNKNOWN, pork(""""halal":false,"pork":[],"enough":false""").verdict)
        assertEquals(Pork.UNKNOWN, pork(""""brand":null""").verdict)
        assertTrue(parsePorkReply("""{"items":[]}""").isEmpty())
        assertThrows(AiException::class.java) { parsePorkReply("I cannot see any food.") }
    }

    @Test
    fun `the pork request has the note`() {
        assertEquals("Photos attached: 2.\nNote from the user: it is halal\n", porkRequest(" it is halal ", 2))
        assertTrue(porkRequest("", 0).startsWith("No photos."))
    }

    @Test
    fun `values print like on a label`() {
        assertEquals(listOf("0", "0.05", "0.5", "1.2", "100", "231"), listOf(0.0, 0.05, 0.5, 1.24, 100.0, 231.0).map(::formatValue))
    }
}
