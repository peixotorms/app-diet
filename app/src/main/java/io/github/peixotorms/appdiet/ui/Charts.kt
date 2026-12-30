package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Point
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class ChartKind { LINE, BARS }

data class Goal(val label: String, val value: Double)

/**
 * A chart over time. Touching or dragging picks a point, and [readout] says what it is above the chart, where the
 * finger does not cover it.
 */
@Composable
fun TimeChart(
    points: List<Point>,
    kind: ChartKind,
    start: LocalDate,
    end: LocalDate,
    goal: Goal?,
    color: Color,
    readout: @Composable (selected: Point?) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    /** Fixed scale, for scores. Otherwise the scale follows the values. */
    fixed: ClosedFloatingPointRange<Double>? = null,
    /** Draws the health letters along the left edge instead of numbers. */
    grades: Boolean = false,
) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = dietColors.grid
    val gradeColors = Grade.entries.map { dietColors.of(it) }
    val scale = remember(points, goal, fixed, kind) { fixed?.let { Scale(it.start, it.endInclusive, 20.0) } ?: scaleFor(points, goal, kind) }
    val days = max(1L, ChronoUnit.DAYS.between(start, end) + if (kind == ChartKind.BARS) 1 else 0).toFloat()

    /** 0 to 1 along the time axis: the middle of a bar, or the day of a line's point. */
    fun position(p: Point): Float =
        if (kind == ChartKind.BARS) (ChronoUnit.DAYS.between(start, p.from) + (ChronoUnit.DAYS.between(p.from, p.to) + 1) / 2f) / days
        else ChronoUnit.DAYS.between(start, p.to) / days

    Column(modifier) {
        readout(selected?.let(points::getOrNull))
        Canvas(
            Modifier.fillMaxWidth().padding(top = 8.dp).height(200.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) {
                    fun pick(x: Float) {
                        val left = LEFT_AXIS.dp.toPx()
                        val t = (x - left) / (size.width - left - RIGHT_PAD.dp.toPx())
                        selected = points.indices.minByOrNull { abs(position(points[it]) - t) }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pick(down.position.x)
                        // Only sideways drags belong to the chart; up and down still scroll the page.
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume(); pick(change.position.x) }
                        if (drag != null) horizontalDrag(drag.id) { it.consume(); pick(it.position.x) }
                    }
                },
        ) {
            val left = LEFT_AXIS.dp.toPx()
            val right = size.width - RIGHT_PAD.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 22.dp.toPx()
            val plotWidth = right - left
            fun x(t: Float) = left + t * plotWidth
            fun y(v: Double) = (bottom - (v - scale.min) / (scale.max - scale.min) * (bottom - top)).toFloat()

            if (grades) {
                Grade.entries.forEachIndexed { i, grade ->
                    val upper = if (i == 0) 100 else Grade.entries[i - 1].from
                    val y1 = y(upper.toDouble())
                    val y2 = y(grade.from.toDouble())
                    drawRoundRect(gradeColors[i], Offset(left - 8.dp.toPx(), y1 + 1.dp.toPx()), Size(4.dp.toPx(), y2 - y1 - 2.dp.toPx()), CornerRadius(2.dp.toPx()))
                    if (i > 0) drawLine(grid, Offset(left, y1), Offset(right, y1), 1.dp.toPx())
                    val text = measurer.measure(grade.name, label.copy(color = ink))
                    drawText(text, topLeft = Offset(left - 14.dp.toPx() - text.size.width, (y1 + y2 - text.size.height) / 2))
                }
                drawLine(grid, Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())
            } else {
                var tick = scale.min
                while (tick <= scale.max + scale.step / 1000) {
                    drawLine(grid, Offset(left, y(tick)), Offset(right, y(tick)), 1.dp.toPx())
                    val text = measurer.measure(tickText(tick, scale.step), label)
                    drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, y(tick) - text.size.height / 2))
                    tick += scale.step
                }
            }
            timeLabels(measurer, label, start, end).forEach { (t, text) ->
                val wanted = x(t) - text.size.width / 2
                drawText(text, topLeft = Offset(wanted.coerceIn(left, max(left, size.width - text.size.width)), bottom + 5.dp.toPx()))
            }

            when (kind) {
                ChartKind.BARS -> points.forEachIndexed { i, p ->
                    val slot = (ChronoUnit.DAYS.between(p.from, p.to) + 1) / days * plotWidth
                    val width = min(24.dp.toPx(), max(1f, slot - 2.dp.toPx()))
                    val topY = min(y(p.value), bottom - 1)
                    val radius = CornerRadius(min(4.dp.toPx(), width / 2))
                    val bar = Path().apply {
                        addRoundRect(RoundRect(Rect(x(position(p)) - width / 2, topY, x(position(p)) + width / 2, bottom), radius, radius))
                    }
                    drawPath(bar, color.copy(alpha = if (selected == null || selected == i) 1f else 0.35f))
                }

                ChartKind.LINE -> {
                    val line = Path()
                    points.forEachIndexed { i, p ->
                        if (i == 0) line.moveTo(x(position(p)), y(p.value)) else line.lineTo(x(position(p)), y(p.value))
                    }
                    if (points.size > 1) {
                        val area = Path().apply {
                            addPath(line)
                            lineTo(x(position(points.last())), bottom)
                            lineTo(x(position(points.first())), bottom)
                            close()
                        }
                        drawPath(area, color.copy(alpha = 0.08f))
                    }
                }
            }

            if (goal != null) {
                val goalY = y(goal.value)
                drawLine(
                    muted, Offset(left, goalY), Offset(right, goalY), 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                )
                val text = measurer.measure(goal.label, label.copy(color = ink))
                val pad = 4.dp.toPx()
                // Above the line, unless there is no room there.
                val textTop = if (goalY - text.size.height - pad < 0) goalY + pad / 2 else goalY - text.size.height - pad / 2
                val textLeft = right - text.size.width - pad
                drawRoundRect(surface.copy(alpha = 0.88f), Offset(textLeft - pad, textTop), Size(text.size.width + pad * 2, text.size.height.toFloat()), CornerRadius(pad))
                drawText(text, topLeft = Offset(textLeft, textTop))
            }

            if (kind == ChartKind.LINE && points.isNotEmpty()) {
                val line = Path()
                points.forEachIndexed { i, p ->
                    if (i == 0) line.moveTo(x(position(p)), y(p.value)) else line.lineTo(x(position(p)), y(p.value))
                }
                drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val marked = points.getOrNull(selected ?: points.lastIndex) ?: points.last()
                val center = Offset(x(position(marked)), y(marked.value))
                if (selected != null) drawLine(muted, Offset(center.x, top), Offset(center.x, bottom), 1.dp.toPx())
                drawCircle(surface, 7.dp.toPx(), center)
                drawCircle(color, 5.dp.toPx(), center)
            }
        }
    }
}

