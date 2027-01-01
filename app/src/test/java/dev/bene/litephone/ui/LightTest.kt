package dev.bene.litephone.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.bene.litephone.Apps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LightTest {
    private val altitudes = (-900..900).map { it / 10f }
    private val evenings = listOf(0f, .25f, .5f, .75f, 1f)

    private fun always(check: (light: Light, moment: String) -> Unit) = evenings.forEach { evening ->
        altitudes.forEach { check(Light.at(it, evening), "sun at $it, evening $evening") }
    }

    private fun assertReadable(least: Float, background: Color, ink: Color, moment: String) =
        contrast(background, ink).let { assertTrue("$it at $moment", it >= least) }

    @Test
    fun `text is readable all over the sky`() = always { light, moment ->
        for (height in 0..4) assertReadable(4.5f, lerp(light.top, light.horizon, height / 4f), light.bright, moment)
    }

    /** The clock is large, and stands where the first ring already lights up the sky. */
    @Test
    fun `the clock is readable at the horizon`() = always { light, moment ->
        assertReadable(3f, lerp(light.horizon, light.ring(Light.RINGS - 1), .45f), light.bright, moment)
    }

    /** The names are large too. In the minutes when they turn from bright to dark, not much more than this is possible. */
    @Test
    fun `names are readable on every ring`() = always { light, moment ->
        for (rings in 1..Apps.MOST) for (ring in 0 until rings) for (strength in listOf(0f, .12f, .25f)) {
            val among = light.among(rings)
            assertReadable(3.4f, among.lit(ring, strength), among.ink(ring), "$moment, ring $ring of $rings")
        }
    }

    /** From the sun outwards, whatever the number of rings, and with fewer than five, as if the outer ones were missing. */
    @Test
    fun `the colours are spread among the rings`() = always { light, moment ->
        for (rings in 1..Apps.MOST) {
            val among = light.among(rings)
            assertEquals(moment, light.sun, among.ring(0))
            if (rings >= Light.RINGS) assertClose(light.ring(Light.RINGS - 1), among.ring(rings - 1), moment)
            else for (ring in 0 until rings) assertClose(light.ring(ring), among.ring(ring), moment)
        }
    }

    @Test
    fun `the light changes without jumps`() = evenings.forEach { evening ->
        altitudes.zipWithNext { before, after ->
            val (a, b) = Light.at(before, evening) to Light.at(after, evening)
            assertClose(a.top, b.top, "sky at $after")
            assertClose(a.horizon, b.horizon, "horizon at $after")
            for (ring in 0 until Light.RINGS) assertClose(a.ring(ring), b.ring(ring), "ring at $after")
        }
    }

    @Test
    fun `morning turns into evening at noon`() {
        assertEquals(0f, Light.evening(110f), 0f)
        assertEquals(.5f, Light.evening(180f), .001f)
        assertEquals(1f, Light.evening(250f), 0f)
        assertEquals(Light.evening(359.9f), Light.evening(.1f), .01f)
    }

    private fun assertClose(a: Color, b: Color, moment: String) {
        assertEquals(moment, a.red, b.red, .03f)
        assertEquals(moment, a.green, b.green, .03f)
        assertEquals(moment, a.blue, b.blue, .03f)
    }
}
