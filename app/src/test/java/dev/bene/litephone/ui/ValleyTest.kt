package dev.bene.litephone.ui

import dev.bene.litephone.Apps
import dev.bene.litephone.Heavens
import dev.bene.litephone.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The home screen has to work with any choice of apps on any phone, as nobody can repair it once it is locked. */
class ValleyTest {
    /** How wide some names are in this font, as a part of their size: Phone, Messages, Contacts, Signal, WhatsApp, Camera and so on */
    private val usual = listOf(2.95f, 4.7f, 4.35f, 2.85f, 5.1f, 3.9f, 2.6f, 4.5f, 2.9f, 3.1f, 6.6f, 3.4f, 4.1f, 2.5f, 5.4f, 3.7f)

    private fun everywhere(names: List<Float>, notes: (Int) -> Float? = { null }, check: (Valley, where: String) -> Unit) {
        for (count in 1..Apps.MOST) for (width in 320..900 step 20) for (height in 560..1400 step 20) for (bottom in listOf(16f, 24f, 48f)) {
            val valley = Valley(width.toFloat(), height.toFloat(), 40f, bottom, names.take(count), List(count, notes))
            check(valley, "$count apps on $width x $height, bottom $bottom")
        }
    }

    @Test
    fun `there is room for the clock and for every finger`() = everywhere(usual) { valley, where ->
        val isSmall = valley.height < 640
        assertTrue("sky of ${valley.sky} with $where", valley.sky >= 110)
        assertTrue("steps of ${valley.step} with $where", 2 * valley.step >= if (isSmall) 28 else 38)
        assertTrue("names of ${valley.sizes} with $where", valley.sizes.all { it >= if (isSmall) 12 else 16 })
    }

    /** Whoever taps a name has to get that app, and the name must not run into another hill. */
    @Test
    fun `every name stands on its own hill`() {
        val tooLong = usual.mapIndexed { i, wide -> if (i % 5 == 2) 14f else wide }
        for (names in listOf(usual, usual.reversed(), tooLong, List(16) { 1.2f })) {
            everywhere(names) { valley, where -> assertOnHills(valley, names, { null }, where) }
            val notes = { app: Int -> 13f.takeIf { app % 3 == 0 } }
            everywhere(names, notes) { valley, where -> assertOnHills(valley, names, notes, "$where and notes") }
        }
    }

    private fun assertOnHills(valley: Valley, names: List<Float>, notes: (Int) -> Float?, where: String) = valley.sizes.forEachIndexed { i, size ->
        val wide = minOf(maxOf(names[i] * size, (notes(i) ?: 0f) * Valley.NOTE * size), valley.longest)
        val half = if (notes(i) == null) Type.CAPITALS / 2 * size else (Type.CAPITALS * 1.5f + .35f) / 2 * size
        for (away in listOf(Valley.MARGIN, Valley.MARGIN + wide)) for (up in listOf(-half, half)) {
            val x = if (i % 2 == 0) away else valley.width - away
            assertEquals("name $i of $size with $where", i, valley.appAt(x, valley.height - valley.hill(i).high + valley.middle - up))
        }
    }

    @Test
    fun `names have their full size unless they are very long`() {
        for ((width, height) in listOf(360f to 640f, 360f to 780f, 393f to 851f, 411f to 914f, 448f to 998f)) for (count in listOf(1, 5, 16)) {
            val valley = Valley(width, height, 40f, 24f, usual.take(count))
            assertEquals("$count apps on $width x $height", 1, valley.sizes.toSet().size)
        }
        // And then the others do not get smaller with them.
        fun sizes(last: Float) = Valley(411f, 914f, 40f, 24f, listOf(3f, 3f, 3f, 3f, last)).sizes
        assertEquals(sizes(3f).take(4), sizes(20f).take(4))
        assertTrue("${sizes(20f)}", sizes(20f)[4] < sizes(20f)[0])
    }

    @Test
    fun `the sky and the ground belong to no app`() = everywhere(usual) { valley, where ->
        assertNull(where, valley.appAt(valley.width / 2, 60f))
        assertNull(where, valley.appAt(valley.width / 2, valley.height - valley.bottom - 30))
    }

    /** Even in windows that no phone has, and with the sun anywhere. */
    @Test
    fun `there is always something to draw`() {
        val times = List(12) { 1_798_800_000_000 + it * 7_000_000 }
        for ((width, height) in listOf(240f to 400f, 320f to 240f, 1280f to 800f, 2000f to 300f)) for (count in 0..Apps.MOST) {
            val valley = Valley(width, height, 24f, 16f, usual.take(count), textScale = 1.25f)
            val lands = times.map { valley.under(Heavens(it, Place(-33.9, 151.2))) } +
                List(11) { sunrise(width, 24f, .5f + it / 20f, count, risen = it / 10f) }
            for (land in lands + lands.map { it.flooded(Land.RIDGES + count / 2, height) }) {
                val where = "$count apps on $width x $height"
                assertEquals(where, Land.RIDGES + Apps.MOST + 1, land.hills.size)
                assertTrue(where, land.sun.radius > 0 && land.haze > 0 && land.skyline.isFinite() && land.sun.high.isFinite())
                for (hill in land.hills) for (x in 0..4) assertTrue(where, hill.at(width * x / 4).isFinite() && hill.misty > 0)
            }
        }
    }

    /** Each hill is drawn only as far down as one can see it, past the ones in front. That must never leave a hole. */
    @Test
    fun `the land has no holes`() {
        for ((width, height) in listOf(320f to 560f, 360f to 640f, 411f to 914f, 1280f to 800f)) for (count in 0..Apps.MOST) {
            val valley = Valley(width, height, 24f, 16f, usual.take(count))
            val lands = listOf(valley.under(Heavens(1_798_800_000_000, Place(52.5, 13.4))), sunrise(width, 24f, .6f, count, 1f), sunrise(width, 24f, 1f, 3, .5f))
            for (land in lands + lands.map { it.flooded(Land.RIDGES + count / 2, height) } + lerp(lands[0], lands[1], .4f)) {
                val feet = land.feet(width, edge = -10f)
                for (hill in 0 until land.hills.lastIndex) {
                    // What is in front of it, and the rest sunk into the ground
                    val front = land.copy(hills = land.hills.mapIndexed { i, it -> if (i > hill) it else it.copy(high = -9_999f) })
                    for (x in 0..width.toInt() step 4) {
                        assertTrue("hill $hill of $count at $x on $width x $height", maxOf(front.at(x.toFloat(), width), -10f) >= feet[hill])
                    }
                }
                assertEquals(-10f, feet.last(), 0f)
            }
        }
    }
}