private const val LEFT_AXIS = 40
private const val RIGHT_PAD = 8

class Scale(val min: Double, val max: Double, val step: Double)

/** Round limits around the values. Bars always start at zero; lines zoom in on their range. */
fun scaleFor(points: List<Point>, goal: Goal?, kind: ChartKind): Scale {
    val values = points.map { it.value } + listOfNotNull(goal?.value)
    if (values.isEmpty()) return Scale(0.0, 1.0, 0.5)
    var low = if (kind == ChartKind.BARS) 0.0 else values.min()
    var high = values.max()
    if (high - low < 1e-6 || kind == ChartKind.LINE && high - low < 2) {
        high += 1
        if (kind == ChartKind.LINE) low -= 1
    }
    val rough = (high - low) / 4
    val magnitude = 10.0.pow(floor(log10(rough)))
    val step = listOf(1.0, 2.0, 5.0, 10.0).first { rough / magnitude <= it } * magnitude
    return Scale(floor(low / step) * step, ceil(high / step - 1e-9) * step, step)
}

private fun tickText(value: Double, step: Double): String =
    if (step >= 1) whole(value) else if (step >= 0.1) oneDecimal(value) else String.format(Locale.US, "%.2f", value)

private fun timeLabels(measurer: TextMeasurer, style: TextStyle, start: LocalDate, end: LocalDate) = run {
    val days = ChronoUnit.DAYS.between(start, end)
    val pattern = if (days > 200) "MMM yy" else "d MMM"
    val format = DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH)
    listOf(0f, 0.5f, 1f).map { t -> t to measurer.measure(start.plusDays((days * t).toLong()).format(format), style) }
}

/** What share of the food had each letter, as one bar with a legend. */
@Composable
fun GradeShares(shares: Map<Grade, Double>, modifier: Modifier = Modifier) {
    val present = shares.filterValues { it >= 0.005 }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().height(28.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            present.forEach { (grade, share) ->
                val color = dietColors.of(grade)
                Box(
                    Modifier.weight(share.toFloat().coerceAtLeast(0.02f)).height(28.dp).clip(RoundedCornerShape(4.dp)).background(color),
                    contentAlignment = Alignment.Center,
                ) {
                    if (share >= 0.08) Text(grade.name, style = MaterialTheme.typography.titleMedium, color = color.readable)
                }
            }
        }
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            present.forEach { (grade, share) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(dietColors.of(grade)))
                    Text("${grade.name} ${if (share < 0.01) "under 1" else whole(share * 100)}%", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
