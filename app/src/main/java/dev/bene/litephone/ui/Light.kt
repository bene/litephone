package dev.bene.litephone.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import dev.bene.litephone.Position
import kotlin.math.sin

/** The colours of one moment of the day. */
@Immutable
class Light private constructor(private val colors: List<Color>) {
    /** The sky, from the top of the screen down to the horizon. Only there it is too bright to write on. */
    val top get() = colors[0]
    val sky get() = colors[1]
    val low get() = colors[2]
    val horizon get() = colors[3]

    val ground get() = colors[7]

    /** The sun from its upper edge to its lower one, or at night the moon, and the light around it. */
    val sun get() = colors[8]
    val sunBelow get() = colors[9]
    val glow get() = colors[10]

    /** To write with. What is written on the sun is cut out of it, so that one sees the sky. */
    val ink get() = colors[11]
    val inSun get() = sky

    /** The land, from the haze at the horizon, 0, to the [ground] in front, 1. */
    fun land(depth: Float): Color {
        val place = depth.coerceIn(0f, 1f) * 4
        val far = place.toInt().coerceAtMost(3)
        return lerp(colors[3 + far], colors[4 + far], place - far)
    }

    /** The colour of one of so many hills. They are counted from far to near, and dark enough to write on. */
    fun hill(hill: Int, count: Int) = land(depth(hill, count.toFloat()))

    companion object {
        fun depth(hill: Int, count: Float) = .5f + .5f * hill / count.coerceAtLeast(1f)

        fun at(sun: Position) = at(sun.altitude, evening(sun.azimuth))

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

/** Four colours of the sky, four of the land, three of the sun, and the writing. */
private class Moment(val altitude: Float, vararg colors: Long) {
    val colors = colors.map { Color(0xFF000000 or it) }
}

private fun List<Moment>.at(altitude: Float): List<Color> {
    val next = indexOfFirst { it.altitude > altitude }.let { if (it < 0) lastIndex else it.coerceAtLeast(1) }
    val (from, to) = this[next - 1] to this[next]
    val way = ((altitude - from.altitude) / (to.altitude - from.altitude)).coerceIn(0f, 1f)
    return from.colors.zip(to.colors) { a, b -> lerp(a, b, way) }
}

private val night = Moment(-18f, 0x03040B, 0x070C24, 0x121B48, 0x30428E, 0x3D50A0, 0x27367F, 0x141B4C, 0x050817,
    0xF3F5FF, 0xC6D2FF, 0x5D78DC, 0xE6ECFF)
private val day = Moment(16f, 0x0747CC, 0x1363E0, 0x388FF6, 0xC4ECF8, 0x84D0C4, 0x1B867D, 0x075B5A, 0x04272F,
    0xFFF7D2, 0xFFE885, 0x5AA6FF, 0xFFFFFF)

private val mornings = listOf(
    night,
    Moment(-12f, 0x060819, 0x121240, 0x34296F, 0x7A55A0, 0x7C58A6, 0x47357F, 0x201C4E, 0x09091F,
        0xF7EDFF, 0xD9C2FF, 0x8A5FC0, 0xEDE8FF),
    Moment(-6f, 0x10174A, 0x352F80, 0x8A4D9C, 0xF29E92, 0xDC8698, 0x854593, 0x3C2B70, 0x100E34,
        0xFFE9D0, 0xFFC79A, 0xF08A8A, 0xFFF1EE),
    Moment(-1f, 0x1C2C8C, 0x5449B2, 0xBA6ABA, 0xFFC2A2, 0xEE9FA4, 0x9F4E9C, 0x563987, 0x151042,
        0xFFF4D8, 0xFFD595, 0xFF9672, 0xFFF8F3),
    Moment(4f, 0x2450BE, 0x4E62C6, 0x947CD6, 0xFFD8BE, 0xD3A6C6, 0x6D61B6, 0x35458E, 0x0F1A48,
        0xFFF8E0, 0xFFE3A6, 0xFFB59A, 0xFFFFFF),
    Moment(9f, 0x1450C6, 0x2868D8, 0x5490EA, 0xFFEBD2, 0x9DC2E2, 0x3272B4, 0x174F86, 0x082544,
        0xFFF9DC, 0xFFEA9E, 0x8DB6FF, 0xFFFFFF),
    day,
)

private val evenings = listOf(
    night,
    Moment(-12f, 0x06051A, 0x15103F, 0x46258A, 0x9A4FC0, 0x8C4CB8, 0x512D90, 0x271A5C, 0x090720,
        0xF4E4FF, 0xD9AEFF, 0x8A50D8, 0xF0E8FF),
    Moment(-6f, 0x0C0728, 0x351058, 0xA02478, 0xFF6E64, 0xE0506E, 0x8C2069, 0x411250, 0x0F051E,
        0xFFE2C8, 0xFFA98A, 0xF2487E, 0xFFEDEA),
    Moment(-.5f, 0x1C093E, 0x6B1463, 0xDE3F48, 0xFFA24C, 0xF2703E, 0xB0294A, 0x5E1446, 0x19051F,
        0xFFEFC4, 0xFFC15A, 0xFF6E34, 0xFFF2E2),
    Moment(3f, 0x30206E, 0x842A72, 0xE35A44, 0xFFBC5E, 0xF79448, 0xBB3B3E, 0x6A2143, 0x200C22,
        0xFFF0C0, 0xFFC858, 0xFF8A3A, 0xFFF6E8),
    Moment(7f, 0x3A3C98, 0x7C5298, 0xCC786C, 0xFFD27E, 0xF6B25A, 0xB0522E, 0x67323A, 0x231826,
        0xFFF2C2, 0xFFD160, 0xFFA648, 0xFFFAF0),
    Moment(9.5f, 0x2A4CAE, 0x5664B2, 0xA083B4, 0xFFDD98, 0xF2C66C, 0xA3692C, 0x5A4A3C, 0x1A2329,
        0xFFF5C8, 0xFFDC6E, 0xFFC46A, 0xFFFDF5),
    Moment(12.5f, 0x0F4DC4, 0x2468D0, 0x4C90DE, 0xFFF0C4, 0xC0D68C, 0x468348, 0x1F5E4A, 0x0A2D2D,
        0xFFF8CF, 0xFFE67E, 0xF2D48A, 0xFFFFFF),
    day,
)
