package dev.bene.zenphone.ui

import android.graphics.BlendMode
import android.graphics.ComposeShader
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode as Blending
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.bene.zenphone.Position
import kotlin.random.Random
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

val LocalScene = staticCompositionLocalOf<Scene> { error("There is no sky here") }

/** Whether a page is on its way out. */
private val LocalIsLeaving = compositionLocalOf { false }

/** Fades from one page to the next. */
@Composable
fun <T> Pages(page: T, content: @Composable (T) -> Unit) = Crossfade(page) { shown ->
    CompositionLocalProvider(LocalIsLeaving provides (shown != page)) { content(shown) }
}

/** Lets the land take the shape that a page wants. A page that is on its way out has no say in that any more. */
@Composable
fun Behind(land: Land, motion: AnimationSpec<Float> = Scene.Calm) {
    val scene = LocalScene.current
    val isLeaving = LocalIsLeaving.current
    LaunchedEffect(land, isLeaving) { if (!isLeaving) scene.show(land, motion) }
}

/** What is behind every screen: the sky with the sun or the moon, and the land. */
@Stable
class Scene {
    /** From 0, the light that is outside right now, to 1, when the sun is gone and it is night. */
    val night = Animatable(1f)

    /** Whether this night comes at the end of a day, and not before one. */
    var isEvening by mutableStateOf(false)

    /** While the phone is busy, light goes out from the sun in waves. */
    var isBusy by mutableStateOf(false)

    /** So many minutes from now is the light that one sees. */
    var ahead by mutableFloatStateOf(0f)

    /** So many steps a [Timer] is wound up. */
    val wound = Animatable(0f)

    /** During a focus, the part of the sun's way up that is still to come. */
    var below by mutableFloatStateOf(0f)

    /** On the [way] from one land to another, or from none at all. */
    private class Move(val from: Land?, val to: Land, val way: Animatable<Float, *>)

    private var move by mutableStateOf<Move?>(null)
    private val words = Animatable(0f)

    /** What there is at this moment of a movement. The first time, the land comes up out of the dark, from far to near. */
    private val land: Land? get() = move?.run {
        if (from != null) lerp(from, to, way.value) else {
            fun below(part: Float) = 100 * (1 - SlowingDown.transform((1.5f * way.value - .5f * part).coerceIn(0f, 1f)))
            to.copy(
                hills = to.hills.mapIndexed { i, hill -> hill.copy(high = hill.high - below(i.toFloat() / to.hills.lastIndex)) },
                skyline = to.skyline - below(0f),
            )
        }
    }
    private val darkness: Float get() = move?.run { if (from == null) 1 - 4 * way.value else 0f }?.coerceAtLeast(0f) ?: 1f

    /** The sun, as far as the night has pulled it down. In the end it is behind the hills. */
    val sun: Disc? get() = land?.run { sun.copy(high = sun.high - maxOf(night.value, below) * (sun.top - skyline + 60).coerceAtLeast(0f)) }

    /** The colour to write in where the sun is, while that part of the sky is drawn. */
    var inSun: Color? = null

    /**
     * How clearly to show what is written on top. It is gone at night, and while one hill floods the screen. But never
     * quite, as screen readers get the order wrong of what was invisible at first.
     */
    val clarity: Float get() = ((1 - 1.5f * night.value) * words.value).coerceAtLeast(.002f)

    suspend fun show(next: Land, motion: AnimationSpec<Float>, withWords: Boolean = true) {
        val before = move
        val isRising = before == null || withWords && before.from == null && before.way.value < 1f
        val way = if (before != null && isRising) before.way else Animatable(0f)
        move = Move(from = if (isRising) null else land, to = next, way)
        coroutineScope {
            launch {
                val appearing = if (isRising) tween<Float>(450, delayMillis = 500) else tween(350)
                words.animateTo(if (withWords) 1f else 0f, if (withWords) appearing else tween(110))
            }
            way.animateTo(1f, if (isRising) tween(((1 - way.value) * 1_300).toInt(), easing = LinearEasing) else motion)
        }
    }

