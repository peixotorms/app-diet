package io.github.peixotorms.appdiet.ai

/** What a pork check can end in. */
enum class Pork(val label: String) {
    YES("Contains pork"),
    LIKELY("Likely pork"),
    NONE("No pork found"),
    HALAL("Halal, safe"),
    UNKNOWN("Can't tell"),
}

data class PorkCheck(val name: String, val brand: String, val verdict: Pork, val reason: String)

/**
 * The AI only says what it found. The verdict is made here, so the same finding always gets the same answer: halal is
 * always safe, and an ingredient that usually comes from pigs is likely pork until another origin is stated.
 */
fun parsePorkReply(text: String): List<PorkCheck> = extractJson(text).optJSONArray("items")?.objects().orEmpty().mapNotNull { item ->
    val name = item.text("name").ifEmpty { return@mapNotNull null }
    val found = item.optJSONArray("pork")?.objects().orEmpty().filter { it.text("ingredient").isNotEmpty() }
    val verdict = when {
        item.optBoolean("halal") -> Pork.HALAL
        found.any { it.optBoolean("certain") } -> Pork.YES
        found.isNotEmpty() -> Pork.LIKELY
        item.optBoolean("enough") -> Pork.NONE
        else -> Pork.UNKNOWN
    }
    PorkCheck(name, item.text("brand"), verdict, item.text("reason").ifEmpty { found.joinToString(", ") { it.text("ingredient") } })
}
