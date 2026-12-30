package io.github.peixotorms.appdiet

import androidx.compose.ui.geometry.Offset
import io.github.peixotorms.appdiet.ui.slopes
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
}
