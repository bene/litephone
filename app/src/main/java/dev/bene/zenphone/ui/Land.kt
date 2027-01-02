package dev.bene.zenphone.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.util.lerp
import dev.bene.zenphone.Apps
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sign
import kotlin.math.sqrt

/**
 * A hill that comes in from one side of the screen. Its [crest] is so far from that side and so [high] above the lower
 * edge. Towards the other side it goes down by [fall], most of it within its [reach], and on the near side only by
 * [back]. All of it in dp.
 *
 * Its [depth] in the land says what colour it has, and that grows lighter by [mist] until so far below the crest.
 */
@Immutable
data class Hill(
    val crest: Float, val high: Float, val fall: Float, val reach: Float,
    val depth: Float = 1f, val mist: Float = 0f, val misty: Float = 90f, val back: Float = .15f * reach,
) {
    /** How high the land is, so far from the side of the hill. */
    fun at(x: Float) = high - down(x) * (1 - bell(x))

    private fun slope(x: Float) = -2 * down(x) * (x - crest) / reach / reach * bell(x)
    private fun down(x: Float) = if (x < crest) back else fall
    private fun bell(x: Float) = ((x - crest) / reach).let { exp(-it * it) }

    /**
     * The hill as far down as its [foot], on a screen so [wide] with the lower edge at [edge], both in pixels. Made of no
     * more than ten parts: everything beyond that Android has to draw without the graphics chip, and that is slow.
     */
    fun Density.outline(isRight: Boolean, wide: Float, edge: Float, foot: Float) = Path().apply {
        fun place(x: Float, high: Float) = Offset(if (isRight) wide - x * density else x * density, edge - high * density)
        val end = wide / density + ASIDE
        val top = crest.coerceIn(0f, end)
        place(-ASIDE, foot).let { moveTo(it.x, it.y) }
        place(-ASIDE, at(-ASIDE)).let { lineTo(it.x, it.y) }
        // Curves that have the height and the slope of the hill at both of their ends are as good as the hill itself.
        val ends = listOf(-ASIDE, (top - ASIDE) / 2, top) + (1..4).map { top + (end - top) * it / 4 }
        ends.zipWithNext { from, to ->
            val third = (to - from) / 3
            val one = place(from + third, at(from) + slope(from) * third)
            val two = place(to - third, at(to) - slope(to) * third)
            val three = place(to, at(to))
            cubicTo(one.x, one.y, two.x, two.y, three.x, three.y)
        }
        place(end, foot).let { lineTo(it.x, it.y) }
        close()
    }

    companion object {
        /** So far beyond the screen that one does not see where a hill begins. */
        private const val ASIDE = 4f

        /** How far from its crest a hill has gone down by so much. */
        fun distance(down: Float, fall: Float, reach: Float) = reach * sqrt(-ln(1 - (down / fall).coerceIn(0f, .95f)))
    }
}

/** The sun, or the moon at a certain [age]: from 0, the new moon, over .5, all of it, to 1. */
@Immutable
data class Disc(val x: Float, val high: Float, val radius: Float, val age: Float = .5f, val shine: Float = 1f) {
    val top get() = high + radius

    /** What is lit of it. */
    fun Density.face(edge: Float): Path {
        val center = Offset(x * density, edge - high * density)
        val side = sign(.5f - age)
        val round = Rect(center, radius * density)
        if (side == 0f) return Path().apply { addOval(round) }
        // From the upper end along the outside to the lower one, and back along the border between day and night
        val middle = cos(2 * PI.toFloat() * age)
        val inner = Rect(center.x - round.width / 2 * abs(middle), round.top, center.x + round.width / 2 * abs(middle), round.bottom)
        return Path().apply {
            arcTo(round, -90f, 180 * side, forceMoveTo = true)
            arcTo(inner, 90f, if (middle > 0) -180 * side else 180 * side, forceMoveTo = false)
            close()
        }
    }
}

/** All there is to see behind a page, in dp above its lower edge. */
@Immutable
data class Land(
    /** From far to near. They come in from the left and from the right in turn. */
    val hills: List<Hill>,
    /** Where the sky ends, and how far up it is hazy from there. */
    val skyline: Float,
    val haze: Float,
    val sun: Disc,
    /** How much there is to see of the rays around the sun, by which a [Timer] is set. */
    val rays: Float = 0f,
) {
    /** How high it is at a place, whichever hill that may be. */
    fun at(x: Float, width: Float) = hills.indices.maxOf { at(it, x, width) }

    private fun at(hill: Int, x: Float, width: Float) = hills[hill].at(if (hill % 2 == 0) x else width - x)

    /** How far down one can see each of the hills, past those in front of it. The last one goes down to the [edge]. */
    fun feet(width: Float, edge: Float): List<Float> {
        val places = 12
        val front = FloatArray(places + 1) { edge }
        return hills.indices.reversed().map { hill ->
            val foot = front.min() - if (hill == hills.lastIndex) 0f else width / 20 // It may be lower between two places.
            for (i in front.indices) front[i] = maxOf(front[i], at(hill, width * i / places, width))
            foot
        }.asReversed()
    }

    /** With one of the [hills] changed. */
    fun with(hill: Int, change: Hill.() -> Hill) = copy(hills = hills.mapIndexed { i, it -> if (i == hill) it.change() else it })

    /** With one hill in front of everything, so large that the screen is full of it. */
    fun flooded(hill: Int, height: Float) = copy(
        hills = hills.mapIndexed { i, it ->
            if (i < hill) it else if (i == hill) it.copy(high = height + it.fall + 60, misty = 1.5f * height) else it.copy(high = -30f)
        },
    )

    companion object {
        const val RIDGES = 2
        private const val HILLS = RIDGES + Apps.MOST

        /** Without a name, or with one: whatever there is no need for lies behind the ground, ready to come up. */
        fun of(ridges: List<Hill>, hills: List<Hill>, ground: Hill, skyline: Float, haze: Float, sun: Disc): Land {
            val under = ground.copy(high = ground.high - ground.fall - 20)
            fun List<Hill>.filled(size: Int) = List(size) { getOrElse(it) { under } }
            return Land(ridges.filled(RIDGES) + hills.filled(Apps.MOST) + ground, skyline, haze, sun)
        }
    }
}

fun lerp(a: Hill, b: Hill, way: Float) = Hill(
    lerp(a.crest, b.crest, way), lerp(a.high, b.high, way), lerp(a.fall, b.fall, way), lerp(a.reach, b.reach, way),
    lerp(a.depth, b.depth, way), lerp(a.mist, b.mist, way), lerp(a.misty, b.misty, way), lerp(a.back, b.back, way),
)

fun lerp(a: Disc, b: Disc, way: Float) =
    Disc(lerp(a.x, b.x, way), lerp(a.high, b.high, way), lerp(a.radius, b.radius, way), lerp(a.age, b.age, way), lerp(a.shine, b.shine, way))

fun lerp(a: Land, b: Land, way: Float) = Land(
    a.hills.zip(b.hills) { from, to -> lerp(from, to, way) },
    lerp(a.skyline, b.skyline, way), lerp(a.haze, b.haze, way), lerp(a.sun, b.sun, way), lerp(a.rays, b.rays, way),
)
