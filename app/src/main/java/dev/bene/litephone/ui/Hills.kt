package dev.bene.litephone.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.bene.litephone.App
import dev.bene.litephone.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Divides the screen for these [apps]. A [note] is something to say below a name. */
@Composable
fun Valley(apps: List<App>, note: (App) -> String? = { null }, content: @Composable BoxScope.(Valley) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val bars = WindowInsets.safeDrawing.asPaddingValues()
        val (top, bottom) = bars.calculateTopPadding() to bars.calculateBottomPadding().coerceAtLeast(16.dp)
        val notes = apps.map(note)
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val valley = remember(apps, notes, measurer, density, maxWidth, maxHeight, top, bottom) {
            fun wide(text: String, style: TextStyle) =
                (measurer.measure(text, style, softWrap = false, maxLines = 1).size.width + 2) / with(density) { style.fontSize.toPx() }
            Valley(
                maxWidth.value, maxHeight.value, top.value, bottom.value,
                apps.map { wide(it.name, Type.name) }, notes.map { text -> text?.let { wide(it, Type.note) } },
                // As far as there is room for the size of text that was chosen in Android
                density.fontScale.coerceIn(.85f, 1.25f),
            )
        }
        content(valley)
    }

/** What is written large in the sky. Where the sun is behind it, it is cut out of the sun. */
@Composable
fun BoxScope.InSky(valley: Valley, content: @Composable () -> Unit) = Box(
    Modifier.align(Alignment.TopCenter).offset(y = valley.top.dp).fillMaxWidth().height(valley.sky.dp)
        .fading().cutOut().padding(20.dp, 8.dp, 20.dp, 20.dp),
    BiasAlignment(0f, .24f),
) { content() }

/** What stands on the ground. It is read out after all the hills. */
@Composable
fun BoxScope.OnGround(valley: Valley, content: @Composable () -> Unit) = Box(
    Modifier
        .align(Alignment.BottomCenter)
        .padding(16.dp, 0.dp, 16.dp, (valley.bottom + 4).dp)
        .semantics {
            isTraversalGroup = true
            traversalIndex = 100f
        }
        .fading(),
) { content() }

/**
 * The hills with their names, each of them a button. The one that is touched comes to the front and floods the screen,
 * and then [onOpen] has to open its app. If it cannot, it returns false.
 */
@Composable
fun BoxScope.Hills(
    valley: Valley, apps: List<App>, onOpen: (App) -> Boolean,
    hasNews: (App) -> Boolean = { false }, note: (App) -> String? = { null },
) {
    val scene = LocalScene.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val land = valley.under(LocalHeavens.current)
    var touched by remember { mutableStateOf<Int?>(null) }
    var opened by remember { mutableStateOf<Int?>(null) }
    var opening by remember { mutableStateOf<Job?>(null) }

    val open by rememberUpdatedState { app: Int ->
        if (opened == null) {
            opened = app
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            opening = scope.launch {
                scene.show(land.flooded(Land.RIDGES + app, valley.height), tween(210), withWords = false)
                // The valley comes back when the person does. Or in a while, in case nothing opened after all.
                if (onOpen(apps[app])) delay(3_000)
                opened = null
            }
        }
    }
    LifecycleResumeEffect(Unit) {
        opening?.cancel()
        opened = null
        onPauseOrDispose { }
    }
    val held = touched
    if (opened == null) {
        if (held == null) Behind(land)
        else Behind(land.with(Land.RIDGES + held) { copy(high = high + 8) }, spring(.6f, 900f))
    }

    apps.forEachIndexed { i, app ->
        val (isRight, size) = (i % 2 == 1) to valley.sizes[i].dp
        val interaction = remember { MutableInteractionSource() }
        val isFocused by interaction.collectIsFocusedAsState()
        LaunchedEffect(isFocused) { if (isFocused) touched = i else if (touched == i) touched = null }
        val news = stringResource(R.string.something_new)
        Box(
            Modifier
                .align(if (isRight) AbsoluteAlignment.TopRight else AbsoluteAlignment.TopLeft)
                .offset(y = (valley.height - valley.hill(i).high).dp)
                .height((2 * valley.middle).dp)
                .clickable(interaction, indication = null, role = Role.Button) { open(i) }
                .semantics {
                    traversalIndex = i.toFloat()
                    if (hasNews(app)) stateDescription = news
                }
                .padding(horizontal = Valley.MARGIN.dp)
                .fading(),
            if (isRight) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(size * .35f),
                horizontalAlignment = if (isRight) AbsoluteAlignment.Right else AbsoluteAlignment.Left,
            ) {
                Name(app.name, size, hasNews(app), isRight, Modifier.widthIn(max = valley.longest.dp - size * Valley.DOT))
                note(app)?.let { Label(it, Type.note, size * Valley.NOTE, isRight, Modifier.widthIn(max = valley.longest.dp)) }
            }
        }
    }
    // Not only the name can be touched, but all that one sees of its hill. Whoever slides off it does not mean it.
    Box(
        Modifier.matchParentSize().pointerInput(valley) {
            awaitEachGesture {
                val down = awaitFirstDown()
                touched = valley.appAt(down.position.x / density, down.position.y / density)
                do {
                    val finger = awaitPointerEvent().changes.find { it.id == down.id }
                    if (finger == null || finger.isConsumed || valley.appAt(finger.position.x / density, finger.position.y / density) != touched) {
                        touched = null
                    }
                } while (touched != null && finger?.pressed == true)
                touched?.let(open)
                touched = null
            }
        }
    )
}

/** A dot says that there is news. It is always on the side of the valley. */
@Composable
private fun Name(name: String, size: Dp, hasNews: Boolean, isRight: Boolean, modifier: Modifier) = Box {
    val dot by animateFloatAsState(if (hasNews) 1f else 0f, spring(.55f, 400f))
    Label(name, Type.name, size, isRight, modifier)
    // At the middle of the small letters, where even WhatsApp has room for it
    Box(
        Modifier.align(if (isRight) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight)
            .absoluteOffset(x = size * if (isRight) -.53f else .53f, y = size * .3f).size(size * .3f)
            .graphicsLayer { scaleX = dot; scaleY = dot }
            .background(LocalInk.current, CircleShape)
    )
}

@Composable
private fun Label(text: String, style: TextStyle, size: Dp, isRight: Boolean, modifier: Modifier) = Words(
    text, style.copy(fontSize = with(LocalDensity.current) { size.toSp() }, textAlign = if (isRight) TextAlign.Right else TextAlign.Left),
    modifier.justCapitals(size, isWide = false), maxLines = 1,
)
