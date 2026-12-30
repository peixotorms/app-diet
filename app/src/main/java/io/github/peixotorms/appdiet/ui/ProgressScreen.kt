package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.Analysis
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Comparison
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Metric
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.Point
import io.github.peixotorms.appdiet.domain.Range
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.compare
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.nutrientSeries
import io.github.peixotorms.appdiet.domain.weightSeries
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun ProgressScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages, goTo: (Tab) -> Unit) {
    // Null follows today, also after midnight.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val date = picked?.let(LocalDate::ofEpochDay) ?: today
    fun show(day: LocalDate) {
        picked = if (day >= today) null else day.toEpochDay()
    }
    var showTrend by rememberSaveable { mutableStateOf(false) }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var weighing by rememberSaveable { mutableStateOf(false) }
    var suggesting by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val ai by model.ai.collectAsStateWithLifecycle()
    val analysis by model.analysis.collectAsStateWithLifecycle()

    Column {
        ScreenTitle("Progress")
        TwoTabs("Day", "Trend", showTrend) { showTrend = it }
        if (showTrend) Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) { TrendPanel(data, today) }
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (data.profile == null) item {
                EmptyNote("Start with your profile", "Your height, age and starting weight are needed for BMI and for the weight chart.", "Fill in profile") { goTo(Tab.PROFILE) }
            }
            if (!ai.isReady) item {
                EmptyNote("Connect your AI", "Reading photos and notes needs an endpoint, a key and a model.", "Open settings") { goTo(Tab.SETTINGS) }
            }
            item {
                DayPanel(
                    date, today, data.totals(date), data.targets,
                    onPrevious = { show(date.minusDays(1)) }, onNext = { show(date.plusDays(1)) }, onPick = { choosingDate = true },
                )
            }
            item { Diary(data.entriesByDay[date].orEmpty(), if (date == today) "today" else "on this day") { editing = it.id } }
        }
        AnalysisStrip(analysis, onOpen = pages::openAddFood, onClose = model::resetAnalysis)
        Hairline()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SideButton({ weighing = true }) {
                AppIcon(R.drawable.ic_monitor_weight, null)
                Text("Weight", Modifier.padding(start = 6.dp))
            }
            Button({ pages.openAddFood() }, Modifier.weight(1f).height(52.dp), shape = MaterialTheme.shapes.medium, contentPadding = PaddingValues(horizontal = 8.dp)) {
                AppIcon(R.drawable.ic_add, null)
                Text("Add food", Modifier.padding(start = 4.dp), maxLines = 1)
            }
            SideButton({ suggesting = true }) {
                AppIcon(R.drawable.ic_lightbulb, null)
                Text("Suggest", Modifier.padding(start = 6.dp))
            }
        }
    }

    if (choosingDate) DateDialog(date, today, { choosingDate = false }) { show(it); choosingDate = false }
    if (weighing) WeightSheet(model, data, today) { weighing = false }
    if (suggesting) SuggestionsSheet(data, today) { suggesting = false }
    data.entries.find { it.id == editing }?.let { EntryDialog(model, it, today) { editing = null } }
}

/** The day as a nutrition label. */
@Composable
private fun DayPanel(
    date: LocalDate, today: LocalDate, eaten: Nutrients, targets: Targets,
    onPrevious: () -> Unit, onNext: () -> Unit, onPick: () -> Unit,
) = Panel {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(onClickLabel = "Choose a date", onClick = onPick)) {
            Text(dayName(date, today), style = MaterialTheme.typography.headlineSmall)
            Muted(dayAndMonth(date, today))
        }
        IconButton(onPrevious) { AppIcon(R.drawable.ic_chevron_left, "Previous day") }
        IconButton(onNext, enabled = date < today) { AppIcon(R.drawable.ic_chevron_right, "Next day") }
    }
    Rule(8.dp, Modifier.padding(top = 8.dp, bottom = 10.dp))

    val left = targets.kcal - eaten.kcal
    val percent = eaten.kcal / targets.kcal * 100
    Row(verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text("Calories", style = MaterialTheme.typography.titleSmall)
            Text(whole(eaten.kcal), style = MaterialTheme.typography.displayLarge)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(whole(abs(left)), style = MaterialTheme.typography.displaySmall, color = if (left < 0) dietColors.bad else Color.Unspecified)
            Text(if (left < 0) "kcal over" else "kcal left", style = MaterialTheme.typography.titleSmall)
        }
    }
    Meter(percent / 100, if (left < 0) dietColors.bad else MaterialTheme.colorScheme.onSurface, Modifier.padding(top = 8.dp), 12.dp)
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Muted("${whole(percent)}% of goal", Modifier.weight(1f))
        Muted("Goal ${whole(targets.kcal.toDouble())} kcal")
    }
    Rule(4.dp, Modifier.padding(top = 10.dp))
    MacroRow("Protein", eaten.protein, targets.protein, dietColors.protein)
    Hairline()
    MacroRow("Carbs", eaten.carbs, targets.carbs, dietColors.carbs)
    Hairline()
    MacroRow("Fat", eaten.fat, targets.fat, dietColors.fat)
    Rule(4.dp)
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        LimitMeter("Sugar", eaten.sugar, targets.sugar, Modifier.weight(1f))
        LimitMeter("Salt", eaten.salt, targets.salt, Modifier.weight(1f))
    }
}

