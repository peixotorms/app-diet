package io.github.peixotorms.appdiet.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.Point
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/** A line zooms in on its values and has a scale. A curve starts at zero, is smooth, and has a pin instead of a scale. */
enum class ChartKind { LINE, CURVE }

/** The days a chart shows: [length] of them up to today, or older ones after dragging, but never from before [first]. */
@Stable
class Timeline(val today: LocalDate, length: Long, first: LocalDate, private val moved: MutableFloatState) {
    val length = max(2L, length)
    private val furthest = max(0L, ChronoUnit.DAYS.between(first, today) + 1 - this.length).toFloat()

    /** Days from the right end of the chart to today, with a fraction while it moves. */
    var back: Float
        get() = moved.floatValue.coerceIn(0f, furthest)
        set(value) {
            moved.floatValue = value.coerceIn(0f, furthest)
        }

    /** The whole days in view. */
    val days: ClosedRange<LocalDate> by derivedStateOf {
        val end = today.minusDays(back.roundToLong())
        end.minusDays(this.length - 1)..end
    }
}

/**
 * One line through all [points], of which the days of [timeline] are in view. Dragging sideways moves through time, up
 * and down still scrolls the page. A tap picks a day, and so does dragging after a long press.
 */
@Composable
fun TimeChart(
    points: List<Point>,
    kind: ChartKind,
    timeline: Timeline,
    goal: Double?,
    selected: Point?,
    onPick: (LocalDate) -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    /** Lets days between two points be picked too, and marks the points once days are wide enough to tell apart. */
    everyDay: Boolean = false,
    /** Fixed scale, for scores. Otherwise the scale follows the values in view. */
    fixed: ClosedFloatingPointRange<Double>? = null,
    /** Draws the health letters along the left edge instead of numbers. */
    grades: Boolean = false,
) {
    val measurer = rememberTextMeasurer(cacheSize = 32)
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
    val line = remember(points, timeline, kind) { ChartLine(points, timeline, middle = curved) }
    val scale by remember(line, goal, fixed) { derivedStateOf { fixed?.let { Scale(it.start, it.endInclusive, 20.0) } ?: scaleFor(line.valuesInView(), goal, kind) } }
    // The scale changes with the days in view, so it glides instead of jumping.
    val (low, high) = key(line, goal) { animateFloatAsState(scale.min.toFloat()) to animateFloatAsState(scale.max.toFloat()) }
    val pads = with(LocalDensity.current) { (leftPad + rightPad).toPx() }
    var chartWidth by remember { mutableFloatStateOf(0f) }
    val dayWidth = max(1f, chartWidth - pads) / (timeline.length - 1)

    fun PointerInputScope.pick(x: Float) {
        val age = timeline.back + (size.width - rightPad.toPx() - x) / dayWidth
        onPick(line.dayAt(age, if (everyDay) 16.dp.toPx() / dayWidth else Float.MAX_VALUE))
    }

    Canvas(
        modifier.fillMaxWidth().height(208.dp)
            .onSizeChanged { chartWidth = it.width.toFloat() }
            .semantics { contentDescription = description }
            .scrollable(
                rememberScrollableState { pixels ->
                    val before = timeline.back
                    timeline.back = before + pixels / dayWidth
                    (timeline.back - before) * dayWidth
                },
                Orientation.Horizontal,
            )
            .pointerInput(line, dayWidth) { detectTapGestures { pick(it.x) } }
            .pointerInput(line, dayWidth) { detectDragGesturesAfterLongPress({ pick(it.x) }) { change, _ -> pick(change.position.x) } },
    ) {
        val left = leftPad.toPx()
        val right = size.width - rightPad.toPx()
        // A curve needs room for the pin above its highest point.
        val top = (if (curved) 38 else 8).dp.toPx()
        val bottom = size.height - 22.dp.toPx()
        val day = (right - left) / (timeline.length - 1)
        fun x(age: Float) = right - (age - timeline.back) * day
        fun y(v: Double) = (bottom - (v - low.value) / (high.value - low.value) * (bottom - top)).toFloat()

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
            val gap = (right - left) / CURVE_TICKS
            var at = left + timeline.back * day % gap - gap
            while (at <= size.width) {
                drawLine(grid, Offset(at, bottom - 14.dp.toPx()), Offset(at, bottom), 1.dp.toPx())
                at += gap
            }
        } else {
            var tick = scale.min
            while (tick <= scale.max + scale.step / 1000) {
                val at = y(tick)
                if (at in top - 1..bottom + 1) {
                    drawLine(grid, Offset(left, at), Offset(right, at), 1.dp.toPx())
                    val text = measurer.measure(tickText(tick, scale.step), label)
                    drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, at - text.size.height / 2))
                }
                tick += scale.step
            }
        }
        val names = dateLabels(timeline.days, timeline.today).map { (date, name) -> date to measurer.measure(name, label) }
        // With large text, a week has room for every other day only.
        val crowded = timeline.length <= 10 && names.any { it.second.size.width + 6.dp.toPx() > day }
        names.filter { !crowded || it.first.toEpochDay() % 2 == 0L }.forEach { (date, text) ->
            val middle = x(ChronoUnit.DAYS.between(date, timeline.today).toFloat())
            drawText(text, topLeft = Offset(max(0f, middle - text.size.width / 2), bottom + 5.dp.toPx()))
        }

        if (goal != null) {
            drawLine(
                ink, Offset(left, y(goal)), Offset(right, y(goal)), 1.5.dp.toPx(), StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 5.dp.toPx())),
            )
        }

        // Two more points on each side bring the line in and out of view without a break.
        val inView = line.inView()
        val drawn = max(0, inView.first - 2)..min(points.lastIndex, inView.last + 2)
        val at = drawn.map { Offset(x(line.ages[it]), y(points[it].value)) }.toMutableList()
        // Level from the last point to today, so days without a new one are not blank.
        if (drawn.last == points.lastIndex && points.last().to < timeline.today) at += Offset(x(0f), at.last().y)
        val path = if (curved) smooth(at) else Path().apply { at.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
        val area = Path().apply {
            addPath(path)
            lineTo(at.last().x, bottom)
            lineTo(at.first().x, bottom)
            close()
        }
        clipRect(if (curved) 0f else left, 0f, size.width, size.height) {
            drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = if (curved) 0.28f else 0.14f), color.copy(alpha = 0f)), top, bottom))
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (everyDay && day >= 8.dp.toPx()) inView.forEach { drawCircle(color, 3.dp.toPx(), Offset(x(line.ages[it]), y(points[it].value))) }
        }

        val marked = selected ?: inView.lastOrNull()?.let(points::get) ?: return@Canvas
        val center = Offset(x(line.age(marked)), y(marked.value))
        if (curved) {
            drawPin(center - Offset(0f, 5.dp.toPx()), color, surface)
        } else {
            if (selected != null) drawLine(muted, Offset(center.x, top), Offset(center.x, bottom), 1.dp.toPx())
            drawCircle(surface, 7.dp.toPx(), center)
            drawCircle(color, 5.dp.toPx(), center)
            // Hollow: a day between two points.
            if (marked !in points) drawCircle(surface, 3.dp.toPx(), center)
        }
    }
}

