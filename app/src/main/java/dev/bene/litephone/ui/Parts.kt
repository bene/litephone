package dev.bene.litephone.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/** Text. With [smallest], it shrinks down to that size until it fits. */
@Composable
fun Words(
    text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = LocalInk.current,
    maxLines: Int = Int.MAX_VALUE, smallest: TextUnit = TextUnit.Unspecified,
) = BasicText(
    text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, color = { color },
    autoSize = if (smallest.isSpecified) TextAutoSize.StepBased(smallest, style.fontSize, stepSize = .5.sp) else null,
)

/** Text to read, that gives way to a shorter [message] without moving what is below. */
@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier, message: String? = null) = Box(modifier) {
    Words(text, Type.text, Modifier.alpha(if (message == null) 1f else 0f))
    if (message != null) Words(message, Type.text, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/**
 * Takes no more height than the digits or capitals of this font [size], without what a line of text has above and
 * below. [isWide] allows more width than there is, so that nothing is ever cut off.
 */
fun Modifier.justCapitals(size: Dp, isWide: Boolean = true) = layout { measurable, constraints ->
    val text = measurable.measure(if (isWide) Constraints() else Constraints(maxWidth = constraints.maxWidth))
    val height = (size * Type.CAPITALS).roundToPx()
    layout(text.width, height) { text.place(0, height - text[FirstBaseline]) }
}

@Composable
fun Icon(@DrawableRes icon: Int, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) =
    Image(painterResource(icon), null, modifier.size(size), colorFilter = ColorFilter.tint(color))

/** Gives way under the finger. */
@Composable
fun Modifier.yielding(interaction: MutableInteractionSource): Modifier {
    val isPressed by interaction.collectIsPressedAsState()
    val isFocused by interaction.collectIsFocusedAsState()
    val size by animateFloatAsState(if (isPressed) .92f else if (isFocused) 1.08f else 1f, spring(.5f, 700f))
    return graphicsLayer { scaleX = size; scaleY = size }
}

/** A round button with a picture. It is filled while [isOn], and shows [name] and [state] only to screen readers. */
@Composable
fun RoundButton(
    @DrawableRes icon: Int, name: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    isOn: Boolean = false, state: String? = null, on: Color = LocalLight.current.horizon, size: Dp = 52.dp,
) {
    val ink = LocalInk.current
    val interaction = remember { MutableInteractionSource() }
    val filling by animateColorAsState(if (isOn) ink else ink.copy(alpha = FAINT))
    val picture by animateColorAsState(if (isOn) on else ink)
    Box(
        modifier
            .yielding(interaction)
            .size(size)
            .clip(CircleShape)
            .background(filling)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = name
                if (state != null) stateDescription = state
            },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, picture) }
}

/** A button with a word. The filled ones are the main thing on their page, with writing in the color they lie [on]. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, isFilled: Boolean = false, on: Color = Color.Unspecified) {
    val ink = LocalInk.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .yielding(interaction)
            .heightIn(min = if (isFilled) 52.dp else 48.dp)
            .clip(CircleShape)
            .background(if (isFilled) ink else ink.copy(alpha = FAINT))
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (isFilled) 24.dp else 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Words(text, if (isFilled) Type.strong else Type.button, color = if (isFilled) on else ink, maxLines = 1, smallest = 10.sp) }
}

/** One of several things to choose from. One that is on has a [ground] of its own. A [note] below says more about it. */
@Composable
fun Line(
    text: String, onClick: () -> Unit, ink: Color = LocalInk.current, ground: Color = Color.Transparent,
    note: String? = null, state: String? = null, role: Role = Role.Button,
    before: @Composable (Color) -> Unit = { }, after: @Composable (Color) -> Unit = { },
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .yielding(interaction)
            .clickable(interaction, indication = null, role = role, onClick = onClick)
            .semantics { if (state != null) stateDescription = state }
            .drawBehind {
                // Reaches into the margin, so that all lines begin at the same edge.
                val margin = 16.dp.toPx()
                drawRoundRect(ground, Offset(-margin, 0f), Size(size.width + 2 * margin, size.height), CornerRadius(size.height / 2))
            }
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
    ) {
        before(ink)
        Column(Modifier.weight(1f)) {
            Words(text, Type.line, Modifier.fillMaxWidth(), ink, maxLines = 2)
            if (note != null) Words(note, Type.note, color = ink)
        }
        after(ink)
    }
}

/** How much ink there is in the ground of a button, a field or anything else that is not on. */
const val FAINT = .13f

/** A value that is read again whenever Android announces one of these [actions]. */
@Composable
fun <T> broadcastValue(vararg actions: String, read: () -> T): State<T> {
    val context = LocalContext.current
    val value = remember { mutableStateOf(read()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                value.value = read()
            }
        }
        val filter = IntentFilter().apply { actions.forEach(::addAction) }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        value.value = read()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return value
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