@Composable
private fun MacroRow(name: String, eaten: Double, goal: Double, color: Color) {
    val percent = if (goal > 0) eaten / goal * 100 else 0.0
    Column(Modifier.padding(vertical = 8.dp)) {
        Row {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(grams(eaten), style = MaterialTheme.typography.titleMedium)
            Muted(" / ${grams(goal)} g", Modifier.alignByBaseline())
            Text("${whole(percent)}%", Modifier.padding(start = 8.dp).widthOfPercent(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
        }
        Meter(percent / 100, color, Modifier.padding(top = 4.dp))
    }
}

private fun Modifier.widthOfPercent() = this.then(Modifier.size(width = 48.dp, height = 22.dp))

@Composable
private fun LimitMeter(name: String, eaten: Double, limit: Double, modifier: Modifier) {
    val over = eaten > limit
    Column(modifier) {
        Row {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(grams(eaten), style = MaterialTheme.typography.titleSmall)
        }
        Meter(if (limit > 0) eaten / limit else 1.0, if (over) dietColors.bad else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.padding(vertical = 4.dp))
        Text(
            if (over) "${grams(eaten - limit)} g over the limit" else "Limit ${grams(limit)} g",
            style = MaterialTheme.typography.bodySmall,
            color = if (over) dietColors.bad else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Diary(entries: List<Entry>, whenText: String, onOpen: (Entry) -> Unit) {
    if (entries.isEmpty()) {
        Panel { Muted("Nothing logged $whenText.") }
        return
    }
    Panel(padding = 0.dp) {
        Text("Eaten $whenText", Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall)
        entries.forEachIndexed { i, entry ->
            if (i > 0) Hairline(Modifier.padding(horizontal = 16.dp))
            ListRow(
                entry.name,
                listOf(entry.brand, amountText(entry.amount, entry.unit)).filter(String::isNotEmpty).joinToString(", "),
                "${whole(entry.nutrients.kcal)} kcal",
                onClick = { onOpen(entry) },
            ) { GradeBadge(entry.grade) }
        }
    }
}

/** Says how reading the food is going while the user is on this screen. */
@Composable
private fun AnalysisStrip(analysis: Analysis, onOpen: () -> Unit, onClose: () -> Unit) {
    val (text, action) = when (analysis) {
        Analysis.Idle -> return
        is Analysis.Running -> "Reading your food" to "Open"
        is Analysis.Failed -> "The food could not be read" to "Open"
        is Analysis.Done -> "Added ${plural(analysis.result.logged.size, "food")}" to "Review"
    }
    Surface(color = MaterialTheme.colorScheme.inverseSurface) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (analysis is Analysis.Running) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), color = MaterialTheme.colorScheme.inverseOnSurface, strokeWidth = 2.dp)
            }
            Text(text, Modifier.weight(1f).padding(vertical = 14.dp), style = MaterialTheme.typography.titleSmall)
            TextButton(onOpen) { Text(action, color = MaterialTheme.colorScheme.inverseOnSurface, fontWeight = FontWeight.Bold) }
            if (analysis !is Analysis.Running) IconButton(onClose) { AppIcon(R.drawable.ic_close, "Dismiss") }
        }
    }
}

