package dev.bene.litephone.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyColorsTest {
    private val altitudes = (-900..900).map { it / 10f }
    private val heights = (0..50).map { it / 50f }

    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + .05f) / (dark + .05f)
    }

    /** 4.2 is the most that can be reached at the moment when white turns into ink. */
    @Test
    fun `writing is readable on every sky`() = altitudes.forEach { altitude ->
        heights.forEach { height ->
            val sky = SkyColors.at(altitude, height)
            val inTheSun = SkyColors.glow(altitude).compositeOver(sky)
            for (behind in listOf(sky, inTheSun)) {
                val found = contrast(behind, SkyColors.writing(altitude))
                assertTrue("$found at sun $altitude, height $height", found >= 3.8f)
            }
        }
    }

    @Test
    fun `the sky changes without jumps`() = altitudes.zipWithNext { before, after ->
        heights.forEach { height ->
            val (a, b) = SkyColors.at(before, height) to SkyColors.at(after, height)
            assertEquals("sun $after", a.red, b.red, .02f)
            assertEquals("sun $after", a.green, b.green, .02f)
            assertEquals("sun $after", a.blue, b.blue, .02f)
        }
    }.let {}
}
