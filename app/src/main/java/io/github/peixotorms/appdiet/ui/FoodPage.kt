package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.AppViewModel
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
            fun rate(value: Int) = model.saveFood(food.copy(rating = if (food.rating == value) 0 else value))
            IconButton({ rate(1) }) {
                AppIcon(if (food.rating > 0) R.drawable.ic_thumb_up_fill else R.drawable.ic_thumb_up, if (food.rating > 0) "Liked. Tap to undo" else "Like")
            }
            IconButton({ rate(-1) }) {
                AppIcon(if (food.rating < 0) R.drawable.ic_thumb_down_fill else R.drawable.ic_thumb_down, if (food.rating < 0) "Disliked. Tap to undo" else "Dislike")
            }
            IconButton({ pages.openFoodEditor(food.id) }) { AppIcon(R.drawable.ic_edit, "Edit") }
            IconButton({ deleting = true }) { AppIcon(R.drawable.ic_delete, "Delete") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(food.name, style = MaterialTheme.typography.headlineLarge)
                if (food.brand.isNotEmpty()) Text(food.brand, style = MaterialTheme.typography.bodyLarge)
                Muted(usage?.let { "Eaten on ${plural(it.days, "day")}, last on ${longDate(it.lastDate)}, usually ${amountText(it.typicalAmount, food.unit)}" } ?: "Never eaten")
            }
            HealthPanel(food, pages::openLegend)
            LabelPanel(food)
            if (food.ingredients.isNotEmpty()) Panel {
                Text("Ingredients", style = MaterialTheme.typography.titleMedium)
                Text(food.ingredients, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            { eating = true },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            shape = MaterialTheme.shapes.medium,
        ) { Text("Add to my day") }
    }
    if (eating) EatDialog(food, usage?.typicalAmount ?: food.serving ?: food.packageSize ?: 100.0, today, { eating = false }) { date, amount ->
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
private fun EatDialog(food: Food, usual: Double, today: LocalDate, onDismiss: () -> Unit, onAdd: (LocalDate, Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(editable(usual)) }
    var day by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val amount = parseNumber(text)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How much?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Amount", text, { text = it }, food.unit, Modifier.fillMaxWidth())
                DateField("Date", LocalDate.ofEpochDay(day), { day = it.toEpochDay() }, Modifier.fillMaxWidth(), max = today)
                if (amount != null) Muted("${whole(food.per100.kcal * amount / 100)} kcal")
            }
        },
        confirmButton = { TextButton({ onAdd(LocalDate.ofEpochDay(day), amount!!) }, enabled = amount != null) { Text("Add") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun HealthPanel(food: Food, openLegend: () -> Unit) = Panel {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        GradeBadge(food.grade, 56.dp)
        Column(Modifier.weight(1f)) {
            Text(food.grade?.title ?: "Not scored yet", style = MaterialTheme.typography.titleMedium)
            Muted(food.points?.let { "Health score $it of 100" } ?: "A photo of the ingredient list gives it a score.")
        }
        IconButton(openLegend) { AppIcon(R.drawable.ic_info, "What the letters mean") }
    }
    if (food.reason.isNotEmpty()) Text(food.reason, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge)
    food.concerns.sortedByDescending { it.level }.forEach { concern ->
        Hairline(Modifier.padding(top = 10.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(concern.name, style = MaterialTheme.typography.titleMedium)
                if (concern.why.isNotEmpty()) Muted(concern.why)
            }
            Text(
                when (concern.level) {
                    Concern.Level.HIGH -> "High"
                    Concern.Level.MEDIUM -> "Medium"
                    Concern.Level.LOW -> "Low"
                },
                style = MaterialTheme.typography.titleSmall,
                color = if (concern.level == Concern.Level.HIGH) dietColors.bad else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The familiar table from the back of a package. */
@Composable
private fun LabelPanel(food: Food) = Panel {
    Text("Nutrition", style = MaterialTheme.typography.headlineSmall)
    Muted(
        "Per 100 ${food.unit}, " + when (food.source) {
            NutritionSource.LABEL -> "read from the label"
            NutritionSource.ESTIMATE -> "estimated"
            NutritionSource.MANUAL -> "typed in by you"
        },
    )
    Rule(8.dp, Modifier.padding(top = 8.dp, bottom = 6.dp))
    val n = food.per100
    Row(verticalAlignment = Alignment.Bottom) {
        Text("Calories", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        Text(whole(n.kcal), style = MaterialTheme.typography.displayMedium)
    }
    Rule(4.dp, Modifier.padding(top = 4.dp))
    LabelRow("Fat", n.fat)
    LabelRow("Saturated", n.satFat, part = true)
    LabelRow("Carbs", n.carbs)
    LabelRow("Sugar", n.sugar, part = true)
    LabelRow("Fiber", n.fiber)
    LabelRow("Protein", n.protein)
    LabelRow("Salt", n.salt, last = true)
    val sizes = listOfNotNull(
        food.serving?.let { "Serving ${amountText(it, food.unit)}" },
        food.packageSize?.let { "Package ${amountText(it, food.unit)}" },
    )
    if (sizes.isNotEmpty()) {
        Rule(4.dp)
        Muted(sizes.joinToString(", "), Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun LabelRow(name: String, value: Double, part: Boolean = false, last: Boolean = false) {
    Row(Modifier.padding(start = if (part) 16.dp else 0.dp, top = 7.dp, bottom = 7.dp)) {
        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = if (part) FontWeight.Normal else FontWeight.Bold)
        Text("${grams(value)} g", style = MaterialTheme.typography.bodyLarge)
    }
    if (!last) Hairline()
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
    var grade by rememberSaveable { mutableStateOf(food?.grade) }
    var correctDiary by rememberSaveable { mutableStateOf(true) }
    val unit = if (liquid) "ml" else "g"

    val values = fields.map { (_, text) -> parseNumber(text.value) }
    val kcal = values[0]
    val valid = name.isNotBlank() && kcal != null && kcal <= 930 && values.drop(1).all { it == null || it <= 100 }

    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar(if (food == null) "New food" else "Edit food", pages::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val words = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, keyboardOptions = words)
            OutlinedTextField(brand, { brand = it }, Modifier.fillMaxWidth(), label = { Text("Brand (optional)") }, singleLine = true, keyboardOptions = words)
            Chips(listOf(false, true), liquid, { if (it) "Drink, in ml" else "Food, in g" }, { liquid = it })
            SectionTitle("Per 100 $unit")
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
            NumberField("Usual serving (optional)", serving, { serving = it }, unit, Modifier.fillMaxWidth())
            SectionTitle("Health score")
            Muted("The AI sets this from the ingredients. Change it if you disagree.")
            Chips(listOf(null) + Grade.entries, grade, { it?.name ?: "None" }, { grade = it })
            if (food != null && data.usage[food.id] != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(correctDiary, { correctDiary = it })
                    Text("Also correct the days on which I ate this", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Button(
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
                    // The middle of the letter's range, unless the letter is still the same.
                    points = if (grade == food?.grade) food?.points else grade?.let { it.from + if (it == Grade.F) 10 else 7 },
                )
                model.saveFood(changed, correctDiary = food != null && correctDiary)
                pages.back()
            },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            enabled = valid,
            shape = MaterialTheme.shapes.medium,
        ) { Text("Save") }
    }
}
