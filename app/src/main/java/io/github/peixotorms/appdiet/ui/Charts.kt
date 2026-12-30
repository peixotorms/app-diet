package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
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
    goal: Double?,
    readout: @Composable (selected: Point?) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    /** Fixed scale, for scores. Otherwise the scale follows the values. */
    fixed: ClosedFloatingPointRange<Double>? = null,
    /** Draws the health letters along the left edge instead of numbers. */
    grades: Boolean = false,
    /** One color per bar. Bars without one are blue. */
    barColors: List<Color> = emptyList(),
) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = dietColors.grid
    val color = if (kind == ChartKind.LINE) dietColors.line else dietColors.neutral.color
    val letters = Grade.entries.map { dietColors.of(it) }
    val scale = remember(points, goal, fixed, kind) { fixed?.let { Scale(it.start, it.endInclusive, 20.0) } ?: scaleFor(points, goal, kind) }
    val days = max(1L, ChronoUnit.DAYS.between(start, end) + if (kind == ChartKind.BARS) 1 else 0).toFloat()

    /** 0 to 1 along the time axis: the middle of a bar, or the day of a line's point. */
    fun position(p: Point): Float =
        if (kind == ChartKind.BARS) (ChronoUnit.DAYS.between(start, p.from) + (ChronoUnit.DAYS.between(p.from, p.to) + 1) / 2f) / days
        else ChronoUnit.DAYS.between(start, p.to) / days

    fun PointerInputScope.nearest(x: Float): Int? {
        val left = LEFT_AXIS.dp.toPx()
        val t = (x - left) / (size.width - left - RIGHT_PAD.dp.toPx())
        return points.indices.minByOrNull { abs(position(points[it]) - t) }
    }

    Column(modifier) {
        readout(selected?.let(points::getOrNull))
        Canvas(
            Modifier.fillMaxWidth().padding(top = 16.dp).height(208.dp)
                .semantics { contentDescription = description }
                .pointerInput(points) { detectTapGestures { selected = nearest(it.x) } }
                // Only sideways drags belong to the chart; up and down still scroll the page.
                .pointerInput(points) { detectHorizontalDragGestures { change, _ -> selected = nearest(change.position.x) } },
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
                    val y1 = y(if (i == 0) 100.0 else Grade.entries[i - 1].from.toDouble())
                    val y2 = y(grade.from.toDouble())
                    drawLine(grid, Offset(left, y2), Offset(right, y2), 1.dp.toPx())
                    val badge = 20.dp.toPx()
                    val center = Offset(badge / 2, (y1 + y2) / 2)
                    drawRoundRect(letters[i].color, center - Offset(badge / 2, badge / 2), Size(badge, badge), CornerRadius(badge * 0.3f))
                    val text = measurer.measure(grade.name, label.copy(color = letters[i].ink))
                    drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
                }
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
                    val width = (slot * 0.62f).coerceIn(1f, 16.dp.toPx())
                    val topY = min(y(p.value), bottom - 1)
                    val radius = CornerRadius(min(4.dp.toPx(), width / 2))
                    val bar = Path().apply {
                        addRoundRect(RoundRect(Rect(x(position(p)) - width / 2, topY, x(position(p)) + width / 2, bottom), radius, radius))
                    }
                    drawPath(bar, barColors.getOrElse(i) { color }.copy(alpha = if (selected == null || selected == i) 1f else 0.3f))
                }

                // Drawn last, over the goal line.
                ChartKind.LINE -> Unit
            }

            if (goal != null) {
                drawLine(
                    ink, Offset(left, y(goal)), Offset(right, y(goal)), 1.5.dp.toPx(), StrokeCap.Round,
                    PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
                )
            }

            if (kind == ChartKind.LINE && points.isNotEmpty()) {
                val line = Path()
                points.forEachIndexed { i, p ->
                    if (i == 0) line.moveTo(x(position(p)), y(p.value)) else line.lineTo(x(position(p)), y(p.value))
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(x(position(points.last())), bottom)
                    lineTo(x(position(points.first())), bottom)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.14f), color.copy(alpha = 0f)), top, bottom))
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

private const val LEFT_AXIS = 38
private const val RIGHT_PAD = 8

class Scale(val min: Double, val max: Double, val step: Double)

/** Round limits around the values. Bars always start at zero; lines zoom in on their range. */
fun scaleFor(points: List<Point>, goal: Double?, kind: ChartKind): Scale {
    val values = points.map { it.value } + listOfNotNull(goal)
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

/** What share of the food had each letter, as one bar with the letters under it. */
@Composable
fun GradeShares(shares: Map<Grade, Double>, modifier: Modifier = Modifier) {
    val present = shares.filterValues { it >= 0.005 }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            present.forEach { (grade, share) ->
                Box(Modifier.weight(share.toFloat().coerceAtLeast(0.03f)).height(12.dp).clip(RoundedCornerShape(4.dp)).background(dietColors.of(grade).color))
            }
        }
        FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            present.forEach { (grade, share) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(dietColors.of(grade).color))
                    Text("${grade.name}  ${if (share < 0.01) "under 1" else whole(share * 100)}%", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}
