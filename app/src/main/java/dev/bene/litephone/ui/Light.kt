package dev.bene.litephone.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import dev.bene.litephone.Sun
import kotlin.math.sin

/** The colours of one moment of the day, spread among so many [rings] around the sun, which is one of them. */
@Immutable
class Light private constructor(private val colors: List<Color>, private val rings: Float = RINGS.toFloat()) {
    /** The sky, from the top of the screen down to the horizon. It is always deep enough for [bright] writing. */
    val top get() = colors[0]
    val horizon get() = colors[1]

    val sun get() = colors[6]

    val bright get() = colors[7]
    val dark get() = colors[8]

    /** The same light for another number of rings. More than five get colours in between, fewer do without the outer ones. */
    fun among(rings: Float) = Light(colors, rings.coerceAtLeast(RINGS.toFloat()))
    fun among(rings: Int) = among(rings.toFloat())

    /** The colour of a ring. They are counted from the sun outwards, and the sun itself is 0. */
    fun ring(ring: Int): Color {
        val place = (RINGS - 1) * (1 - ring / (rings - 1)).coerceAtLeast(0f)
        val outer = place.toInt().coerceAtMost(RINGS - 2)
        return lerp(colors[2 + outer], colors[3 + outer], place - outer)
    }

    /** Every ring is lit from behind by the next one, with this [strength] where it begins and 0 at its outer edge. */
    fun lit(ring: Int, strength: Float) = lerp(ring(ring), if (ring == 0) lerp(sun, bright, .6f) else ring(ring - 1), strength)

    /** What to write with on a ring: whichever is easier to read. */
    fun ink(ring: Int = 0) = lit(ring, .12f).let { if (contrast(it, bright) >= contrast(it, dark)) bright else dark }

    companion object {
        /** For so many rings there is a colour. */
        const val RINGS = 5

        fun at(sun: Sun) = at(sun.altitude, evening(sun.azimuth))

        /** With the sun at [altitude] degrees. [evening] goes from 0 before noon to 1 after it. */
        fun at(altitude: Float, evening: Float) =
            Light(mornings.at(altitude).zip(evenings.at(altitude)) { morning, late -> lerp(morning, late, evening) })

        /** The sun rises in the east and sets in the west. Around noon and midnight, one turns into the other. */
        fun evening(azimuth: Float) = (.5f - sin(Math.toRadians(azimuth.toDouble())).toFloat()).coerceIn(0f, 1f)
    }
}

fun contrast(a: Color, b: Color): Float {
    val (one, other) = a.luminance() + .05f to b.luminance() + .05f
    return maxOf(one, other) / minOf(one, other)
}

/** Sky at the top and at the horizon, five rings with the sun as the last, bright and dark writing. */
private class Moment(val altitude: Float, vararg colors: Long) {
    val colors = colors.map { Color(0xFF000000 or it) }
}

private fun List<Moment>.at(altitude: Float): List<Color> {
    val next = indexOfFirst { it.altitude > altitude }.let { if (it < 0) lastIndex else it.coerceAtLeast(1) }
    val (from, to) = this[next - 1] to this[next]
    val way = ((altitude - from.altitude) / (to.altitude - from.altitude)).coerceIn(0f, 1f)
    return from.colors.zip(to.colors) { a, b -> lerp(a, b, way) }
}

private val night = Moment(-18f, 0x04050D, 0x080B1C, 0x0F1738, 0x182553, 0x27407F, 0x3F65B2, 0x86AAF0, 0xDFE7FF, 0x060B24)
private val day = Moment(16f, 0x0A4FD0, 0x1B6BE4, 0x54A4FD, 0x86C4FF, 0xC1E4FD, 0xFBF5DA, 0xFFE07A, 0xFFFFFF, 0x041D4A)

private val mornings = listOf(
    night,
    Moment(-12f, 0x070A20, 0x141A45, 0x262A68, 0x43398A, 0x754C9F, 0xC784B8, 0xF7B9C0, 0xEEE9FF, 0x150A35),
    Moment(-6f, 0x141A4C, 0x3B3580, 0x673B90, 0xA04188, 0xE8798F, 0xFBA18A, 0xFFD3A6, 0xFFF0EA, 0x2C0B3A),
    Moment(-1f, 0x26348C, 0x5548A0, 0x94569F, 0xDC7596, 0xFF9A86, 0xFFBF8F, 0xFFE3AE, 0xFFFFFF, 0x280F42),
    Moment(4f, 0x2F55C4, 0x5C6CD0, 0x9C8AE6, 0xE6A2D2, 0xFFBDB4, 0xFFD9A8, 0xFFF1C2, 0xFFFFFF, 0x1D1248),
    Moment(9f, 0x1B51CB, 0x3E69DA, 0x7F9CF6, 0xBDB0F2, 0xF4C6E2, 0xFFDFC0, 0xFFEEA8, 0xFFFFFF, 0x0F174A),
    day,
)

private val evenings = listOf(
    night,
    Moment(-12f, 0x060619, 0x0F1036, 0x1B1C5C, 0x2F2B86, 0x5341B4, 0x9474E6, 0xC4A8FF, 0xEBE6FF, 0x10083A),
    Moment(-6f, 0x0B0626, 0x23104F, 0x42197A, 0x7A2190, 0xB52A86, 0xF5617F, 0xFFA48B, 0xFFEAF3, 0x2A0330),
    Moment(-.5f, 0x150522, 0x3D0B45, 0x7D1450, 0xC02440, 0xF4602F, 0xFF9433, 0xFFC95A, 0xFFE9D6, 0x34071A),
    Moment(3f, 0x42103A, 0x7C1F3F, 0xB93438, 0xEC6A34, 0xFC9238, 0xFFB44A, 0xFFDB7E, 0xFFF0E0, 0x360A18),
    Moment(7f, 0x7C2350, 0xB84040, 0xEA7C3E, 0xFB9F42, 0xFFBA4E, 0xFFD46C, 0xFFEDA6, 0xFFF6EA, 0x3A0D14),
    Moment(9.5f, 0x50389A, 0xA34C84, 0xF0907A, 0xFFB074, 0xFFC97C, 0xFFE08C, 0xFFF0B0, 0xFFFFFF, 0x2C1030),
    Moment(12.5f, 0x2A4CC0, 0x6A60C0, 0xA596EC, 0xE8A4CC, 0xFFBFA4, 0xFFDC98, 0xFFEC9E, 0xFFFFFF, 0x1A1444),
    day,
)
