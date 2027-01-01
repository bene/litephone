package dev.bene.litephone.ui

import dev.bene.litephone.Heavens
import kotlin.math.pow
import kotlin.math.sin

/**
 * How the home screen is divided: the sky, then a valley where every app has a hill, and in front the ground with the
 * switches. All in dp.
 *
 * The hills come in from the left and from the right in turn, each by one [step] lower. So there are two steps for every
 * name, and even sixteen are easy to read and to hit. A hill is as broad as its name needs it to be.
 */
class Valley(
    val width: Float, val height: Float, val top: Float, val bottom: Float,
    /** How many times as wide as its size each name is, and likewise the note below it, if there is one. */
    private val names: List<Float>, private val notes: List<Float?> = List(names.size) { null },
    textScale: Float = 1f,
) {
    val step: Float

    /** How large the names are. All are alike, unless one is so long that it has to be smaller than the others. */
    val sizes: List<Float>

    /** How far below its crest a hill carries its name, and where that has to end. */
    val middle: Float
    val longest: Float

    private val hills: List<Hill>
    private val ridges: List<Hill>
    private val ground = Hill(.34f * width, bottom + (height * .096f).coerceIn(73f, 84f), fall = 18f, reach = .5f * width)
    private val skyline: Float

    /** How much there is of the sky, below what Android needs for its bar. */
    val sky: Float

    init {
        // Everything follows from the step. A name is .3 steps and 14 dp large and stands .72 steps and 14 dp below the
        // crest. So this is what the last one needs, for so many steps and dp:
        val (steps, more) = .72f + .62f * .3f * textScale to 14 + .62f * 14 * textScale + 9
        fun fitting(sky: Float) = (height - top - ground.high - sky - more) / (names.size.coerceAtLeast(1) - 1 + steps)
        // Most of all there should be a wide sky. But with many apps, the names need the room more.
        step = maxOf(fitting((height * .28f).coerceIn(132f, 250f)), minOf(30f, fitting(132f))).coerceIn(12f, 78f)
        middle = minOf(.72f * step + 14, 1.35f * step)
        val room = if (names.size > 2) (2 * step - middle - 2) / .58f else Float.MAX_VALUE
        val largest = minOf((.3f * step + 14) * textScale, room).coerceAtLeast(9f) * if (notes.any { it != null }) .85f else 1f

        // Where a label ends, its own hill must not have gone down too far yet, and the next one must have.
        val (fall, reach) = 1.3f * step + 76 to (.34f + .0012f * step) * width
        fun half(note: Float?) = largest * (if (note == null) .42f else .74f) + 5
        fun above(note: Float?) = Hill.distance(middle - half(note), fall, reach)
        fun below(note: Float?) = Hill.distance(middle + half(note) - step, fall, reach)
        longest = (width + (notes.minOfOrNull { above(it) - below(it) } ?: 0f)) / 2 - MARGIN
        val wide = names.zip(notes) { name, note -> maxOf(name + DOT, NOTE * (note ?: 0f)) }
        // How large each name could be at most. The others do not have to follow a very long one.
        val limits = wide.map { longest / it }
        val common = (limits.filter { it >= .75f * largest } + largest).min()
        sizes = limits.map { it.coerceIn(.6f * largest, common) }

        val last = ground.high + steps * step + more
        hills = names.indices.map { i ->
            val needed = MARGIN + minOf(wide[i] * sizes[i], longest) - above(notes[i])
            Hill(
                crest = needed.coerceAtLeast((.13f + .06f * sin(2.4f * i)) * width), high = last + step * (names.lastIndex - i), fall, reach,
                Light.depth(i, names.size.toFloat()), mist = .19f, misty = (2.5f * step).coerceIn(70f, 190f),
                back = minOf(.15f * reach, .8f * (middle - half(notes[i]))),
            )
        }
        val horizon = hills.firstOrNull()?.high ?: last
        val rise = 26 * (step / 44).coerceIn(.7f, 1.15f)
        ridges = listOf(
            Hill(.3f * width, horizon + rise, fall = 46f, reach = .36f * width, depth = .1f, mist = .05f, misty = 60f),
            Hill(.2f * width, horizon + .42f * rise, fall = 64f, reach = .44f * width, depth = .23f, mist = .08f, misty = 80f),
        )
        skyline = horizon + rise
        sky = (height - top - skyline).coerceAtLeast(60f)
    }

    /** A hill that carries a name. They come in from the left, 0, and the right, 1, in turn. */
    fun hill(app: Int) = hills[app]

    /** Which app is at a place on the screen, as one sees it: the nearest hill that is high enough there. */
    fun appAt(x: Float, y: Float): Int? {
        fun Hill.isAt(i: Int) = height - y <= at(if (i % 2 == 0) x else width - x)
        return if (ground.isAt(0)) null else hills.indices.lastOrNull { hills[it].isAt(it) }
    }

    /** What is to be seen, with the sun in its real place, or at night the moon: in the south at noon, or from the south of the earth in the north. */
    fun under(heavens: Heavens): Land {
        val isDay = heavens.sun.altitude > NIGHT
        val (altitude, azimuth) = if (isDay) heavens.sun else heavens.moon
        val east = sin(Math.toRadians(azimuth.toDouble())).toFloat() * if (heavens.isNorthern) 1 else -1
        val up = if (altitude > 0) (.8f * (altitude / 60).pow(.65f)).coerceAtMost(.9f) else .14f * altitude
        val radius = minOf(.19f * width, .38f * sky, 120f)
        val sun = Disc(width * (.5f - .3f * east), skyline - .2f * radius + up * sky, radius)
        // The moon comes out as the last light goes.
        val moon = sun.copy(
            age = heavens.moonAge.let { if (heavens.isNorthern) it else 1 - it }, shine = ((NIGHT - heavens.sun.altitude) / 3).coerceIn(0f, 1f),
        )
        return Land.of(ridges, hills, ground, skyline, haze = 32 * (sky / 250).coerceIn(.4f, 1.2f), if (isDay) sun else moon)
    }

    companion object {
        /** Left and right of everything that is written. */
        const val MARGIN = 28f

        /** How large a note is, and how much room the dot for news needs next to a name, as a part of the name's size. */
        const val NOTE = .5f
        const val DOT = .83f

        /** When the sun is so far below the horizon that one sees the moon instead. */
        private const val NIGHT = -6f
    }
}
