package dev.bene.litephone.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.bene.litephone.Apps
import dev.bene.litephone.Sun
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.hypot

/** Where the sun stands: its centre [below] the edge it rises from, and how far its [rings] reach, from the sun itself outwards. */
@Immutable
data class Sunrise(val below: Dp, val rings: List<Dp>) {
    /** With one ring a little larger, like something soft that is touched. */
    fun touched(ring: Int) = copy(rings = rings.mapIndexed { i, radius -> if (i == ring) radius + 9.dp else radius })

    /** With one ring over the whole screen, and those inside it gone. */
    fun flooded(ring: Int, width: Dp, height: Dp) =
        copy(rings = rings.indices.map { if (it >= ring) hypot(width.value, height.value + below.value).dp + 20.dp else 0.dp })
}

val LocalScene = staticCompositionLocalOf<Scene> { error("There is no sky here") }

/** Whether a page is on its way out. */
private val LocalIsLeaving = compositionLocalOf { false }

/** Fades from one page to the next. */
@Composable
fun <T> Pages(page: T, content: @Composable (T) -> Unit) = Crossfade(page) { shown ->
    CompositionLocalProvider(LocalIsLeaving provides (shown != page)) { content(shown) }
}

/** Lets the sun go to where a page wants it. A page that is on its way out has no say in that any more. */
@Composable
fun SunAt(sunrise: Sunrise, motion: AnimationSpec<Float> = Scene.Calm) {
    val scene = LocalScene.current
    val isLeaving = LocalIsLeaving.current
    LaunchedEffect(sunrise, isLeaving) { if (!isLeaving) scene.show(sunrise, motion) }
}

/** What is behind every screen: the sky, and the sun in its rings. */
@Stable
class Scene {
    /** From 0, the light that is outside right now, to 1, when the sun is gone and it is night. */
    val night = Animatable(1f)

    /** Whether this night comes at the end of a day, and not before one. */
    var isEvening by mutableStateOf(false)

    /** While the phone is busy, light goes out from the sun in waves. */
    var isBusy by mutableStateOf(false)

    private val below = Animatable(0f)
    private val words = Animatable(0f)

    /** From the sun outwards. Those that are not needed lie under the outermost one, ready to come out. */
    private val rings = List(Apps.MOST) { Animatable(0f) }

    /** Among how many rings the colours are spread. */
    private val colors = Animatable(0f)

    /** How far the night has pulled the sun down. At 1 the last ring is below the edge. */
    val fall: Dp get() = ((rings.last().value - below.value + 12) * night.value).dp

    /** How clearly to show what is written on top. It is gone at night, and while one ring floods the screen. */
    val clarity: Float get() = (1 - 1.5f * night.value).coerceAtLeast(0f) * words.value

    suspend fun show(sunrise: Sunrise, motion: AnimationSpec<Float>, withWords: Boolean = true) {
        // The first time, the rings come out of the sun one after the other, and then the words.
        val isRising = rings.all { it.value == 0f }
        val spread = sunrise.rings.size.toFloat()
        if (isRising) {
            below.snapTo(sunrise.below.value)
            colors.snapTo(spread)
        }
        coroutineScope {
            launch {
                val appearing = if (isRising) tween<Float>(500, delayMillis = 650) else tween(350)
                words.animateTo(if (withWords) 1f else 0f, if (withWords) appearing else tween(110))
            }
            launch { below.animateTo(sunrise.below.value, motion) }
            launch { colors.animateTo(spread, motion) }
            rings.forEachIndexed { i, ring ->
                val place = minOf(i, sunrise.rings.lastIndex)
                val rising = tween<Float>(1_000, delayMillis = 150 + 70 * place, easing = SlowingDown)
                launch { ring.animateTo(sunrise.rings[place].value, if (isRising) rising else motion) }
            }
        }
    }

    /** The light of this moment, or on the way to night that of the hours in between. */
    private fun light(sun: Sun) = Light.at(
        altitude = if (night.value == 0f) sun.altitude else lerp(sun.altitude.coerceIn(-18f, 16f), -18f, night.value),
        evening = lerp(Light.evening(sun.azimuth), if (isEvening) 1f else 0f, night.value),
    )

    /** Draws it all. The sun rises from [edge], and a [wave] is on its way from 0 to 1. */
    fun DrawScope.draw(sun: Sun, edge: Float, wave: Float?) {
        val light = light(sun).among(colors.value)
        val center = Offset(size.width / 2, edge + (below.value.dp + fall).toPx())
        val radii = rings.map { it.value.coerceAtLeast(0f).dp.toPx() }

        // The sky glows where the light begins.
        val outer = radii.last()
        val first = light.ring(rings.lastIndex)
        val reach = maxOf(center.y, outer + 171.dp.toPx())
        fun glow(strength: Float, away: Dp) = (outer + away.toPx()) / reach to lerp(light.horizon, first, strength)
        drawRect(
            Brush.radialGradient(
                glow(.45f, 0.dp), glow(.18f, 34.dp), glow(.06f, 90.dp), glow(0f, 170.dp), 1f to light.top,
                center = center, radius = reach,
            )
        )

        if (wave != null) for (i in 0..1) {
            val way = (wave + i / 2f) % 1
            drawCircle(first, outer + way * 240.dp.toPx(), center, alpha = .4f * (1 - way))
        }

        // The more rings there are, the closer their colours. Less light between them keeps the edges clear.
        val shine = (Light.RINGS - 1) / (colors.value - 1).coerceAtLeast(Light.RINGS - 1f)
        for (i in rings.indices.reversed()) {
            val radius = radii[i]
            val next = if (i == 0) 0f else radii[i - 1]
            if (radius < 1 || radius - next < .1f) continue // Gone, or under the next one
            val inside = next / radius
            fun lit(strength: Float, way: Float) = lerp(inside, 1f, way) to light.lit(i, strength * shine)
            val brush = Brush.radialGradient(
                lit(.55f, 0f), lit(.25f, .3f), lit(.05f, .65f), lit(0f, 1f), center = center, radius = radius,
            )
            // Only as wide as it shows, and a little further so that no gap shines through.
            val width = radius - (next - 2.dp.toPx()).coerceIn(0f, radius)
            drawCircle(brush, radius - width / 2, center, style = Stroke(width))
        }
    }

    companion object {
        val Calm = spring<Float>(.82f, 260f)
        private val SlowingDown = CubicBezierEasing(.16f, 1f, .3f, 1f)
    }
}

/** For everything that is written on the sky: it comes and goes with the [Scene]. */
@Composable
fun Modifier.fading(): Modifier {
    val scene = LocalScene.current
    return graphicsLayer { alpha = scene.clarity }
}
