package dev.bene.litephone.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/** A screen of words along one left edge. Fills the height, and scrolls where that is not enough. */
@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(Modifier.safeDrawingPadding()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 32.dp),
            content = content,
        )
    }
}

@Composable
fun Words(text: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) {
    val color = LocalWriting.current
    BasicText(text, modifier, style, overflow = TextOverflow.Ellipsis, maxLines = maxLines, color = { color })
}

/** Text to read, no wider than is comfortable. */
@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier) = Words(text, Type.text, modifier.widthIn(max = 480.dp))

/** A paragraph that gives way to a shorter [message], without moving what is below. */
@Composable
fun Paragraph(text: String, message: String?, modifier: Modifier = Modifier) = Box(modifier) {
    Paragraph(text, Modifier.alpha(if (message == null) 1f else 0f))
    if (message != null) Paragraph(message)
}

/** A word that does something. The [dot] behind it says there is something here: a message, a switch that is on. */
@Composable
fun Button(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.line,
    dot: Boolean = false,
    minHeight: Dp = 48.dp,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = minHeight)
            .alpha(if (pressed || focused) .55f else 1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (style.fontSize.value > 30) 12.dp else 7.dp),
    ) {
        Words(text, style, Modifier.weight(1f, fill = false), maxLines = 1)
        Dot(dot, if (style.fontSize.value > 30) 9.dp else 6.dp)
    }
}

@Composable
fun Dot(visible: Boolean, size: Dp) {
    val color = LocalWriting.current
    AnimatedVisibility(visible, enter = scaleIn(), exit = scaleOut()) {
        Box(Modifier.size(size).background(color, CircleShape))
    }
}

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
