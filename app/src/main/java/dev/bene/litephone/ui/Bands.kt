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
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.bene.litephone.Essential
import dev.bene.litephone.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * How the home screen is divided: the sky, then a band of light for each app, and below the last name, inside
 * the sun, a foot for the switches. [top] and [bottom] is what Android needs for its bars.
 */
data class Bands(val apps: List<Essential>, val width: Dp, val height: Dp, val top: Dp, val bottom: Dp) {
    val band = minOf(height * .0965f, (height - top - bottom - FOOT - LEAST_SKY) / apps.size).coerceIn(48.dp, 108.dp)
    val sunrise: Sunrise

    /** Where the sky ends. With fewer than five apps, the rings left over lie close around the others. */
    val horizon: Dp

    init {
        val first = height - bottom - FOOT - band * apps.size
        val edges = List(5) { ring -> (ring - (5 - apps.size)).let { first + if (it < 0) 14.dp * it else band * it } }
        horizon = edges.first()
        sunrise = Sunrise(below = (-10).dp, rings = edges.map { height - 10.dp - it })
    }

    fun ringOf(app: Essential) = apps.indexOf(app) + 5 - apps.size

    /** The size of the names, all the same and small enough for the longest to fit into the sun. With notes, there is less room. */
    fun nameSize(textScale: Float, withNotes: Boolean) =
        if (withNotes) band * .35f else min(band * .41f * textScale, chord(sunrise.rings.last(), band * .34f) / 5.1f)

    companion object {
        val FOOT = 88.dp
        private val LEAST_SKY = 150.dp
    }
}

@Composable
fun Bands(apps: List<Essential>, content: @Composable (Bands) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    content(Bands(apps, maxWidth, maxHeight, bars.calculateTopPadding(), bars.calculateBottomPadding().coerceAtLeast(16.dp)))
}

/** What stands inside the sun, below the last name. */
@Composable
fun Foot(bands: Bands, content: @Composable () -> Unit) = CompositionLocalProvider(LocalInk provides LocalLight.current.ink()) {
    Box(Modifier.fillMaxSize().padding(bottom = bands.bottom + 16.dp).fading(), Alignment.BottomCenter) { content() }
}

/**
 * The rings with their names. Each is a whole disc and a button; those further inside lie on top of it. The one
 * that is touched floods the screen, and then [onOpen] has to open its app. If it cannot, it returns false.
 */
@Composable
fun Rings(
    bands: Bands,
    onOpen: (Essential) -> Boolean,
    hasNews: (Essential) -> Boolean = { false },
    note: (Essential) -> String? = { null },
) {
    val scene = LocalScene.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // As far as there is room for the size of text that was chosen in Android
    val textScale = LocalDensity.current.fontScale.coerceIn(.85f, 1.25f)
    val nameSize = bands.nameSize(textScale, withNotes = bands.apps.any { note(it) != null })
    var touched by remember { mutableStateOf<Essential?>(null) }
    var opened by remember { mutableStateOf<Essential?>(null) }

    var opening by remember { mutableStateOf<Job?>(null) }
    fun open(app: Essential) {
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

    bands.apps.forEach { app ->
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
            val ink by animateColorAsState(LocalLight.current.ink(bands.ringOf(app)), tween(1_000))
            Column(
                Modifier.height(bands.band).fading(),
                Arrangement.spacedBy(bands.band * .15f, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Name(stringResource(app.label), nameSize, ink, hasNews(app))
                // The disc is round, and would cut off what is wider.
                val width = min(bands.width, chord(radius, bands.band * .7f)) - 24.dp
                note(app)?.let { Note(it, bands.band * .19f * textScale, ink, Modifier.widthIn(max = width)) }
            }
        }
    }
}

@Composable
private fun Name(name: String, size: Dp, color: Color, hasNews: Boolean) = Box {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    val dot by animateFloatAsState(if (hasNews) 1f else 0f, spring(.55f, 400f))
    Words(name, Type.name.copy(fontSize = fontSize), Modifier.justCapitals(size), color, maxLines = 1)
    // At the middle of the small letters, where even WhatsApp has room for it
    Box(
        Modifier.align(Alignment.TopEnd).offset(x = size * .53f, y = size * .3f).size(size * .3f)
            .graphicsLayer { scaleX = dot; scaleY = dot }
            .background(color, CircleShape)
    )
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
