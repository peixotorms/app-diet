package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import io.github.peixotorms.appdiet.domain.Suggestion
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.suggest
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.surface,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

@Composable
fun WeightSheet(model: AppViewModel, data: AppData, today: LocalDate, onDismiss: () -> Unit) = Sheet("Weight", onDismiss) {
    var text by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val date = LocalDate.ofEpochDay(day)
    val kg = parseNumber(text)?.takeIf { it in 20.0..400.0 }
    val last = data.weights.lastOrNull()
    Muted(last?.let { "Last: ${oneDecimal(it.kg)} kg on ${longDate(it.date)}" } ?: "Add it whenever you like. It feeds the weight chart.")
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(
            "Weight", text, { text = it }, "kg", Modifier.weight(1f),
            error = if (parseNumber(text) != null && kg == null && text.length > 2) "Between 20 and 400" else null,
        )
        DateField("Date", date, { day = it.toEpochDay() }, Modifier.weight(1.2f))
    }
    Button(
        { model.saveWeight(Weight(date, kg!!)); onDismiss() },
        Modifier.fillMaxWidth().padding(top = 12.dp).height(52.dp),
        enabled = kg != null,
        shape = MaterialTheme.shapes.medium,
    ) { Text(if (data.loggedWeights.any { it.date == date }) "Replace weight of this day" else "Save weight") }

    if (data.loggedWeights.isNotEmpty()) {
        Text("Last weigh-ins", Modifier.padding(top = 20.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
        data.loggedWeights.asReversed().take(10).forEach { w ->
            Hairline()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(longDate(w.date), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text("${oneDecimal(w.kg)} kg", style = MaterialTheme.typography.titleMedium)
                IconButton({ model.deleteWeight(w.date) }) { AppIcon(R.drawable.ic_delete, "Delete ${longDate(w.date)}") }
            }
        }
    }
}

@Composable
fun SuggestionsSheet(data: AppData, today: LocalDate, onDismiss: () -> Unit) = Sheet("Suggestions for today", onDismiss) {
    val eaten = data.totals(today)
    val t = data.targets
    val left = t.kcal - eaten.kcal
    val ideas = remember(data, today) { suggest(data, eaten, today) }
    if (left > 0) {
        val macros = listOf("protein" to t.protein - eaten.protein, "carbs" to t.carbs - eaten.carbs, "fat" to t.fat - eaten.fat)
            .joinToString(", ") { (name, g) -> "${grams(g.coerceAtLeast(0.0))} g $name" }
        Muted("Left today: ${whole(left)} kcal, $macros. These foods from your list fit. Nothing is added to your day.")
    }
    when {
        ideas.isNotEmpty() -> ideas.forEachIndexed { i, idea ->
            Hairline(Modifier.padding(top = if (i == 0) 12.dp else 0.dp))
            Idea(idea)
        }
        left <= 0 -> Muted("You have reached your calories for today.", Modifier.padding(top = 8.dp))
        data.foods.isEmpty() -> Muted("Suggestions come from foods you have logged before. Add some food first.", Modifier.padding(top = 8.dp))
        else -> Muted("None of your foods fits in what is left today.", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Idea(idea: Suggestion) = Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    idea.portions.forEach { p ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            GradeBadge(p.food.grade, 24.dp)
            Text(p.food.fullName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(amountText(p.amount, p.food.unit), style = MaterialTheme.typography.bodyLarge)
        }
    }
    val n = idea.total
    Muted("${whole(n.kcal)} kcal: ${grams(n.protein)} g protein, ${grams(n.carbs)} g carbs, ${grams(n.fat)} g fat")
}

/** Corrects the amount or day of something eaten, or removes it. */
@Composable
fun EntryDialog(model: AppViewModel, entry: Entry, today: LocalDate, onDismiss: () -> Unit) {
    var text by rememberSaveable(entry.id) { mutableStateOf(editable(entry.amount)) }
    var day by rememberSaveable(entry.id) { mutableStateOf(entry.date.toEpochDay()) }
    val amount = parseNumber(text)?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(listOf(entry.name, entry.brand).filter(String::isNotEmpty).joinToString(", ")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Amount", text, { text = it }, entry.unit, Modifier.fillMaxWidth())
                DateField("Date", LocalDate.ofEpochDay(day), { day = it.toEpochDay() }, Modifier.fillMaxWidth(), max = today)
                if (amount != null) {
                    val n = entry.nutrients * (amount / entry.amount)
                    Muted("${whole(n.kcal)} kcal: ${grams(n.protein)} g protein, ${grams(n.carbs)} g carbs, ${grams(n.fat)} g fat, ${grams(n.sugar)} g sugar, ${grams(n.salt)} g salt")
                }
            }
        },
        confirmButton = {
            TextButton({ model.changeEntry(entry, LocalDate.ofEpochDay(day), amount!!); onDismiss() }, enabled = amount != null) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton({ model.deleteEntry(entry.id); onDismiss() }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                TextButton(onDismiss) { Text("Cancel") }
            }
        },
    )
}