@Composable
private fun TrendPanel(data: AppData, today: LocalDate) = Panel {
    var metric by rememberSaveable { mutableStateOf(Metric.WEIGHT) }
    var range by rememberSaveable { mutableStateOf(Range.QUARTER) }
    val isWeight = metric == Metric.WEIGHT
    val points = remember(data, metric, range, today) {
        if (isWeight) data.weightSeries(range, today) else data.nutrientSeries(metric, range, today)
    }
    val first = if (isWeight) data.weights.firstOrNull()?.date else data.entries.firstOrNull()?.date
    // Bars are drawn per whole week or month, so the first one can start before the range does.
    val start = minOf(range.start(today, first), points.firstOrNull()?.from ?: today)

    Chips(Metric.entries, metric, Metric::label, { metric = it })
    Chips(Range.entries, range, Range::label, { range = it })
    if (points.isEmpty()) {
        Muted(
            if (isWeight) "No weight logged in this period. Use the Weight button to add one." else "No food logged in this period.",
            Modifier.padding(vertical = 24.dp),
        )
    } else {
        val goal = metric.goal(data.targets)
        val goalWord = if (metric == Metric.SUGAR || metric == Metric.SALT) "Limit" else "Goal"
        TimeChart(
            points = points,
            kind = if (isWeight) ChartKind.LINE else ChartKind.BARS,
            start = start,
            end = today,
            goal = goal?.let { Goal("$goalWord ${grams(it)} ${metric.unit}", it) },
            color = dietColors.of(metric) ?: MaterialTheme.colorScheme.onSurface,
            readout = { TrendReadout(metric, points, it, data.targets.goalKg.takeIf { isWeight }, data) },
            description = "${metric.label}, ${range.label}. Latest ${grams(points.last().value)} ${metric.unit}.",
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    Comparisons(remember(data, metric, today) { data.compare(metric, today) }, metric)
}

@Composable
private fun TrendReadout(metric: Metric, points: List<Point>, selected: Point?, goalKg: Double?, data: AppData) {
    val isWeight = metric == Metric.WEIGHT
    val value = selected?.value ?: if (isWeight) points.last().value else points.sumOf { it.value } / points.size
    val caption = when {
        selected != null && selected.from == selected.to -> longDate(selected.to)
        selected != null -> "Daily average, ${shortDate(selected.from)} to ${longDate(selected.to)}"
        isWeight -> "Latest, ${longDate(points.last().to)}"
        else -> "Average on logged days"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text(
                "${if (isWeight) oneDecimal(value) else grams(value)} ${metric.unit}",
                style = MaterialTheme.typography.displaySmall,
            )
            Muted(caption)
        }
        val started = data.weights.firstOrNull()?.kg
        if (selected == null && goalKg != null && started != null && abs(goalKg - started) > 0.05) {
            val done = ((value - started) / (goalKg - started) * 100).coerceIn(0.0, 100.0)
            Column(horizontalAlignment = Alignment.End) {
                Text("${whole(done)}%", style = MaterialTheme.typography.displaySmall)
                Muted("of the way to ${grams(goalKg)} kg")
            }
        }
    }
}

@Composable
private fun Comparisons(rows: List<Comparison>, metric: Metric) {
    Text(
        if (metric == Metric.WEIGHT) "Now compared with" else "Last 30 days compared with",
        Modifier.padding(top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
    )
    rows.forEach { row ->
        Hairline()
        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.label, style = MaterialTheme.typography.bodyLarge)
                row.then?.let { Muted("${if (metric == Metric.WEIGHT) oneDecimal(it) else grams(it)} ${metric.unit}") }
            }
            val change = row.change
            val percent = row.percent
            if (change == null || percent == null) {
                Muted("No data")
            } else {
                val color = when (row.better) {
                    true -> dietColors.good
                    false -> dietColors.bad
                    null -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val meaning = when (row.better) { true -> "better"; false -> "worse"; null -> "no change" }
                Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "${signed(percent, oneDecimal(abs(percent)))} percent, $meaning" }, horizontalAlignment = Alignment.End) {
                    val arrow = if (row.better == null) "" else if (change > 0) "▲ " else "▼ "
                    Text("$arrow${signed(percent, oneDecimal(abs(percent)))}%", style = MaterialTheme.typography.titleMedium, color = color)
                    Muted("${signed(change, if (metric == Metric.WEIGHT) oneDecimal(abs(change)) else grams(abs(change)))} ${metric.unit}")
                }
            }
        }
    }
}
