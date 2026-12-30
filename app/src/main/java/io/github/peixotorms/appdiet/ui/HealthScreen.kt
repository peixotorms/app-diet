package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.Ask
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.Advice
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.HabitScore
import io.github.peixotorms.appdiet.domain.Offender
import io.github.peixotorms.appdiet.domain.Range
import io.github.peixotorms.appdiet.domain.habitScore
import io.github.peixotorms.appdiet.domain.habitSeries
import io.github.peixotorms.appdiet.domain.offenders
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HealthScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages, goTo: (Tab) -> Unit) {
    var range by rememberSaveable { mutableStateOf(Range.MONTH) }
    val from = range.start(today, data.entries.firstOrNull()?.date)
    val score = remember(data, from, today) { data.habitScore(from, today) }
    val offenders = remember(data, from, today) { data.offenders(from, today) }
    Column {
        ScreenTitle("Health") { IconButton(pages::openLegend) { AppIcon(R.drawable.ic_info, "What the letters mean") } }
        LazyColumn(Modifier.weight(1f), contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Chips(Range.entries, range, Range::label, { range = it }) }
            if (score == null) {
                item { EmptyNote("No scored food in this period", "Every food gets a letter from A to F when it is read. This page then shows how healthy your habits are.") }
                return@LazyColumn
            }
            item { ScorePanel(score) }
            item { TrendPanel(data, range, today) }
            item {
                Panel {
                    Text("What you ate, by letter", style = MaterialTheme.typography.titleMedium)
                    GradeShares(score.shares, Modifier.padding(top = 10.dp))
                }
            }
            item { OffendersPanel(offenders, pages) }
            item { AdvicePanel(model, data, today) { goTo(Tab.SETTINGS) } }
        }
    }
}

@Composable
private fun ScorePanel(score: HabitScore) = Panel {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        GradeBadge(score.grade, 80.dp)
        Column(Modifier.weight(1f)) {
            Text("Eating habits", style = MaterialTheme.typography.titleSmall)
            Text("${score.points}", style = MaterialTheme.typography.displayMedium)
            Muted("of 100, from ${plural(score.loggedDays, "logged day")}")
        }
    }
    Rule(4.dp, Modifier.padding(top = 14.dp))
    ScoreRow("Average food quality", "${score.quality}")
    Hairline()
    ScoreRow("Large amounts of unhealthy food", minus(score.quantityPenalty))
    Hairline()
    ScoreRow("Unhealthy food too often (${score.unhealthyDays} of ${score.loggedDays} days)", minus(score.habitPenalty))
}

private fun minus(points: Int) = if (points == 0) "0" else "−$points"

@Composable
private fun ScoreRow(label: String, value: String) = Row(Modifier.padding(vertical = 9.dp)) {
    Text(label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
    Text(value, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun TrendPanel(data: AppData, range: Range, today: LocalDate) {
    val points = remember(data, range, today) { data.habitSeries(range, today) }
    if (points.size < 2) return
    Panel {
        TimeChart(
            points = points,
            kind = ChartKind.LINE,
            start = points.first().to,
            end = today,
            goal = null,
            color = MaterialTheme.colorScheme.onSurface,
            fixed = 0.0..100.0,
            grades = true,
            readout = { selected ->
                val point = selected ?: points.last()
                val grade = Grade.of(point.value.roundToInt())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    GradeBadge(grade, 36.dp)
                    Column {
                        Text("${whole(point.value)} of 100", style = MaterialTheme.typography.titleMedium)
                        Muted("${shortDate(point.from)} to ${longDate(point.to)}")
                    }
                }
            },
            description = "Habit score over ${range.label}, now ${whole(points.last().value)} of 100",
        )
    }
}

@Composable
private fun OffendersPanel(offenders: List<Offender>, pages: Pages) = Panel(padding = 0.dp) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
        Text("What pulls it down", style = MaterialTheme.typography.titleMedium)
        if (offenders.isEmpty()) Muted("No D, E or F foods in this period.", Modifier.padding(bottom = 10.dp))
    }
    offenders.take(6).forEachIndexed { i, o ->
        if (i > 0) Hairline(Modifier.padding(horizontal = 16.dp))
        val why = when {
            o.isHabit && o.isLarge -> "Often, and a lot"
            o.isHabit -> "Often"
            o.isLarge -> "A lot"
            else -> "Now and then"
        }
        ListRow(
            o.name, "${plural(o.days, "day")}, ${amountText(o.amount, o.unit)} in total", why,
            onClick = o.foodId?.let { { pages.openFood(it) } },
        ) { GradeBadge(Grade.of(o.points)) }
    }
}

