package dev.bene.litephone.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.bene.litephone.App
import dev.bene.litephone.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * How the home screen is divided: the sky, then a band of light for each app, and below the last name, inside
 * the sun, a foot for the switches. [top] and [bottom] is what Android needs for its bars.
 */
data class Bands(val apps: List<App>, val width: Dp, val height: Dp, val top: Dp, val bottom: Dp) {
    val band: Dp
    val sunrise: Sunrise

    /** Where the sky ends. With fewer than five apps, the rings left over lie close around the others. */
    val horizon: Dp

    init {
        val foot = height - bottom - FOOT
        val room = foot - top
        // Where eight bands of a good size leave no room for the clock, they get smaller.
        val least = minOf(48.dp, (room - 96.dp) / apps.size).coerceAtLeast(24.dp)
        band = minOf(height * .0965f, (room - LEAST_SKY) / apps.size).coerceIn(least, 108.dp)
        val edges = List(maxOf(Light.RINGS, apps.size)) { ring ->
            foot - band * minOf(ring + 1, apps.size) - 14.dp * (ring + 1 - apps.size).coerceAtLeast(0)
        }
        horizon = edges.last().coerceAtLeast(top)
        sunrise = Sunrise(below = (-10).dp, rings = edges.map { height - 10.dp - it })
    }

    /** The first app has the outermost ring, and the last one the sun. */
    fun ringOf(app: App) = apps.lastIndex - apps.indexOf(app)

    /**
     * The size of each name, if they are so many times as [wide] as they are large. All have the same, for which the
     * longest may shrink the others a little. If it takes more than that to fit into its ring, it shrinks alone, and
     * in the end it is cut off.
     */
    fun nameSizes(largest: Dp, wide: List<Float>): List<Dp> {
        val fitting = apps.zip(wide) { app, times ->
            // The upper corners of the name, and the dot behind it, a little further down
            min(widthOf(app, .34f) / times, widthOf(app, .46f) / (times + 1.06f))
        }
        val common = (fitting.minOrNull() ?: largest).coerceIn(largest * .75f, largest)
        return fitting.map { it.coerceIn(largest * .6f, common) }
    }

    /** Where a name that is too long is cut off: before its upper corners touch the edge of the ring. */
    fun longest(app: App) = widthOf(app, .4f) * .96f

    /** How wide the band of an app is at this [depth], as the disc is round. */
    fun widthOf(app: App, depth: Float) = min(chord(sunrise.rings[ringOf(app)], band * depth), width - 24.dp)

    /** How wide the sun is where the buttons in its foot are widest, with a margin. */
    val footWidth get() = min(chord(sunrise.rings.first(), band + FOOT - 42.dp) - 16.dp, width - 24.dp)

    companion object {
        val FOOT = 88.dp
        private val LEAST_SKY = 150.dp
    }
}

@Composable
fun Bands(apps: List<App>, content: @Composable (Bands) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    content(Bands(apps, maxWidth, maxHeight, bars.calculateTopPadding(), bars.calculateBottomPadding().coerceAtLeast(16.dp)))
}

/** What stands inside the sun, below the last name. */
@Composable
fun Foot(bands: Bands, content: @Composable () -> Unit) = CompositionLocalProvider(LocalInk provides LocalLight.current.ink()) {
    Box(Modifier.fillMaxSize().padding(bottom = bands.bottom + 16.dp).fading(), Alignment.BottomCenter) {
        Box(Modifier.widthIn(max = bands.footWidth)) { content() }
    }
}

/**
 * The rings with their names. Each is a whole disc and a button; those further inside lie on top of it. The one
 * that is touched floods the screen, and then [onOpen] has to open its app. If it cannot, it returns false.
 */
