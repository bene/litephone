package dev.bene.zenphone.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.bene.zenphone.R
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A page of words under the sky. Below, a large sun comes up behind a few [hills]. It is the one big button of the page
 * and carries the name of what it does, the [action]. Without one it only just shows. [risen] says how far up it is, from
 * 0 to 1. A page to type on is [compact], as the keyboard takes half of it, and on a small phone every page is.
 *
 * With [lines], the page goes on as a long list, and leaves more room for it. With [rays], the sun can be turned like a
 * [Timer]. What is [above] them stands there in large letters, and is told how large they may be.
 */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    actionModifier: Modifier = Modifier,
    risen: Float = 1f,
    compact: Boolean = false,
    aside: @Composable () -> Unit = { },
    lines: (LazyListScope.() -> Unit)? = null,
    hills: Int = 3,
    rays: Boolean = false,
    above: @Composable (Dp) -> Unit = { },
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val scene = LocalScene.current
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()

    val isCompact = compact || maxHeight < 800.dp
    val scroll = if (lines == null) rememberScrollState() else rememberLazyListState()
    val keyboard = WindowInsets.ime
    val isTyping by remember { derivedStateOf { keyboard.getBottom(density) > 0 } }
    val bar = if (isTyping) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scale = (maxHeight / 850.dp).coerceIn(.72f, 1.15f) * if (isTyping) .64f else if (lines != null) .76f else 1f
    val width = maxWidth.value
    val around = if (rays) Timer.ROOM else 0f
    val land = sunrise(width, bar.value, scale, hills, if (action == null) .05f else risen).copy(rays = if (rays) 1f else 0f)
    val sun = land.sun
    Behind(if (isPressed || isFocused) land.copy(sun = sun.copy(radius = sun.radius + 9)) else land)

    val words = Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = scene.clarity; compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            // Words fade out before they reach the sun, or the clock above.
            val fade = FADE.toPx()
            val edge = listOf(Color.Black, Color.Transparent)
            drawRect(Brush.verticalGradient(edge, size.height - fade), blendMode = BlendMode.DstIn)
            if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(edge, fade, 0f), blendMode = BlendMode.DstIn)
        }
    val head = @Composable {
        Column(TEXT.padding(top = 12.dp)) {
            val back: @Composable () -> Unit = {
                if (onBack != null) RoundButton(R.drawable.back, stringResource(R.string.back), onBack, size = 48.dp)
            }
            if (!isCompact) back()
            Row(
                Modifier.fillMaxWidth().padding(top = if (isCompact) 8.dp else 32.dp, bottom = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                if (isCompact) back()
                Words(title, Type.title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, smallest = 20.sp)
                aside()
            }
            content()
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .padding(bottom = (land.skyline + (if (action == null) 0f else SUN * scale + around) + if (lines == null) 24 else 12).dp)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        Box(Modifier.weight(1f)) {
            if (scroll is LazyListState) LazyColumn(
                words, scroll, contentPadding = PaddingValues(bottom = FADE), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { head() }
                lines?.invoke(this)
            } else if (scroll is ScrollState) Column(
                words.verticalScroll(scroll).padding(bottom = FADE), horizontalAlignment = Alignment.CenterHorizontally,
            ) { head() }
        }
        Box(Modifier.fading()) { above(minOf(126 * scale, (width - 40) / 2.9f).dp) }
    }

    if (action != null) Box(
        Modifier
            .fillMaxSize()
            .imePadding()
            .wrapContentSize(Alignment.BottomCenter, unbounded = true)
            .offset(y = (2 * sun.radius - sun.top + around).dp)
            .size((2 * (sun.radius + around)).dp)
            .clip(CircleShape)
            .run { if (onAction == null) this else clickable(interaction, indication = null, role = Role.Button, onClick = onAction) }
            .then(actionModifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        // In the middle of what the hills leave of the sun, and as wide as that is
        val middle = .47f * (sun.top - land.at(sun.x, width)).coerceAtLeast(1f)
        Box(
            Modifier.padding(top = around.dp).size((2 * sqrt(.6f * middle * (2 * sun.radius - .6f * middle))).dp, (2 * middle).dp),
            Alignment.Center,
        ) {
            Words(
                action, Type.action,
                Modifier.graphicsLayer {
                    // It stays on the sun, wherever that is right now, and only shows once there is enough of it.
                    val now = scene.sun ?: return@graphicsLayer
                    translationX = (now.x - sun.x).dp.toPx()
                    translationY = (sun.top - now.top).dp.toPx()
                    alpha = scene.clarity * (1 - abs(sun.top - now.top) / 60).coerceIn(0f, 1f) * (middle / 9 - 2).coerceIn(0f, 1f)
                },
                LocalLight.current.inSun, maxLines = 1, smallest = 12.sp,
            )
        }
    }
}

/** How far the sun of a page comes up, in dp. */
private const val SUN = 122f

/** So many [hills] at the foot of a page, and behind them a large sun that has [risen] so far, from 0 to 1. */
fun sunrise(width: Float, bar: Float, scale: Float, hills: Int, risen: Float): Land {
    val steps = (hills - 1).coerceAtLeast(0)
    val step = minOf(17f, 52f / steps.coerceAtLeast(1)) * scale
    val ground = Hill(.3f * width, bar + 26 * scale, fall = 18 * scale, reach = .5f * width)
    val skyline = ground.high + 22 * scale + steps * step
    val radius = (.56f * width).coerceAtMost(300f)
    return Land.of(
        ridges = emptyList(),
        List(hills) { i ->
            Hill(
                (.2f + .1f * sin(2.4f * i)) * width, skyline - i * step, 1.3f * step + 50 * scale, .46f * width,
                Light.depth(i, hills.toFloat()), mist = .19f, misty = 60f,
            )
        },
        ground, skyline, haze = 64 * scale, Disc(width / 2, skyline + scale * (-18 + (SUN + 18) * risen) - radius, radius),
    )
}

/** Where words fade out at the edge of what can be scrolled. */
val FADE = 28.dp

/** The column in which everything on a page stands. */
val TEXT = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 28.dp)