@Composable
private fun AdvicePanel(model: AppViewModel, data: AppData, today: LocalDate, openSettings: () -> Unit) = Panel {
    val state by model.advice.collectAsStateWithLifecycle()
    val ai by model.ai.collectAsStateWithLifecycle()
    Text("Healthier swaps", style = MaterialTheme.typography.titleMedium)
    val advice = data.advice
    if (advice == null) Muted("The AI looks at your last 30 days and suggests replacements for the unhealthy foods you eat most.")
    else AdviceText(advice)
    (state as? Ask.Failed)?.let { ErrorNote(it.message, Modifier.padding(top = 12.dp)) }
    val running = state is Ask.Running
    Button(
        { if (ai.isReady) model.askForAdvice() else openSettings() },
        Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp),
        enabled = !running,
        shape = MaterialTheme.shapes.medium,
    ) {
        if (running) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
        Text(
            when {
                running -> "Thinking about your habits"
                !ai.isReady -> "Connect your AI first"
                advice == null -> "Suggest swaps"
                else -> "Suggest again"
            },
        )
    }
}

@Composable
private fun AdviceText(advice: Advice) {
    Muted("From ${longDate(advice.date)}")
    Text(advice.summary, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
    advice.swaps.forEach { swap ->
        Hairline(Modifier.padding(vertical = 12.dp))
        Text("${swap.food} → ${swap.replaceWith}", style = MaterialTheme.typography.titleMedium)
        if (swap.problem.isNotEmpty()) Muted(swap.problem, Modifier.padding(top = 2.dp))
        if (swap.how.isNotEmpty()) Text(swap.how, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** What the letters mean and how habits are scored. */
@Composable
fun LegendPage(pages: Pages) = Column(Modifier.fillMaxSize()) {
    PageBar("What the letters mean", pages::back)
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "The letter says how good a food is for your health, not for your diet. Calories do not count. Olive oil scores well although it is rich, and a zero-sugar drink scores badly if it is mostly additives.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Panel(padding = 0.dp) {
            Grade.entries.forEachIndexed { i, grade ->
                if (i > 0) Hairline(Modifier.padding(horizontal = 16.dp))
                Row(Modifier.padding(16.dp, 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GradeBadge(grade, 44.dp)
                    Column {
                        val upper = if (i == 0) 100 else Grade.entries[i - 1].from - 1
                        Text("${grade.title}, ${grade.from} to $upper", style = MaterialTheme.typography.titleMedium)
                        Muted(grade.meaning)
                    }
                }
            }
        }
        Panel {
            Text("How your habits are scored", style = MaterialTheme.typography.titleMedium)
            Text(
                "The score starts from the average of everything you ate, where larger amounts count more. Then points come off for D, E and F foods in two ways.",
                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
            )
            Hairline(Modifier.padding(vertical = 10.dp))
            Text("Large amounts, up to 30 points", style = MaterialTheme.typography.titleSmall)
            Muted("A small portion now and then costs nothing. A big bag of chips does, even if it happens only a few times.")
            Hairline(Modifier.padding(vertical = 10.dp))
            Text("Too often, up to 25 points", style = MaterialTheme.typography.titleSmall)
            Muted("One day a week costs nothing. Every day costs the most, even in small amounts, because that is a habit.")
        }
        Muted("Scores are the AI's estimate from the ingredient list. They are a guide for choosing food, not medical advice. You can change a letter by editing the food.")
    }
}
