package dev.bene.litephone.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.bene.litephone.App
import dev.bene.litephone.Apps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** The home screen has to work with any choice of apps on any phone, as nobody can repair it once it is locked. */
class BandsTest {
    private fun apps(count: Int) = List(count) { App("app$it", "App $it", "app$it") }

    private fun everywhere(check: (Bands, where: String) -> Unit) {
        for (count in 1..Apps.MOST) for (width in 320..900 step 20) for (height in 560..1400 step 20) for (bottom in listOf(16, 24, 48)) {
            check(Bands(apps(count), width.dp, height.dp, 40.dp, bottom.dp), "$count apps on $width x $height, bottom $bottom")
        }
    }

    @Test
    fun `there is room for the clock and for every finger`() = everywhere { bands, where ->
        assertTrue("sky of ${bands.horizon} with $where", bands.horizon - bands.top >= 90.dp)
        assertTrue("bands of ${bands.band} with $where", bands.band >= if (bands.height < 640.dp) 36.dp else 43.dp)
    }

    @Test
    fun `every ring lies outside of the one before`() = everywhere { bands, where ->
        assertEquals(where, maxOf(Light.RINGS, bands.apps.size), bands.sunrise.rings.size)
        bands.sunrise.rings.zipWithNext { inner, outer -> assertTrue("$inner, $outer with $where", outer > inner) }
        assertEquals(where, bands.apps.indices.reversed().toList(), bands.apps.map(bands::ringOf))
    }

    /** The widths of Phone, Messages, Contacts, Signal and WhatsApp in this font */
    private val five = listOf(2.95f, 4.7f, 4.35f, 2.85f, 5.1f)

    @Test
    fun `the five names have their full size on usual phones`() {
        for ((width, height) in listOf(360 to 640, 360 to 780, 393 to 851, 411 to 914, 448 to 998)) {
            val bands = Bands(apps(5), width.dp, height.dp, 40.dp, 24.dp)
            val size = bands.band * .41f
            assertEquals("$width x $height", List(5) { size }, bands.nameSizes(size, five))
        }
    }

    @Test
    fun `names fit into their rings unless they are far too long`() = everywhere { bands, where ->
        val largest = bands.band * .41f
        for (wide in listOf(1f, 5f, 7f, 9f, 14f)) {
            val names = bands.apps.indices.map { if (it == bands.apps.lastIndex) wide else 3f }
            bands.nameSizes(largest, names).forEachIndexed { i, size ->
                assertTrue("$size with $where", size in largest * .59f..largest * 1.01f)
                val (room, wide) = bands.longest(bands.apps[i]) to size * names[i]
                val isCut = size <= largest * .61f
                assertTrue("$wide in $room with $where", isCut || wide <= room)
                // The upper corners of the capitals, which are cut to this size or have it already
                val corners = bands.widthOf(bands.apps[i], .5f - Type.CAPITALS / 2 * (size / bands.band))
                assertTrue("${minOf(wide, room)} in $corners with $where", minOf(wide, room) <= corners)
            }
        }
    }

    @Test
    fun `the buttons in the foot stay inside the sun and have room`() = everywhere { bands, where ->
        // They end in half circles of 26 dp, whose centres are this far from that of the sun.
        val away = hypot(bands.footWidth.value / 2 - 26, bands.bottom.value + 42 - 10)
        assertTrue("$away + 26 in ${bands.sunrise.rings.first()} with $where", away + 26 <= bands.sunrise.rings.first().value)
        assertTrue("${bands.footWidth} with $where", bands.footWidth >= 204.dp) // Three switches
    }

    @Test
    fun `one long name shrinks the others only a little`() {
        val bands = Bands(apps(5), 411.dp, 914.dp, 40.dp, 24.dp)
        val sizes = bands.nameSizes(36.dp, listOf(3f, 3f, 3f, 3f, 12f))
        assertClose(27.dp, sizes.first())
        assertTrue("${sizes.last()}", sizes.last() < 27.dp)
    }

    @Test
    fun `no apps at all are no reason to crash`() {
        val bands = Bands(emptyList(), 411.dp, 914.dp, 40.dp, 24.dp)
        assertEquals(emptyList<Dp>(), bands.nameSizes(36.dp, emptyList()))
    }

    private fun assertClose(expected: Dp, actual: Dp) = assertEquals(expected.value, actual.value, .01f)
}
