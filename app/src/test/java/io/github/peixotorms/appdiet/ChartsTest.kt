package io.github.peixotorms.appdiet

import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import io.github.peixotorms.appdiet.domain.Point
import io.github.peixotorms.appdiet.ui.ChartLine
import io.github.peixotorms.appdiet.ui.Timeline
import io.github.peixotorms.appdiet.ui.dateLabels
import io.github.peixotorms.appdiet.ui.slopes
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartsTest {
    @Test
    fun `a curve stays between the values it connects`() {
        val points = listOf(900f, 2500f, 2400f, 2400f, 3100f, 1100f, 1150f, 1900f).mapIndexed { i, y -> Offset(i * i * 3f, y) }
        val slopes = slopes(points)
        points.zipWithNext().forEachIndexed { i, (a, b) ->
            val third = (b.x - a.x) / 3
            val range = minOf(a.y, b.y) - 0.01f..maxOf(a.y, b.y) + 0.01f
            assertTrue(a.y + slopes[i] * third in range)
            assertTrue(b.y - slopes[i + 1] * third in range)
        }
    }

    @Test
    fun `a single point has a flat curve`() = assertEquals(listOf(0f), slopes(listOf(Offset(1f, 5f))))

    private val today = LocalDate.of(2026, 12, 31)
    private fun weighed(vararg daysAgo: Long) = daysAgo.map { Point(today.minusDays(it), today.minusDays(it), 100.0 + it) }
    private fun line(length: Long, points: List<Point>, back: Float = 0f) =
        Timeline(today, length, points.first().from, mutableFloatStateOf(back)).let { it to ChartLine(points, it, middle = false) }

    @Test
    fun `a chart moves from today to the first day and no further`() {
        val (timeline) = line(30, weighed(100, 0))
        assertEquals(today.minusDays(29)..today, timeline.days)
        timeline.back = 1000f
        assertEquals(today.minusDays(100)..today.minusDays(71), timeline.days)
        timeline.back = -5f
        assertEquals(today, timeline.days.endInclusive)
        // Less than the length: nothing to move.
        val (short) = line(30, weighed(10, 0), back = 50f)
        assertEquals(0f, short.back)
    }

    @Test
    fun `the line goes on through a stretch without points`() {
        val points = weighed(300, 200, 0)
        val (_, gap) = line(30, points, back = 80f) // 109 to 80 days ago
        assertTrue(gap.inView().isEmpty())
        // The neighbours to draw it from, and the values where it enters and leaves.
        assertEquals(1..2, gap.inView().last..gap.inView().first)
        gap.valuesInView().zip(listOf(209.0, 180.0)).forEach { (value, expected) -> assertEquals(expected, value, 0.001) }
        assertEquals(2, gap.valuesInView().size)
        assertEquals(listOf(0, 1, 2), line(301, points).second.inView().toList())
    }

    @Test
    fun `a touch means the closest point or the day itself`() {
        val points = weighed(300, 200, 3)
        val (_, gap) = line(91, points, back = 60f)
        assertEquals(today.minusDays(100), gap.dayAt(100.2f, reach = 4f))
        val (_, near) = line(91, points, back = 150f)
        assertEquals(today.minusDays(200), near.dayAt(203.5f, reach = 4f))
        assertEquals(today.minusDays(205), near.dayAt(204.6f, reach = 4f))
        assertEquals(today.minusDays(201), near.dayAt(200.6f, reach = 0.2f))
        assertEquals(today.minusDays(200), near.dayAt(220f, reach = Float.MAX_VALUE))
        // Outside the line there is nothing but its ends.
        assertEquals(today.minusDays(3), line(30, points).second.dayAt(0f, reach = 1f))
        assertEquals(today.minusDays(300), gap.dayAt(500f, reach = 1f))
    }

    @Test
    fun `dates under a chart stay with their day and never crowd`() {
        fun labels(length: Long, back: Long = 0) = today.minusDays(back).let { dateLabels(it.minusDays(length - 1)..it, today).map { l -> l.second } }
        assertEquals(listOf("25 Dec", "26 Dec", "27 Dec", "28 Dec", "29 Dec", "30 Dec", "31 Dec"), labels(7))
        assertEquals(listOf("7 Dec", "14 Dec", "21 Dec", "28 Dec"), labels(30))
        assertEquals(listOf("Nov 26", "Dec 26"), labels(91))
        assertEquals(listOf("2021", "2022", "2023", "2024", "2025", "2026"), labels(2212))
        assertTrue(labels(30, back = 400).all { it.endsWith(" 25") })
        for (length in listOf(7L, 30L, 91L, 182L, 365L, 730L, 2212L, 9000L)) for (back in 0L..800L step 7) assertTrue(labels(length, back).size in 1..7)
    }
}
