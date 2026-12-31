package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

private val section = Modifier.padding(start = edge, end = edge, top = 32.dp)

@Composable
fun HealthScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    var range by rememberSaveable { mutableStateOf(Range.MONTH) }
    val moved = rememberSaveable { mutableFloatStateOf(0f) }
    val from = range.start(today, data.entries.firstOrNull()?.date)
    val score = remember(data, from, today) { data.habitScore(from, today) }
    val offenders = remember(data, from, today) { data.offenders(from, today) }
    Column {
        ScreenTitle("Health") { IconButton(pages::openLegend) { AppIcon(R.drawable.ic_info, "What the letters mean") } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp)) {
            item { RangePicker(range, { if (it == range) moved.floatValue = 0f; range = it }, Modifier.padding(horizontal = edge)) }
            if (score == null) {
                item {
                    Column(Modifier.padding(edge)) {
                        EmptyNote("No scored food in this period", "Every food gets a letter from A to E when it is read. This page then shows how healthy your habits are.")
                    }
                }
                return@LazyColumn
            }
            item { ScoreCard(score) }
            item { HabitTrend(data, range, moved, today) }
            item {
                Column(section) {
                    SectionTitle("What you ate")
                    GradeShares(score.shares, Modifier.padding(top = 14.dp))
                }
            }
            item { Offenders(offenders, pages) }
            item { Swaps(model, data, pages::openAi) }
        }
    }
}

@Composable
private fun ScoreCard(score: HabitScore) {
    Panel(Modifier.padding(start = edge, end = edge, top = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            GradeBadge(score.grade, 72.dp)
            Column {
                Text("${score.points} of 100", style = MaterialTheme.typography.headlineSmall)
                Muted("Eating habits, ${plural(score.loggedDays, "logged day")}")
            }
        }
    }
    Column(Modifier.padding(start = edge, end = edge, top = 12.dp)) {
        Fact("Average food quality", "${score.quality}")
        Fact("Large amounts of unhealthy food", minus(score.quantityPenalty))
        Fact("Unhealthy food on ${score.unhealthyDays} of ${score.loggedDays} days", minus(score.habitPenalty))
    }
}

private fun minus(points: Int) = if (points == 0) "0" else "−$points"

@Composable
private fun HabitTrend(data: AppData, range: Range, moved: MutableFloatState, today: LocalDate) {
    val points = remember(data, range, today) { data.habitSeries(range, today) }
    var picked by remember(points) { mutableStateOf<LocalDate?>(null) }
    if (points.size < 2) return
    val timeline = remember(points, range, today) {
        val first = points.first().to
        Timeline(today, ChronoUnit.DAYS.between(maxOf(range.start(today, first), first), today) + 1, first, moved)
    }
    val days = timeline.days
    val selected = picked?.takeIf { it in days }?.let { day -> points.find { it.to == day } }
    Column(section) {
        SectionTitle("Over time")
        val point = selected ?: points.lastOrNull { it.to <= days.endInclusive } ?: points.first()
        Muted("${Grade.of(point.value.roundToInt())}, ${whole(point.value)} of 100, ${dates(point.from, point.to)}")
        TimeChart(
            points = points,
            kind = ChartKind.LINE,
            timeline = timeline,
            goal = null,
            selected = selected,
            onPick = { picked = it },
            description = "Habit score, ${range.label} up to ${longDate(days.endInclusive)}",
            modifier = Modifier.padding(top = 16.dp),
            fixed = 0.0..100.0,
            grades = true,
        )
    }
}

@Composable
private fun Offenders(offenders: List<Offender>, pages: Pages) = Column(Modifier.padding(top = 32.dp)) {
    SectionTitle("What pulls it down", Modifier.padding(start = edge, end = edge, bottom = 6.dp))
    if (offenders.isEmpty()) Muted("No D or E foods in this period.", Modifier.padding(horizontal = edge))
    offenders.take(6).forEach { o ->
        val why = when {
            o.isHabit && o.isLarge -> "Often, a lot"
            o.isHabit -> "Often"
            o.isLarge -> "A lot"
            else -> "At times"
        }
        ListRow(o.name, "${plural(o.days, "day")}, ${amountText(o.amount, o.unit)} in total", why, onClick = o.foodId?.let { { pages.openFood(it) } }) {
            GradeBadge(Grade.of(o.points))
        }
    }
}

@Composable
private fun Swaps(model: AppViewModel, data: AppData, openSettings: () -> Unit) = Column(section) {
    val state by model.advice.collectAsStateWithLifecycle()
    val ai by model.ai.collectAsStateWithLifecycle()
    val advice = data.advice
    val running = state is Ask.Running
    SectionTitle("Healthier swaps")
    if (advice == null) Muted("The AI looks at your last 30 days and suggests replacements for the unhealthy foods you eat most.", Modifier.padding(top = 4.dp))
    else AdviceText(advice)
    (state as? Ask.Failed)?.let { ErrorNote(it.message, Modifier.padding(top = 12.dp)) }
    val text = when {
        running -> "Thinking about your habits"
        !ai.isReady -> "Connect your AI first"
        advice == null -> "Suggest swaps"
        else -> "Suggest again"
    }
    val ask = { if (ai.isReady) model.askForAdvice() else openSettings() }
    val place = Modifier.fillMaxWidth().padding(top = 16.dp)
    if (advice == null) PrimaryButton(text, ask, place, enabled = !running, busy = running)
    else SoftButton(text, ask, place, enabled = !running, busy = running)
}

@Composable
private fun AdviceText(advice: Advice) {
    Muted("From ${longDate(advice.date)}")
    Text(advice.summary, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
    advice.swaps.forEach { swap ->
        Panel(Modifier.padding(top = 12.dp)) {
            Muted("Instead of ${swap.food}")
            Text(swap.replaceWith, style = MaterialTheme.typography.titleLarge)
            if (swap.how.isNotEmpty()) Text(swap.how, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
            if (swap.problem.isNotEmpty()) Muted(swap.problem, Modifier.padding(top = 6.dp))
        }
    }
}

/** What the letters mean and how habits are scored. */
@Composable
fun LegendPage(pages: Pages) = Column(Modifier.fillMaxSize()) {
    PageBar("What the letters mean", pages::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = edge).navigationBarsPadding().padding(bottom = 24.dp)) {
        Text(
            "The letter says how good a food is for your health, not for your diet.",
            Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge,
        )
        Grade.entries.forEachIndexed { i, grade ->
            Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GradeBadge(grade, 48.dp)
                Column {
                    val upper = if (i == 0) 100 else Grade.entries[i - 1].from - 1
                    Text("${grade.title}, ${grade.from} to $upper", style = MaterialTheme.typography.titleMedium)
                    Muted(grade.meaning)
                }
            }
        }
        SectionTitle("How your habits are scored", Modifier.padding(top = 20.dp, bottom = 6.dp))
        Text(
            "The score starts from the average of everything you ate, where larger amounts count more. Then points come off for D and E foods in two ways.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Text("Large amounts, up to 30 points", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Muted("A small portion now and then costs nothing. A big bag of chips does, even if it happens only a few times.")
        Text("Too often, up to 25 points", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Muted("One day a week costs nothing. Every day costs the most, even in small amounts, because that is a habit.")
        Muted(
            "Scores are the AI's estimate from the ingredient list. They are a guide for choosing food, not medical advice. You can change a letter by editing the food.",
            Modifier.padding(top = 24.dp),
        )
    }
}
