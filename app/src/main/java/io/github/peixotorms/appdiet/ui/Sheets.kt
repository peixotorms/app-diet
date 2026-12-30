package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.Suggestion
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.bodyWeights
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.stepAmount
import io.github.peixotorms.appdiet.domain.suggest
import java.time.LocalDate

/** Opens on [start], with the weight of that day if there is one. */
@Composable
fun WeightSheet(model: AppViewModel, data: AppData, start: LocalDate, today: LocalDate, onDismiss: () -> Unit) = Sheet("Weight", onDismiss) {
    val last = data.weights.lastOrNull()
    var text by rememberSaveable { mutableStateOf(editable(data.loggedWeights.find { it.date == start }?.kg ?: last?.kg)) }
    var day by rememberSaveable { mutableStateOf(start.toEpochDay()) }
    val date = LocalDate.ofEpochDay(day)
    val kg = parseNumber(text)?.takeIf { it in bodyWeights }
    Muted(last?.let { "Last time ${oneDecimal(it.kg)} kg, on ${longDate(it.date)}" } ?: "Add it whenever you like. It feeds the weight chart.")
    NumberStepper(text, "kg", "Weight in kilograms", { text = it }, { v, up -> if (up) v + 0.1 else (v - 0.1).coerceAtLeast(0.0) }, Modifier.padding(vertical = 28.dp))
    DayPills(date, today, { day = it.toEpochDay() })
    PrimaryButton(
        if (data.loggedWeights.any { it.date == date }) "Replace weight of this day" else "Save",
        { model.saveWeight(Weight(date, kg!!)); onDismiss() },
        Modifier.fillMaxWidth().padding(top = 20.dp), enabled = kg != null,
    )
    if (data.loggedWeights.isNotEmpty()) {
        SectionTitle("Last weigh-ins", Modifier.padding(top = 28.dp, bottom = 4.dp))
        data.loggedWeights.asReversed().take(10).forEach { w ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(longDate(w.date), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text("${oneDecimal(w.kg)} kg", style = MaterialTheme.typography.titleMedium)
                IconButton({ model.deleteWeight(w.date) }) {
                    AppIcon(R.drawable.ic_close, "Delete ${longDate(w.date)}", Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun SuggestionsSheet(data: AppData, today: LocalDate, onDismiss: () -> Unit) = Sheet("What fits today", onDismiss) {
    val eaten = data.totals(today)
    val t = data.targets
    val left = t.kcal - eaten.kcal
    val ideas = remember(data, today) { suggest(data, eaten, today) }
    if (left > 0) {
        val macros = macroText(Nutrients(protein = t.protein - eaten.protein, carbs = t.carbs - eaten.carbs, fat = t.fat - eaten.fat))
        Muted("${whole(left)} kcal left: $macros. These are ideas from your foods. Nothing is added.", Modifier.padding(top = 2.dp, bottom = 16.dp))
    }
    when {
        ideas.isNotEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { ideas.forEach { Idea(it) } }
        left <= 0 -> Muted("You have reached your calories for today.", Modifier.padding(top = 8.dp))
        data.foods.isEmpty() -> Muted("Suggestions come from foods you have logged before. Add some food first.", Modifier.padding(top = 8.dp))
        else -> Muted("None of your foods fits in what is left today.", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Idea(idea: Suggestion) = Panel(color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        idea.portions.forEach { p ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GradeBadge(p.food.grade, 32.dp)
                Text(p.food.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(amountText(p.amount, p.food.unit), style = MaterialTheme.typography.titleMedium)
            }
        }
        Muted("${whole(idea.total.kcal)} kcal, ${macroText(idea.total)}")
    }
}

fun macroText(n: Nutrients): String =
    listOf("protein" to n.protein, "carbs" to n.carbs, "fat" to n.fat).joinToString(", ") { (name, g) -> "${grams(g.coerceAtLeast(0.0))} g $name" }

/** How much of something, and on which day. */
@Composable
private fun ColumnScope.PortionForm(
    text: String, unit: String, date: LocalDate, today: LocalDate, total: Nutrients?, onText: (String) -> Unit, onDate: (LocalDate) -> Unit,
) {
    NumberStepper(text, unit, "Amount in ${if (unit == "ml") "milliliters" else "grams"}", onText, ::stepAmount, Modifier.padding(top = 24.dp, bottom = 8.dp))
    Text(
        total?.let { "${whole(it.kcal)} kcal" } ?: "Enter an amount", Modifier.align(Alignment.CenterHorizontally),
        style = MaterialTheme.typography.titleMedium,
    )
    if (total != null) Muted(macroText(total), Modifier.align(Alignment.CenterHorizontally))
    DayPills(date, today, onDate, Modifier.padding(top = 24.dp))
}

/** Adds a food from the list to a day. */
@Composable
fun EatSheet(food: Food, usual: Double, today: LocalDate, onDismiss: () -> Unit, onAdd: (LocalDate, Double) -> Unit) = Sheet(food.name, onDismiss) {
    var text by rememberSaveable { mutableStateOf(editable(usual)) }
    var day by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val date = LocalDate.ofEpochDay(day)
    val amount = parseNumber(text)?.takeIf { it > 0 }
    PortionForm(text, food.unit, date, today, amount?.let { food.per100 * (it / 100) }, { text = it }, { day = it.toEpochDay() })
    PrimaryButton(
        if (date == today) "Add to today" else "Add to ${shortDate(date)}", { onAdd(date, amount!!) },
        Modifier.fillMaxWidth().padding(top = 20.dp), enabled = amount != null,
    )
}

/** Corrects the amount or day of something eaten, or removes it. */
@Composable
fun EntrySheet(model: AppViewModel, entry: Entry, today: LocalDate, onDismiss: () -> Unit) = Sheet(entry.name, onDismiss) {
    var text by rememberSaveable(entry.id) { mutableStateOf(editable(entry.amount)) }
    var day by rememberSaveable(entry.id) { mutableStateOf(entry.date.toEpochDay()) }
    val amount = parseNumber(text)?.takeIf { it > 0 }
    if (entry.brand.isNotEmpty()) Muted(entry.brand)
    PortionForm(text, entry.unit, LocalDate.ofEpochDay(day), today, amount?.let { entry.nutrients * (it / entry.amount) }, { text = it }, { day = it.toEpochDay() })
    Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftButton("Remove", { model.deleteEntry(entry.id); onDismiss() }, Modifier.weight(1f), icon = R.drawable.ic_delete)
        PrimaryButton("Save", { model.changeEntry(entry, LocalDate.ofEpochDay(day), amount!!); onDismiss() }, Modifier.weight(1f), enabled = amount != null)
    }
}