/** Where [points] are in time, as days before today. A point is at its last day, or in the [middle] of the days it covers. */
class ChartLine(private val points: List<Point>, private val timeline: Timeline, private val middle: Boolean) {
    fun age(p: Point): Float = ChronoUnit.DAYS.between(p.to, timeline.today) + if (middle) ChronoUnit.DAYS.between(p.from, p.to) / 2f else 0f

    /** Oldest first, so the numbers go down. */
    val ages = FloatArray(points.size) { age(points[it]) }

    private val oldest get() = timeline.back + timeline.length - 1

    /** The first point that is not older than [age]. */
    private fun from(age: Float): Int {
        var low = 0
        var high = ages.size
        while (low < high) {
            val mid = (low + high) / 2
            if (ages[mid] > age) low = mid + 1 else high = mid
        }
        return low
    }

    /** The points on the screen. When there are none, it is an empty range between the points on both sides. */
    fun inView(): IntRange {
        val first = from(oldest + 0.5f)
        var last = first
        while (last < ages.size && ages[last] >= timeline.back - 0.5f) last++
        return first until last
    }

    /** The values on the screen, with those of the line where it enters and leaves. */
    fun valuesInView(): List<Double> = inView().map { points[it].value } + valueAt(oldest) + valueAt(timeline.back)

    private fun valueAt(age: Float): Double {
        val i = from(age)
        if (i == 0) return points.first().value
        if (i == points.size) return points.last().value
        val part = (ages[i - 1] - age) / (ages[i - 1] - ages[i])
        return points[i - 1].value + (points[i].value - points[i - 1].value) * part
    }

    /** The day that a touch at [age] means: the one of the closest point, or without a point within [reach] days, the touched day. */
    fun dayAt(age: Float, reach: Float): LocalDate {
        if (age >= ages.first()) return points.first().to
        if (age <= ages.last()) return points.last().to
        val i = from(age)
        val near = if (ages[i - 1] - age < age - ages[i]) i - 1 else i
        val isNear = abs(ages[near] - age) <= max(reach, 0.5f) && points[near].to in timeline.days
        return if (isNear) points[near].to else timeline.today.minusDays(age.roundToLong())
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

data class Scale(val min: Double, val max: Double, val step: Double)

/** Round limits around the values of a line. A curve has no numbers beside it, so it goes from zero to its highest value. */
fun scaleFor(shown: List<Double>, goal: Double?, kind: ChartKind): Scale {
    val values = shown + listOfNotNull(goal)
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

/** The days with a label under a chart. A label stays with its day while the chart moves. */
fun dateLabels(days: ClosedRange<LocalDate>, today: LocalDate): List<Pair<LocalDate, String>> {
    val span = ChronoUnit.DAYS.between(days.start, days.endInclusive) + 1
    fun months(step: Int): List<LocalDate> = generateSequence(days.start.withDayOfMonth(1)) { it.plusMonths(1) }.takeWhile { it <= days.endInclusive }
        .filter { it >= days.start && (it.year * 12 + it.monthValue - 1) % step == 0 }.toList()
    val dates = when {
        span <= 10 -> generateSequence(days.start) { it.plusDays(1) }.takeWhile { it <= days.endInclusive }.toList()
        span <= 45 -> generateSequence(days.start.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))) { it.plusWeeks(1) }.takeWhile { it <= days.endInclusive }.toList()
        span <= 120 -> months(1)
        span <= 230 -> months(2)
        span <= 500 -> months(3)
        span <= 1000 -> months(6)
        else -> months(12 * ceil(span / 365.0 / 7).toInt())
    }
    return dates.map { date ->
        val pattern = when {
            span <= 10 || span <= 45 && date.year == today.year -> "d MMM"
            span <= 45 -> "d MMM yy"
            span <= 1000 -> "MMM yy"
            else -> "yyyy"
        }
        date to date.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
    }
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
