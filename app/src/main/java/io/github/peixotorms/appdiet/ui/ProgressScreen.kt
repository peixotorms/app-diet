package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.Analysis
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Comparison
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.MIN_KCAL_LEFT
import io.github.peixotorms.appdiet.domain.Metric
import io.github.peixotorms.appdiet.domain.Nutrients
import io.github.peixotorms.appdiet.domain.Point
import io.github.peixotorms.appdiet.domain.Range
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.bodyOn
import io.github.peixotorms.appdiet.domain.compare
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.nutrientSeries
import io.github.peixotorms.appdiet.domain.weightSeries
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun ProgressScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    // Null follows today, also after midnight.
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val date = picked?.let(LocalDate::ofEpochDay) ?: today
    fun show(day: LocalDate) {
        picked = if (day >= today) null else day.toEpochDay()
    }
    var showTrend by rememberSaveable { mutableStateOf(false) }
    var choosingDate by rememberSaveable { mutableStateOf(false) }
    var suggesting by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val ai by model.ai.collectAsStateWithLifecycle()
    val analysis by model.analysis.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = edge),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (showTrend) Text("Trend", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                else Row(
                    Modifier.clip(MaterialTheme.shapes.small).clickable(onClickLabel = "Choose a date") { choosingDate = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(dayTitle(date, today), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                    AppIcon(R.drawable.ic_expand, null, Modifier.padding(start = 2.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Segmented(listOf(false, true), showTrend, { if (it) "Trend" else "Day" }, { showTrend = it }, Modifier.width(148.dp))
        }
        if (showTrend) TrendView(data, today, Modifier.weight(1f))
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp)) {
            if (data.profile == null) item {
                Box(Modifier.padding(edge, 8.dp)) {
                    EmptyNote("Start with your profile", "Your height, age and starting weight are needed for BMI and for the weight chart.", "Fill in profile", pages::openProfile)
                }
            }
            if (!ai.isReady) item {
                Box(Modifier.padding(edge, 8.dp)) {
                    EmptyNote("Connect your AI", "Reading photos and notes needs an endpoint, a key and a model.", "Open AI Settings", pages::openAi)
                }
            }
            item { WeekStrip(data, date, today, ::show) }
            item { DaySummary(data.totals(date), data.targets, data.bodyOn(date)?.restingKcal) }
            item {
                Row(Modifier.fillMaxWidth().padding(start = edge, end = edge, top = 28.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(if (date == today) "Eaten today" else "Eaten on ${shortDate(date)}", Modifier.weight(1f))
                    // Ideas are for what is left today, so there are none for other days or once the limit is reached.
                    if (date == today) {
                        SoftButton("Suggest", { suggesting = true }, enabled = data.targets.kcal - data.totals(today).kcal >= MIN_KCAL_LEFT, compact = true)
                    }
                }
            }
            item { Diary(data.entriesByDay[date].orEmpty()) { editing = it.id } }
        }
        AnalysisNote(analysis, onOpen = { pages.tab = Tab.TRACK }, onClose = model::resetAnalysis)
    }

    if (choosingDate) DateDialog(date, today, { choosingDate = false }) { show(it); choosingDate = false }
    if (suggesting) SuggestionsSheet(data, today) { suggesting = false }
    data.entries.find { it.id == editing }?.let { EntrySheet(model, it, today) { editing = null } }
}

/** Seven days with how full each one is. Older days are reached step by step, or with the calendar. */
@Composable
private fun WeekStrip(data: AppData, date: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val last = if (date > today.minusDays(7)) today else date.plusDays(3)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        (6L downTo 0L).map(last::minusDays).forEach { day ->
            val kcal = data.totals(day).kcal
            val tint = dietColors.of(limitPassed(kcal, data.targets.kcal, data.bodyOn(day)?.restingKcal))
            Column(
                Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { onPick(day) }.padding(vertical = 6.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "${dayAndMonth(day, today)}, ${whole(kcal)} kcal" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val quiet = MaterialTheme.colorScheme.onSurfaceVariant
                Text(weekdayLetter(day), style = MaterialTheme.typography.labelSmall, color = quiet)
                if (day == date) Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimary)
                }
                else Ring(kcal / data.targets.kcal, tint.color, Modifier.size(38.dp), 2.5.dp) {
                    Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Which of the two daily limits were passed: the goal, and what the body burns at rest. */
private enum class Limit(val label: String) {
    NONE("Within limits"), RESTING("Over break-even"), GOAL("Over goal"), BOTH("Over both")
}

private fun limitPassed(kcal: Double, goal: Int, resting: Int?): Limit {
    val overGoal = kcal > goal
    val overResting = resting != null && kcal > resting
    return when {
        overGoal && overResting -> Limit.BOTH
        overGoal -> Limit.GOAL
        overResting -> Limit.RESTING
        else -> Limit.NONE
    }
}

/** Blue within both limits, then yellow, orange and red. */
private fun DietColors.of(limit: Limit) = when (limit) {
    Limit.NONE -> neutral
    Limit.RESTING -> caution
    Limit.GOAL -> warning
    Limit.BOTH -> bad
}

/** [resting] is what the body burns without moving. Eating less than that always loses weight. */
@Composable
private fun DaySummary(eaten: Nutrients, targets: Targets, resting: Int?) = Column(Modifier.padding(horizontal = edge)) {
    val left = targets.kcal - eaten.kcal
    val over = left < 0
    Row(Modifier.fillMaxWidth().padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Ring(eaten.kcal / targets.kcal, dietColors.of(limitPassed(eaten.kcal, targets.kcal, resting)).color, Modifier.size(184.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(whole(abs(left)), style = MaterialTheme.typography.displayMedium)
                Muted(if (over) "kcal over" else "kcal left")
            }
        }
        Column(Modifier.padding(start = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Figure("Eaten", "${whole(eaten.kcal)} kcal")
            Figure("Goal", "${whole(targets.kcal.toDouble())} kcal")
            if (resting != null) Column {
                Figure("Max for break-even", "${whole(resting.toDouble())} kcal")
                val room = resting - eaten.kcal
                if (room >= 0) Muted("${whole(room)} kcal left")
                else Text("${whole(-room)} kcal over", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Amount("Protein", eaten.protein, targets.protein, Modifier.weight(1f))
            Amount("Carbs", eaten.carbs, targets.carbs, Modifier.weight(1f))
            Amount("Fat", eaten.fat, targets.fat, Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Amount("Sugar", eaten.sugar, targets.sugar, Modifier.weight(1f), limit = true)
            Amount("Salt", eaten.salt, targets.salt, Modifier.weight(1f), limit = true)
        }
    }
}

@Composable
private fun Figure(label: String, value: String) = Column {
    Muted(label)
    Text(value, style = MaterialTheme.typography.titleLarge)
}

/** Grams of one nutrient against its goal. Going over only matters for a [limit]. */
@Composable
private fun Amount(name: String, eaten: Double, goal: Double, modifier: Modifier, limit: Boolean = false) {
    val over = limit && eaten > goal
    Column(modifier) {
        Muted(name)
        Text("${grams(eaten)} g", style = MaterialTheme.typography.titleLarge)
        Meter(if (goal > 0) eaten / goal else 1.0, if (over) dietColors.bad.color else MaterialTheme.colorScheme.onSurface, Modifier.padding(top = 6.dp, bottom = 6.dp))
        Text(
            when {
                over -> "${grams(eaten - goal)} g over limit"
                limit -> "limit ${grams(goal)} g"
                else -> "${whole(if (goal > 0) eaten / goal * 100 else 0.0)}% of ${grams(goal)} g"
            },
            style = MaterialTheme.typography.bodySmall, maxLines = 1,
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Diary(entries: List<Entry>, onOpen: (Entry) -> Unit) = Column {
    if (entries.isEmpty()) Muted("Nothing logged yet.", Modifier.padding(horizontal = edge))
    entries.forEach { entry ->
        ListRow(
            entry.name,
            listOf(entry.brand, amountText(entry.amount, entry.unit)).filter(String::isNotEmpty).joinToString(", "),
            "${whole(entry.nutrients.kcal)} kcal",
            onClick = { onOpen(entry) },
        ) { GradeBadge(entry.grade) }
    }
}

/** Says how reading the food is going while the user is on this screen. */
@Composable
private fun AnalysisNote(analysis: Analysis, onOpen: () -> Unit, onClose: () -> Unit) {
    val (text, action) = when (analysis) {
        Analysis.Idle -> return
        is Analysis.Running -> "Reading your food" to "Open"
        is Analysis.Failed -> "The food could not be read" to "Open"
        is Analysis.Done -> {
            val foods = analysis.result.logged.size
            val weighed = analysis.result.weights.isNotEmpty()
            when {
                foods == 0 -> "Weight saved"
                weighed -> "Added ${plural(foods, "food")} and your weight"
                else -> "Added ${plural(foods, "food")}"
            } to "Review"
        }
    }
    Surface(Modifier.padding(horizontal = edge, vertical = 10.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (analysis is Analysis.Running) CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), strokeWidth = 2.dp)
            Text(text, Modifier.weight(1f).padding(vertical = 16.dp), style = MaterialTheme.typography.titleSmall)
            TextButton(onOpen) { Text(action, style = MaterialTheme.typography.labelLarge) }
            if (analysis !is Analysis.Running) IconButton(onClose) { AppIcon(R.drawable.ic_close, "Dismiss", Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun TrendView(data: AppData, today: LocalDate, modifier: Modifier) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 16.dp),
) {
    var metric by rememberSaveable { mutableStateOf(Metric.WEIGHT) }
    var range by rememberSaveable { mutableStateOf(Range.QUARTER) }
    val isWeight = metric == Metric.WEIGHT
    val points = remember(data, metric, range, today) {
        if (isWeight) data.weightSeries(range, today) else data.nutrientSeries(metric, range, today)
    }
    val first = if (isWeight) data.weights.firstOrNull()?.date else data.entries.firstOrNull()?.date
    // Bars are drawn per whole week or month, so the first one can start before the range does.
    val start = minOf(range.start(today, first), points.firstOrNull()?.from ?: today)
    val limits = remember(points, data, metric) {
        if (metric == Metric.CALORIES) points.map { limitPassed(it.value, data.targets.kcal, data.bodyOn(it.to)?.restingKcal) } else emptyList()
    }
    val goal = metric.goal(data.targets)
    val colors = dietColors
    val barColors = when (metric) {
        Metric.CALORIES -> limits.map { colors.of(it).color }
        // The same red as on the day itself.
        Metric.SUGAR, Metric.SALT -> points.map { (if (goal != null && it.value > goal) colors.bad else colors.neutral).color }
        else -> emptyList()
    }

    Pills(Metric.entries, metric, Metric::label, { metric = it }, inset = edge)
    Column(Modifier.padding(start = edge, end = edge, top = 22.dp)) {
        if (points.isEmpty()) {
            Muted(if (isWeight) "No weight logged in this period." else "No food logged in this period.", Modifier.padding(vertical = 48.dp))
        } else {
            TimeChart(
                points = points,
                kind = if (isWeight) ChartKind.LINE else ChartKind.BARS,
                start = start,
                end = today,
                goal = goal,
                readout = { TrendReadout(metric, points, it, data) },
                description = "${metric.label}, ${range.label}. Latest ${metricText(metric, points.last().value)} ${metric.unit}.",
                barColors = barColors,
            )
            if (limits.isNotEmpty()) FlowRow(
                Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                limits.distinct().sorted().forEach { limit ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(10.dp).background(colors.of(limit).color, CircleShape))
                        Text(limit.label, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
        RangePicker(range, { range = it }, Modifier.padding(top = 14.dp))
        Comparisons(remember(data, metric, today) { data.compare(metric, today) }, metric)
    }
}

/** Weight keeps its decimal, grams and calories do not need one. */
private fun metricText(metric: Metric, value: Double) = if (metric == Metric.WEIGHT) oneDecimal(value).removeSuffix(".0") else grams(value)

@Composable
fun RangePicker(range: Range, onChange: (Range) -> Unit, modifier: Modifier = Modifier) =
    Segmented(Range.entries, range, Range::short, onChange, modifier.fillMaxWidth(), Range::label)

@Composable
private fun TrendReadout(metric: Metric, points: List<Point>, selected: Point?, data: AppData) {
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
            Row {
                Text(if (isWeight) oneDecimal(value) else grams(value), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium)
                Text(" ${metric.unit}", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Muted(caption)
        }
        // The dotted line in the chart.
        metric.goal(data.targets)?.let { goal ->
            val started = data.weights.firstOrNull()?.kg
            Column(horizontalAlignment = Alignment.End) {
                Text("${metricText(metric, goal)} ${metric.unit}", style = MaterialTheme.typography.titleLarge)
                Muted(
                    if (metric == Metric.SUGAR || metric == Metric.SALT) "Limit"
                    else if (isWeight && started != null && abs(goal - started) > 0.05)
                        "Goal, ${whole(((value - started) / (goal - started) * 100).coerceIn(0.0, 100.0))}% there"
                    else "Goal",
                )
            }
        }
    }
}

@Composable
private fun Comparisons(rows: List<Comparison>, metric: Metric) {
    val isWeight = metric == Metric.WEIGHT
    fun amount(value: Double) = "${if (isWeight) oneDecimal(value) else grams(value)} ${metric.unit}"
    SectionTitle(if (isWeight) "Compared with before" else "Last 30 days, compared", Modifier.padding(top = 32.dp, bottom = 6.dp))
    rows.forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.label, style = MaterialTheme.typography.titleMedium)
                row.then?.let { then -> Muted("${amount(then)}${row.change?.let { ", ${signed(it, amount(abs(it)))}" }.orEmpty()}") }
            }
            val change = row.change
            val percent = row.percent
            if (change == null || percent == null) {
                Muted("No data")
            } else {
                val color = when (row.better) { true -> dietColors.goodText; false -> dietColors.badText; null -> dietColors.neutralText }
                val meaning = when (row.better) { true -> "better"; false -> "worse"; null -> "no change" }
                val arrow = if (row.better == null) "" else if (change > 0) "↑ " else "↓ "
                Text(
                    "$arrow${oneDecimal(abs(percent))}%", Modifier.semantics { contentDescription = "${signed(percent, oneDecimal(abs(percent)))} percent, $meaning" },
                    style = MaterialTheme.typography.titleLarge, color = color,
                )
            }
        }
    }
}
