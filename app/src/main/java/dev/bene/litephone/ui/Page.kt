package dev.bene.litephone.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.bene.litephone.R

/**
 * A page of words under the sky. The sun below is its one big button and carries the name of what it does, the
 * [action]. Without one it only just shows. [risen] says how far up it is, from 0 to 1. A page to type on is
 * [compact], as the keyboard takes half of it.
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
    content: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().imePadding()) {
    val scene = LocalScene.current
    val light = LocalLight.current
    val density = LocalDensity.current
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()

    val scroll = rememberScrollState()
    val keyboard = WindowInsets.ime
    val isTyping by remember { derivedStateOf { keyboard.getBottom(density) > 0 } }
    val bar = if (isTyping) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val height = when {
        action == null -> 24.dp
        isTyping -> lerp(52.dp, (maxHeight * .17f).coerceIn(60.dp, 92.dp), risen)
        else -> lerp(64.dp, (maxHeight * .17f).coerceIn(96.dp, 156.dp), risen)
    }
    val spread = when {
        action == null -> .7f
        isTyping -> (maxHeight / 780.dp).coerceIn(.3f, .7f)
        else -> (maxHeight / 915.dp).coerceIn(.6f, 1.2f)
    } * lerp(.55f, 1f, risen)
    val radius = (maxWidth * .61f).coerceAtMost(340.dp)
    val sunrise = Sunrise(below = radius - bar - height, rings = RINGS.map { radius + it.dp * spread })
    SunAt(if (isPressed || isFocused) sunrise.touched(4) else sunrise)

    Column(
        Modifier
            .fillMaxSize()
            .padding(bottom = bar + height + RINGS.first().dp * spread)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .graphicsLayer { alpha = scene.clarity; compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // Words fade out before they reach the light, or the clock above.
                val fade = FADE.toPx()
                val edge = listOf(Color.Black, Color.Transparent)
                drawRect(Brush.verticalGradient(edge, size.height - fade), blendMode = BlendMode.DstIn)
                if (scroll.value > 0) drawRect(Brush.verticalGradient(edge, fade, 0f), blendMode = BlendMode.DstIn)
            }
            .verticalScroll(scroll),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 28.dp, top = 12.dp, end = 28.dp, bottom = FADE)) {
            val back: @Composable () -> Unit = {
                if (onBack != null) RoundButton(R.drawable.back, stringResource(R.string.back), onBack, size = 48.dp)
            }
            if (!compact) back()
            Row(
                Modifier.fillMaxWidth().padding(top = if (compact) 8.dp else 32.dp, bottom = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                if (compact) back()
                Words(title, Type.title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, smallest = 20.sp)
                aside()
            }
            content()
        }
    }

    if (action != null) Box(
        Modifier
            .disc(radius, maxWidth / 2, maxHeight + sunrise.below)
            .clip(CircleShape)
            .run { if (onAction == null) this else clickable(interaction, indication = null, role = Role.Button, onClick = onAction) }
            .then(actionModifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        Words(
            action, Type.action,
            Modifier.padding(top = height * .28f).graphicsLayer {
                translationY = scene.fall.toPx()
                alpha = scene.clarity * lerp(.55f, 1f, risen)
            },
            color = light.ink(),
        )
    }
}

/** Where words fade out at the edge of what can be scrolled. */
val FADE = 28.dp

/** How far the rings reach beyond the sun. */
private val RINGS = listOf(104, 68, 38, 15, 0)
