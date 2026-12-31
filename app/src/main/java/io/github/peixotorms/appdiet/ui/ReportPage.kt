package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.Ask
import io.github.peixotorms.appdiet.domain.Alert
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.MonthScore
import io.github.peixotorms.appdiet.domain.REPORT_DAYS
import io.github.peixotorms.appdiet.domain.Replacement
import io.github.peixotorms.appdiet.domain.Report
import io.github.peixotorms.appdiet.domain.Trend
import io.github.peixotorms.appdiet.domain.trendOf
import kotlin.math.abs

/** The AI's recommendations for the last 30 days. */
@Composable
fun ReportPage(model: AppViewModel, data: AppData, pages: Pages) = Column(Modifier.fillMaxSize()) {
    val state by model.report.collectAsStateWithLifecycle()
    val running = state is Ask.Running
    val report = data.report
    PageBar("Recommendations", pages::back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = edge, end = edge, bottom = 24.dp)) {
        (state as? Ask.Failed)?.let { ErrorNote(it.message, Modifier.padding(bottom = 16.dp)) }
        if (running) Working("Looking at your last 30 days. This can take a few minutes, and you can leave this page.", Modifier.padding(vertical = 12.dp))
        if (report != null) ReportText(report)
    }
    if (report != null || !running) SoftButton(
        if (report == null) "Try again" else "Make a new report", model::makeReport,
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = edge, vertical = 16.dp), enabled = !running,
    )
}

@Composable
private fun ReportText(report: Report) {
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            GradeBadge(Grade.of(report.points), 72.dp)
            Column {
                Text(trendTitle(report.change), style = MaterialTheme.typography.headlineSmall)
                Muted("${report.points} of 100 ${if (report.isFull) "in $REPORT_DAYS days" else "so far"}" + report.change?.let { ", ${signed(it.toDouble(), "${abs(it)}")} compared with before" }.orEmpty())
            }
        }
        if (report.months.size > 1) Months(report.months)
    }
    if (!report.isFull) Panel(Modifier.padding(top = 12.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Text("Not enough for a full report yet", style = MaterialTheme.typography.titleMedium)
        Muted("Food was logged on ${report.loggedDays} of the last $REPORT_DAYS days. This is what shows so far.", Modifier.padding(top = 2.dp))
    }
    Text(report.summary, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.bodyLarge)

    val (goal, health) = report.replacements.partition { it.forGoal }
    Replacements("What to replace", health)
    Replacements("Better for your goal", goal)
    if (report.alerts.isNotEmpty()) {
        SectionTitle("Ingredients that add up", Modifier.padding(top = 32.dp))
        report.alerts.forEach { AlertText(it, report.loggedDays) }
    }
    if (report.processed.isNotEmpty()) {
        SectionTitle("Processed food", Modifier.padding(top = 32.dp))
        Muted("${report.unhealthyShare}% of what you ate has a D or an E")
        Text(report.processed, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge)
    }
    Muted("Written by the AI on ${longDate(report.date)}. It can be wrong and does not replace a doctor.", Modifier.padding(top = 32.dp))
}

private fun trendTitle(change: Int?) = when (change?.let(::trendOf)) {
    null -> "Your last 30 days"
    Trend.BETTER -> "You are eating better"
    Trend.STEADY -> "You are eating as before"
    Trend.WORSE -> "You are eating worse"
}

/** One letter for every 30 days, up to six. */
@Composable
private fun Months(months: List<MonthScore>) = Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    months.forEach {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GradeBadge(Grade.of(it.points), 36.dp)
            Text("${it.points}", style = MaterialTheme.typography.labelMedium)
            Text(shortDate(it.to), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Replacements(title: String, list: List<Replacement>) {
    if (list.isEmpty()) return
    SectionTitle(title, Modifier.padding(top = 32.dp))
    list.forEach { r ->
        Panel(Modifier.padding(top = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GradeBadge(r.points?.let(Grade::of), 40.dp)
                Column {
                    Text(r.food, style = MaterialTheme.typography.titleMedium)
                    Muted("${plural(r.days, "day")}, ${amountText(r.amount, r.unit)} in total")
                }
            }
            if (r.problem.isNotEmpty()) Text(r.problem, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium)
            Muted("Instead", Modifier.padding(top = 14.dp))
            Text(r.replaceWith, style = MaterialTheme.typography.titleLarge)
            if (r.how.isNotEmpty()) Text(r.how, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AlertText(alert: Alert, loggedDays: Int) = Column(Modifier.padding(top = 18.dp)) {
    IngredientTitle(alert.name, alert.level)
    val more = alert.foods.size - 3
    Muted("${alert.days} of ${plural(loggedDays, "logged day")}, in ${alert.foods.take(3).joinToString(", ")}${if (more > 0) " and $more more" else ""}")
    if (alert.effect.isNotEmpty()) Text(alert.effect, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
}
