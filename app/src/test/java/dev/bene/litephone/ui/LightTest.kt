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
    fun `text is readable in the sky`() = always { light, moment ->
        for (height in 0..4) assertReadable(4.5f, lerp(light.top, light.sky, height / 4f), light.ink, moment)
    }

    /** The clock is large, and stands a little lower. */
    @Test
    fun `the clock is readable near the horizon`() = always { light, moment -> assertReadable(3f, light.low, light.ink, moment) }

    /** The names are large too. The mist below them makes their hills a little lighter. */
    @Test
    fun `names are readable on every hill`() = always { light, moment ->
        for (count in 1..Apps.MOST) for (hill in 0 until count) for (mist in listOf(0f, .04f, .08f)) {
            assertReadable(3f, light.land(Light.depth(hill, count.toFloat()) - mist), light.ink, "$moment, hill $hill of $count")
        }
    }

    @Test
    fun `what is cut out of the sun is readable`() = always { light, moment ->
        for (color in listOf(light.sun, light.sunBelow)) assertReadable(3.5f, color, light.inSun, moment)
    }

    @Test
    fun `hills are darker the nearer they are`() = always { light, moment ->
        for (count in 2..Apps.MOST) for (hill in 1 until count) {
            assertTrue("$moment, hill $hill of $count", contrast(light.hill(hill, count), Color.White) > contrast(light.hill(hill - 1, count), Color.White))
        }
    }

    @Test
    fun `the light changes without jumps`() = evenings.forEach { evening ->
        altitudes.zipWithNext { before, after ->
            val (a, b) = Light.at(before, evening) to Light.at(after, evening)
            assertClose(a.top, b.top, "top at $after")
            assertClose(a.sky, b.sky, "sky at $after")
            assertClose(a.low, b.low, "low at $after")
            assertClose(a.sunBelow, b.sunBelow, "sun at $after")
            for (depth in 0..4) assertClose(a.land(depth / 4f), b.land(depth / 4f), "land at $after")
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