    /** Draws it all at once, in the light of the [outside]. The land stands on [edge], and a [wave] is on its way from 0 to 1. */
    fun DrawScope.draw(outside: Position, edge: Float, wave: Float?) {
        if (size.isEmpty()) return
        // The light of this moment, or on the way to night that of the hours in between
        val altitude = outside.altitude.let { if (night.value == 0f) it else lerp(it.coerceIn(-18f, 16f), -18f, night.value) }
        val light = Light.at(altitude, evening = lerp(Light.evening(outside.azimuth), if (isEvening) 1f else 0f, night.value))
        val (land, sun) = (land ?: return drawRect(light.top)) to (sun ?: return)

        fun y(high: Float) = edge - high * density
        val horizon = y(land.skyline)
        val center = Offset(sun.x * density, y(sun.high))
        val radius = sun.radius * density

        // There is a haze at the horizon, and it begins where the hills go down. The sky above is deep enough to write on.
        val start = y(land.skyline - HAZE * land.haze)
        fun up(hazes: Float) = ((hazes + HAZE) * land.haze * density / start).coerceIn(0f, 1f)
        val top = lerp(light.sky, light.top, (horizon / density / 220 - .4f).coerceIn(.35f, 1f))
        drawRect(
            Brush.verticalGradient(
                0f to light.horizon, up(0f) to lerp(light.horizon, light.low, .4f), up(.45f) to lerp(light.horizon, light.low, .74f),
                up(1f) to light.low, up(2.3f) to lerp(light.low, light.sky, .62f), up(3.9f) to light.sky, 1f to top,
                startY = start, endY = 0f,
            )
        )
        val starlight = ((-6 - altitude) / 6).coerceIn(0f, 1f)
        if (starlight > 0) for (star in stars) {
            drawCircle(light.ink, star.radius * density, Offset(star.x * size.width, star.y * horizon), starlight * star.brightness)
        }

        // The sun lights up the sky around it. Once it is down, less and less.
        val shine = sun.shine * ((sun.high + 2 * sun.radius - land.skyline) / sun.radius / 2).coerceIn(0f, 1f)
        val far = radius + .66f * size.width
        fun lit(part: Float, strength: Float) = lerp(radius, far, part) / far to light.glow.copy(alpha = strength * shine)
        val halo = if (altitude > 0) lerp(.55f, .25f, (altitude / 8).coerceAtMost(1f)) else if (altitude > -8) .55f else .4f
        drawRect(
            Brush.radialGradient(
                lit(0f, halo), lit(.1f, .66f * halo), lit(.25f, .34f * halo), lit(.5f, .1f * halo), lit(1f, 0f),
                center = center, radius = far,
            ),
            blendMode = Blending.Screen,
        )
        if (wave != null) for (i in 0..1) {
            val way = (wave + i / 2f) % 1
            drawCircle(light.glow, radius + way * 240.dp.toPx(), center, alpha = .4f * (1 - way))
        }
        if (sun.age != .5f) drawCircle(lerp(light.sky, light.glow, .16f), radius, center, sun.shine) // The dark side of the moon
        val upper = center.y - radius
        drawPath(
            with(sun) { face(edge) },
            Brush.verticalGradient(listOf(light.sun, light.sunBelow), startY = upper, endY = upper + minOf(2 * radius, 180.dp.toPx())),
            alpha = sun.shine,
        )
        if (land.rays > 0) Timer.rays(wound.value) { turn, long, isSet ->
            val inner = center.y - radius - Timer.GAP.dp.toPx()
            rotate(turn, center) {
                drawLine(
                    if (isSet) light.sun else light.ink, center.copy(y = inner), center.copy(y = inner - long.dp.toPx()),
                    (if (isSet) 3.2f else 2.4f).dp.toPx(), StrokeCap.Round, alpha = (if (isSet) 1f else .34f) * land.rays * clarity,
                )
            }
        }

        // Every hill is lighter further down, where the mist lies in the valley. The sun shines on it, most of all on its edge.
        val source = center.copy(y = minOf(center.y, horizon))
        fun near(reach: Float, color: Color, vararg strengths: Pair<Float, Float>) = RadialGradientShader(
            source, reach * size.width, strengths.map { color.copy(alpha = it.second * shine) }, strengths.map { it.first },
        )
        val strength = if (altitude > -8) lerp(.5f, .25f, (altitude / 10).coerceIn(0f, 1f)) else .35f
        val sunlight = near(1.15f, light.glow, 0f to strength, .25f to strength / 2, .55f to strength / 6, 1f to 0f)
        val rim = ShaderBrush(near(1f, light.sunBelow, 0f to .42f, .4f to .21f, 1f to .03f))
        val feet = land.feet(size.width / density, edge = (edge - size.height) / density)
        land.hills.forEachIndexed { i, hill ->
            if (hill.high < feet[i]) return@forEachIndexed // Nothing to be seen of it
            val outline = with(hill) { outline(isRight = i % 2 == 1, size.width, edge, feet[i]) }
            val colors = List(5) { part -> light.land(hill.depth - hill.mist * part * part / 16) }
            val ground = LinearGradientShader(Offset(0f, y(hill.high)), Offset(0f, y(hill.high - hill.misty)), colors)
            drawPath(outline, rim)
            translate(top = 1.dp.toPx()) { drawPath(outline, ShaderBrush(ComposeShader(ground, sunlight, BlendMode.SOFT_LIGHT))) }
        }
        if (darkness > 0) drawRect(light.top, alpha = darkness)
    }

    /** What is lit of the sun or the moon, for a screen that ends at [edge]. */
    fun DrawScope.face(edge: Float): Path? = sun?.run { face(edge) }

    companion object {
        val Calm = spring<Float>(.82f, 260f)
        private const val HAZE = .8f
        private val SlowingDown = CubicBezierEasing(.16f, 1f, .3f, 1f)
    }
}

private class Star(val x: Float, val y: Float, val radius: Float, val brightness: Float)

/** Always the same ones, and fewer towards the horizon. */
private val stars = Random(11).run {
    List(70) {
        val (height, size) = nextFloat() to nextFloat()
        Star(nextFloat(), height, .5f + .75f * size * size * size, (.2f + .6f * size * size) * (1 - .8f * height))
    }
}

/** For everything that is written on the sky: it comes and goes with the [Scene]. */
@Composable
fun Modifier.fading(): Modifier {
    val scene = LocalScene.current
    return graphicsLayer { alpha = scene.clarity }
}

/** For large writing in the sky. Where the sun is behind it, it is cut out of the sun. */
@Composable
fun Modifier.cutOut(): Modifier {
    val scene = LocalScene.current
    val color = LocalLight.current.inSun
    var place by remember { mutableStateOf(Offset.Zero) }
    var edge by remember { mutableFloatStateOf(0f) }
    return onGloballyPositioned {
        place = it.positionInRoot()
        edge = it.findRootCoordinates().size.height.toFloat()
    }.drawWithContent {
        drawContent()
        val sun = with(scene) { face(edge) } ?: return@drawWithContent
        sun.translate(-place)
        clipPath(sun) {
            scene.inSun = color
            this@drawWithContent.drawContent()
            scene.inSun = null
        }
    }
}