@Composable
fun Rings(
    bands: Bands,
    onOpen: (App) -> Boolean,
    hasNews: (App) -> Boolean = { false },
    note: (App) -> String? = { null },
) {
    val scene = LocalScene.current
    val light = LocalLight.current.among(bands.apps.size)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // As far as there is room for the size of text that was chosen in Android. With notes, there is less.
    val textScale = LocalDensity.current.fontScale.coerceIn(.85f, 1.25f)
    val hasNotes = bands.apps.any { note(it) != null }
    val nameSizes = bands.nameSizes(bands.band * if (hasNotes) .35f else .41f * textScale, widths(bands.apps))
    var touched by remember { mutableStateOf<App?>(null) }
    var opened by remember { mutableStateOf<App?>(null) }

    var opening by remember { mutableStateOf<Job?>(null) }
    fun open(app: App) {
        if (opened != null) return
        opened = app
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        opening = scope.launch {
            scene.show(bands.sunrise.flooded(bands.ringOf(app), bands.width, bands.height), tween(210), withWords = false)
            // The light goes back when the person does. Or in a while, in case nothing opened after all.
            if (onOpen(app)) delay(3_000)
            opened = null
        }
    }

    LifecycleResumeEffect(Unit) {
        opening?.cancel()
        opened = null
        onPauseOrDispose { }
    }
    val held = touched
    if (opened == null) {
        if (held == null) SunAt(bands.sunrise) else SunAt(bands.sunrise.touched(bands.ringOf(held)), spring(.6f, 900f))
    }

    bands.apps.zip(nameSizes) { app, nameSize ->
        val interaction = remember { MutableInteractionSource() }
        val isPressed by interaction.collectIsPressedAsState()
        val isFocused by interaction.collectIsFocusedAsState()
        LaunchedEffect(isPressed, isFocused) {
            if (isPressed || isFocused) touched = app else if (touched == app) touched = null
        }
        val news = stringResource(R.string.something_new)
        val radius = bands.sunrise.rings[bands.ringOf(app)]
        Box(
            Modifier
                .disc(radius, bands.width / 2, bands.height + bands.sunrise.below)
                .clip(CircleShape)
                .clickable(interaction, indication = null, role = Role.Button) { open(app) }
                .semantics { if (hasNews(app)) stateDescription = news },
            contentAlignment = Alignment.TopCenter,
        ) {
            val ink by animateColorAsState(light.ink(bands.ringOf(app)), tween(1_000))
            Column(
                Modifier.height(bands.band).fading(),
                Arrangement.spacedBy(bands.band * .15f, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Name(app.name, nameSize, ink, hasNews(app), Modifier.widthIn(max = bands.longest(app)))
                note(app)?.let { Note(it, bands.band * .19f * textScale, ink, Modifier.widthIn(max = bands.widthOf(app, .7f) - 24.dp)) }
            }
        }
    }
}

/** How many times as wide as its size each name is. */
@Composable
private fun widths(apps: List<App>): List<Float> {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(apps, measurer, density) {
        val size = with(density) { Type.name.fontSize.toPx() }
        apps.map { measurer.measure(it.name, Type.name, softWrap = false, maxLines = 1).size.width / size }
    }
}

@Composable
private fun Name(name: String, size: Dp, color: Color, hasNews: Boolean, modifier: Modifier) = Box {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    val dot by animateFloatAsState(if (hasNews) 1f else 0f, spring(.55f, 400f))
    Words(name, Type.name.copy(fontSize = fontSize), modifier.justCapitals(size, isWide = false).roomy(), color, maxLines = 1)
    // At the middle of the small letters, where even WhatsApp has room for it
    Box(
        Modifier.align(Alignment.TopEnd).offset(x = size * .53f, y = size * .3f).size(size * .3f)
            .graphicsLayer { scaleX = dot; scaleY = dot }
            .background(color, CircleShape)
    )
}

/** Makes a line of text a little wider than it is. Android would cut off Arabic and Hindi that only just fits. */
private fun Modifier.roomy() = layout { measurable, constraints ->
    val width = measurable.maxIntrinsicWidth(Constraints.Infinity) + 1.dp.roundToPx()
    val text = measurable.measure(constraints.copy(minWidth = width.coerceAtMost(constraints.maxWidth)))
    layout(text.width, text.height) { text.place(0, 0) }
}

@Composable
private fun Note(note: String, size: Dp, color: Color, modifier: Modifier) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    Words(note, Type.note.copy(fontSize = fontSize), modifier.justCapitals(size, isWide = false), color, maxLines = 1, smallest = 8.sp)
}

/** How wide a disc is, this [depth] below its top. */
private fun chord(radius: Dp, depth: Dp) = (2 * sqrt((2 * radius.value - depth.value) * depth.value)).dp

/** A disc of this [radius] around a point, however far it reaches beyond the screen. */
fun Modifier.disc(radius: Dp, centerX: Dp, centerY: Dp) = layout { measurable, _ ->
    val size = (radius * 2).roundToPx()
    val disc = measurable.measure(Constraints.fixed(size, size))
    layout(0, 0) { disc.place((centerX - radius).roundToPx(), (centerY - radius).roundToPx()) }
}
