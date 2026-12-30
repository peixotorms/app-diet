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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.pow

/** A line zooms in on its values and has a scale. A curve starts at zero, is smooth, and has a pin instead of a scale. */
enum class ChartKind { LINE, CURVE }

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
) {
    var selected by remember(points) { mutableStateOf<Int?>(null) }
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = dietColors.grid
    val color = dietColors.line
    val curved = kind == ChartKind.CURVE
    val leftPad = (if (curved) CURVE_PAD else LEFT_AXIS).dp
    val rightPad = (if (curved) CURVE_PAD else RIGHT_PAD).dp
    val letters = Grade.entries.map { dietColors.of(it) }
    val scale = remember(points, goal, fixed, kind) { fixed?.let { Scale(it.start, it.endInclusive, 20.0) } ?: scaleFor(points, goal, kind) }
    val days = max(1L, ChronoUnit.DAYS.between(start, end) + if (curved) 1 else 0).toFloat()

    /** 0 to 1 along the time axis: the middle of the days a curve's point covers, or the day of a line's point. */
    fun position(p: Point): Float =
        if (curved) (ChronoUnit.DAYS.between(start, p.from) + (ChronoUnit.DAYS.between(p.from, p.to) + 1) / 2f) / days
        else ChronoUnit.DAYS.between(start, p.to) / days

    fun PointerInputScope.nearest(x: Float): Int? {
        val left = leftPad.toPx()
        val t = (x - left) / (size.width - left - rightPad.toPx())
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
            val left = leftPad.toPx()
            val right = size.width - rightPad.toPx()
            // A curve needs room for the pin above its highest point.
            val top = (if (curved) 38 else 8).dp.toPx()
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
                    drawPath(squircle(center - Offset(badge / 2, badge / 2), Size(badge, badge)), letters[i].color)
                    val text = measurer.measure(grade.name, label.copy(color = letters[i].ink))
                    drawText(text, topLeft = center - Offset(text.size.width / 2f, text.size.height / 2f))
                }
            } else if (curved) {
                drawLine(grid, Offset(0f, bottom), Offset(size.width, bottom), 1.dp.toPx())
                for (i in 0..CURVE_TICKS) {
                    val at = x(i / CURVE_TICKS.toFloat())
                    drawLine(grid, Offset(at, bottom - 14.dp.toPx()), Offset(at, bottom), 1.dp.toPx())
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

            if (goal != null) {
                drawLine(
                    ink, Offset(left, y(goal)), Offset(right, y(goal)), 1.5.dp.toPx(), StrokeCap.Round,
                    PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
                )
            }

            if (points.isNotEmpty()) {
                val at = points.map { Offset(x(position(it)), y(it.value)) }
                val line = if (curved) smooth(at) else Path().apply { at.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
                val area = Path().apply {
                    addPath(line)
                    lineTo(at.last().x, bottom)
                    lineTo(at.first().x, bottom)
                    close()
                }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = if (curved) 0.28f else 0.14f), color.copy(alpha = 0f)), top, bottom))
                drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val center = at.getOrNull(selected ?: at.lastIndex) ?: at.last()
                if (curved) {
                    drawPin(center - Offset(0f, 5.dp.toPx()), color, surface)
                } else {
                    if (selected != null) drawLine(muted, Offset(center.x, top), Offset(center.x, bottom), 1.dp.toPx())
                    drawCircle(surface, 7.dp.toPx(), center)
                    drawCircle(color, 5.dp.toPx(), center)
                }
            }
        }
    }
}

/** A map pin whose point is at [tip]. */
private fun DrawScope.drawPin(tip: Offset, color: Color, dot: Color) {
    val radius = 12.dp.toPx()
    val center = tip - Offset(0f, radius + 6.dp.toPx())
    val tail = Path().apply {
        moveTo(center.x - radius * 0.6f, center.y + radius * 0.8f)
        lineTo(tip.x, tip.y)
        lineTo(center.x + radius * 0.6f, center.y + radius * 0.8f)
        close()
    }
    drawPath(tail, color)
    drawCircle(color, radius, center)
    drawCircle(dot, 4.5.dp.toPx(), center)
}

private fun smooth(points: List<Offset>) = Path().apply {
    val slopes = slopes(points)
    points.forEachIndexed { i, p ->
        if (i == 0) {
            moveTo(p.x, p.y)
        } else {
            val before = points[i - 1]
            val third = (p.x - before.x) / 3
            cubicTo(before.x + third, before.y + slopes[i - 1] * third, p.x - third, p.y - slopes[i] * third, p.x, p.y)
        }
    }
}

/** The slope at each point of a smooth curve that never goes above or below the values it connects. */
fun slopes(points: List<Offset>): List<Float> {
    val steps = points.zipWithNext { a, b -> (b.y - a.y) / (b.x - a.x) }
    return points.indices.map { i ->
        val before = steps.getOrNull(i - 1)
        val after = steps.getOrNull(i)
        when {
            before == null || after == null -> 0f
            before * after <= 0 -> 0f
            else -> 2 * before * after / (before + after)
        }
    }
}

private const val LEFT_AXIS = 38
private const val RIGHT_PAD = 8
private const val CURVE_PAD = 14
private const val CURVE_TICKS = 8

class Scale(val min: Double, val max: Double, val step: Double)

/** Round limits around the values of a line. A curve has no numbers beside it, so it goes from zero to its highest value. */
fun scaleFor(points: List<Point>, goal: Double?, kind: ChartKind): Scale {
    val values = points.map { it.value } + listOfNotNull(goal)
    if (values.isEmpty()) return Scale(0.0, 1.0, 0.5)
    var low = values.min()
    var high = values.max()
    if (kind == ChartKind.CURVE) return Scale(0.0, max(high, 0.01), high)
    if (high - low < 2) {
        high += 1
        low -= 1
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
