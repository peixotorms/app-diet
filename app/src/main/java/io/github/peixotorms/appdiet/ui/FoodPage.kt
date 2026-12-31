package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.Ask
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Concern
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.NutritionSource
import io.github.peixotorms.appdiet.domain.grade
import java.time.LocalDate

@Composable
fun FoodPage(model: AppViewModel, data: AppData, food: Food, today: LocalDate, pages: Pages) {
    var eating by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val usage = data.usage[food.id]
    Column(Modifier.fillMaxSize()) {
        PageBar("", pages::back) {
            fun rate(value: Int) = model.rateFood(food, if (food.rating == value) 0 else value)
            IconButton({ rate(1) }) {
                AppIcon(if (food.rating > 0) R.drawable.ic_thumb_up_fill else R.drawable.ic_thumb_up, if (food.rating > 0) "Liked. Tap to undo" else "Like")
            }
            IconButton({ rate(-1) }) {
                AppIcon(if (food.rating < 0) R.drawable.ic_thumb_down_fill else R.drawable.ic_thumb_down, if (food.rating < 0) "Disliked. Tap to undo" else "Dislike")
            }
            IconButton({ pages.openFoodEditor(food.id) }) { AppIcon(R.drawable.ic_edit, "Edit") }
            IconButton({ deleting = true }) { AppIcon(R.drawable.ic_delete, "Delete") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = edge, end = edge, bottom = 16.dp)) {
            Text(food.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
            if (food.brand.isNotEmpty()) Text(food.brand, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HealthSection(model, food, pages::openLegend)
            NutritionSection(food)
            if (food.ingredients.isNotEmpty()) {
                SectionTitle("Ingredients", Modifier.padding(top = 28.dp, bottom = 6.dp))
                Text(food.ingredients, style = MaterialTheme.typography.bodyMedium)
            }
            Muted(
                usage?.let { "Eaten on ${plural(it.days, "day")}, last on ${longDate(it.lastDate)}, usually ${amountText(it.typicalAmount, food.unit)}." } ?: "Never eaten.",
                Modifier.padding(top = 24.dp),
            )
        }
        PrimaryButton("Add to my day", { eating = true }, Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = edge, vertical = 16.dp))
    }
    if (eating) EatSheet(food, usage?.typicalAmount ?: food.serving ?: food.packageSize ?: 100.0, today, { eating = false }) { date, amount ->
        model.addEntry(food, date, amount)
        eating = false
        pages.back()
    }
    if (deleting) ConfirmDialog(
        "Delete ${food.name}?", "It disappears from your foods. Days on which you ate it keep their calories.", "Delete",
        onDismiss = { deleting = false },
    ) { model.deleteFood(food.id); pages.back() }
}

@Composable
private fun HealthSection(model: AppViewModel, food: Food, openLegend: () -> Unit) {
    Surface(openLegend, Modifier.fillMaxWidth().padding(top = 18.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            GradeBadge(food.grade, 72.dp)
            Column(Modifier.weight(1f)) {
                Text(food.grade?.title ?: "Not scored yet", style = MaterialTheme.typography.titleLarge)
                Text(food.points?.let { "Health score $it of 100" } ?: "A photo of the ingredient list gives it a score.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AppIcon(R.drawable.ic_chevron_right, "What the letters mean")
        }
    }
    if (food.reason.isNotEmpty()) Text(food.reason, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodyLarge)
    if (food.concerns.isEmpty()) return

    val ai by model.ai.collectAsStateWithLifecycle()
    val state by model.explanation(food.id).collectAsStateWithLifecycle()
    // Only the first time. After that the text is saved with the food, until a new ingredient list is read.
    val explained = food.concerns.all { it.effect.isNotEmpty() }
    LaunchedEffect(food.id, explained, ai.isReady) { if (!explained && ai.isReady) model.explain(food) }
    if (state is Ask.Running) Working("Looking up what these do to your health", Modifier.padding(top = 18.dp))
    (state as? Ask.Failed)?.takeIf { !explained }?.let {
        ErrorNote(it.message, Modifier.padding(top = 18.dp))
        SoftButton("Try again", { model.explain(food) }, Modifier.padding(top = 10.dp), compact = true)
    }
    food.concerns.sortedByDescending { it.level }.forEach { concern ->
        Column(Modifier.padding(top = 20.dp)) {
            IngredientTitle(concern.name, concern.level)
            if (concern.effect.isNotEmpty()) Text(concern.effect, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            else if (concern.why.isNotEmpty()) Muted(concern.why)
        }
    }
}

/** An ingredient and how much it matters. */
@Composable
fun IngredientTitle(name: String, level: Concern.Level) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    when (level) {
        Concern.Level.HIGH -> LevelBadge("High", dietColors.bad)
        Concern.Level.MEDIUM -> LevelBadge("Medium", dietColors.warning)
        Concern.Level.LOW -> LevelBadge("Low", dietColors.caution)
    }
}

@Composable
private fun LevelBadge(text: String, tint: Tint) = Text(
    text, Modifier.background(tint.color, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
    style = MaterialTheme.typography.titleSmall, color = tint.ink, maxLines = 1,
)

@Composable
private fun NutritionSection(food: Food) {
    val n = food.per100
    SectionTitle("Nutrition", Modifier.padding(top = 32.dp))
    Muted(
        "Per 100 ${food.unit}, " + when (food.source) {
            NutritionSource.LABEL -> "read from the label"
            NutritionSource.ESTIMATE -> "estimated"
            NutritionSource.MANUAL -> "typed in by you"
        },
    )
    Panel(Modifier.padding(top = 12.dp)) {
        Fact("Calories", "${whole(n.kcal)} kcal")
        Fact("Protein", "${grams(n.protein)} g")
        Fact("Carbs", "${grams(n.carbs)} g")
        Fact("of which sugar", "${grams(n.sugar)} g", quiet = true)
        Fact("Fat", "${grams(n.fat)} g")
        Fact("of which saturated", "${grams(n.satFat)} g", quiet = true)
        Fact("Fiber", "${grams(n.fiber)} g")
        Fact("Salt", "${grams(n.salt)} g")
        food.serving?.let { Fact("Serving", amountText(it, food.unit), quiet = true) }
        food.piece?.let { Fact("One piece", amountText(it, food.unit), quiet = true) }
        food.packageSize?.let { Fact("Package", amountText(it, food.unit), quiet = true) }
    }
}

/** Corrects a food, or adds one without the AI. */
@Composable
fun FoodEditor(model: AppViewModel, data: AppData, food: Food?, pages: Pages) {
    val n = food?.per100
    var name by rememberSaveable { mutableStateOf(food?.name.orEmpty()) }
    var brand by rememberSaveable { mutableStateOf(food?.brand.orEmpty()) }
    var liquid by rememberSaveable { mutableStateOf(food?.isDrink ?: false) }
    val fields = listOf<Pair<String, Double?>>(
        "Calories" to n?.kcal, "Fat" to n?.fat, "Saturated fat" to n?.satFat, "Carbs" to n?.carbs,
        "Sugar" to n?.sugar, "Fiber" to n?.fiber, "Protein" to n?.protein, "Salt" to n?.salt,
    ).map { (label, value) -> label to rememberSaveable { mutableStateOf(editable(value)) } }
    var serving by rememberSaveable { mutableStateOf(editable(food?.serving)) }
    var piece by rememberSaveable { mutableStateOf(editable(food?.piece)) }
    var grade by rememberSaveable { mutableStateOf(food?.grade) }
    var correctDiary by rememberSaveable { mutableStateOf(true) }
    val unit = if (liquid) "ml" else "g"

    val values = fields.map { (_, text) -> parseNumber(text.value) }
    val kcal = values[0]
    val valid = name.isNotBlank() && kcal != null && kcal <= 930 && values.drop(1).all { it == null || it <= 100 }

    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar(if (food == null) "New food" else "Edit food", pages::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = edge),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            Field("Name", name, { name = it }, options = words)
            Field("Brand (optional)", brand, { brand = it }, options = words)
            Segmented(listOf(false, true), liquid, { if (it) "Drink, in ml" else "Food, in g" }, { liquid = it })
            SectionTitle("Per 100 $unit", Modifier.padding(top = 12.dp))
            fields.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { (label, text) ->
                        val limit = if (label == "Calories") 930 else 100
                        NumberField(
                            label, text.value, { text.value = it }, if (label == "Calories") "kcal" else "g", Modifier.weight(1f),
                            error = if ((parseNumber(text.value) ?: 0.0) > limit) "At most $limit" else null,
                        )
                    }
                }
            }
            NumberField("Usual serving (optional)", serving, { serving = it }, unit)
            NumberField("One piece (optional)", piece, { piece = it }, unit)
            SectionTitle("Health score", Modifier.padding(top = 12.dp))
            Muted("The AI sets this from the ingredients. Change it if you disagree.")
            Segmented(listOf(null) + Grade.entries, grade, { it?.name ?: "None" }, { grade = it }, spoken = { it?.name ?: "No letter" })
            if (food != null && data.usage[food.id] != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Also correct the days on which I ate this", Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    Switch(correctDiary, { correctDiary = it })
                }
            }
        }
        PrimaryButton(
            "Save",
            {
                val per100 = values.map { it ?: 0.0 }.let { (kcal, fat, sat, carbs) ->
                    Nutrients(kcal, fat, sat, carbs, values[4] ?: 0.0, values[5] ?: 0.0, values[6] ?: 0.0, values[7] ?: 0.0)
                }
                val base = food ?: Food(name = "", per100 = per100, source = NutritionSource.MANUAL)
                val sameValues = fields.zip(listOf(n?.kcal, n?.fat, n?.satFat, n?.carbs, n?.sugar, n?.fiber, n?.protein, n?.salt)) { (_, text), old -> text.value == editable(old) }.all { it }
                val changed = base.copy(
                    name = name.trim(), brand = brand.trim(), unit = unit,
                    per100 = if (food != null && sameValues) food.per100 else per100,
                    source = if (food != null && sameValues) food.source else NutritionSource.MANUAL,
                    serving = parseNumber(serving)?.takeIf { it > 0 },
                    piece = parseNumber(piece)?.takeIf { it > 0 },
                    // The middle of the letter's range, unless the letter is still the same.
                    points = if (grade == food?.grade) food?.points else grade?.let { it.from + if (it == Grade.E) 20 else 7 },
                )
                model.saveFood(changed, correctDiary = food != null && correctDiary, then = pages::back)
            },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = edge, vertical = 16.dp),
            enabled = valid,
        )
    }
}
