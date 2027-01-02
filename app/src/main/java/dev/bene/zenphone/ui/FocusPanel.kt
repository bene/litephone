package dev.bene.zenphone.ui

import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.bene.zenphone.R
import java.util.Calendar
import kotlinx.coroutines.delay

/** The night that a focus is. The light says how much of it is left, and at the end the sun is up. */
object Dawn {
    /** How many degrees the sun is above the horizon after so much of it, from 0 to 1. */
    fun altitude(passed: Float) = lerp(-18f, 5f, passed)

    /** The part of the sun's way up that is still to come. It begins shortly before its edge comes over the hills. */
    fun below(passed: Float) = 1 - ((altitude(passed) + 1.6f) / 6.6f).coerceIn(0f, 1f)
}

/**
 * All there is during a focus: the time, and below it the [end]. A touch brings up the one thing that is still possible,
 * which is to call for help, [onHelp]. While there is such a call, it leads back to it.
 */
@Composable
fun FocusPanel(end: Long, isCalling: Boolean, onHelp: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val scene = LocalScene.current
    val (width, height) = maxWidth.value to maxHeight.value
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val (top, bottom) = bars.calculateTopPadding().value to bars.calculateBottomPadding().value.coerceAtLeast(16f)

    // The digits take all the room there is above the hills. In the end the sun stands behind the middle of them.
    val ground = Hill(.34f * width, bottom + (height * .096f).coerceIn(73f, 84f), fall = 18f, reach = .5f * width)
    val size = minOf(.76f * width, (height - top - ground.high - 90) / (2 * Type.CAPITALS + GAP))
    val digits = size * (2 * Type.CAPITALS + GAP)
    val middle = ground.high + 50 + (height - top - ground.high - 50) / 2
    val skyline = ground.high + 46
    val land = Land.of(
        emptyList(),
        List(2) { i ->
            Hill((.24f + .1f * i) * width, skyline - 20 * i, 70f, .46f * width, Light.depth(i, 2f), mist = .19f, misty = 60f)
        },
        ground, skyline, haze = 64f, Disc(width / 2, middle, .5f * width),
    )
    Behind(land)
    LaunchedEffect(Unit) {
        delay(600) // The sun has to be far below before it gets lighter.
        scene.night.animateTo(0f, tween(1_400))
    }

    var touches by remember { mutableIntStateOf(0) }
    var isHelpShown by remember { mutableStateOf(false) }
    if (touches > 0) LaunchedEffect(touches) {
        isHelpShown = true
        delay(5_000)
        isHelpShown = false
    }

    val now by broadcastValue(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) {
        val time = Calendar.getInstance()
        val hours = time[if (DateFormat.is24HourFormat(context)) Calendar.HOUR_OF_DAY else Calendar.HOUR]
        Triple(time(context, time.timeInMillis), if (hours == 0 && !DateFormat.is24HourFormat(context)) 12 else hours, time[Calendar.MINUTE])
    }
    val (spoken, hours, minutes) = now
    val callForHelp = stringResource(R.string.emergency_call)
    Box(
        Modifier.fillMaxSize()
            .semantics { onClick(callForHelp) { onHelp(); true } } // With a screen reader, nobody finds a button in five seconds.
            .clickable(remember { MutableInteractionSource() }, indication = null) { touches++ }
            .fading().cutOut(),
        Alignment.TopCenter,
    ) {
        Column(
            Modifier.offset(y = (height - middle - digits / 2).dp).clearAndSetSemantics { contentDescription = spoken },
            Arrangement.spacedBy((size * GAP).dp), Alignment.CenterHorizontally,
        ) {
            val style = Type.clock.copy(fontSize = with(LocalDensity.current) { size.dp.toSp() })
            for (part in listOf(hours, minutes)) Words("%02d".format(part), style, Modifier.justCapitals(size.dp), maxLines = 1)
        }
    }
    AnimatedContent(
        if (isCalling) R.string.show_call else if (isHelpShown) R.string.emergency_call else null,
        Modifier.align(Alignment.BottomCenter).offset(y = (-bottom - 4).dp).height(52.dp).fading(),
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) }, contentAlignment = Alignment.Center,
    ) { help ->
        if (help != null) Pill(stringResource(help), onHelp, isFilled = true, on = LocalLight.current.ground)
        else Box(Modifier.height(52.dp), Alignment.Center) { Words(stringResource(R.string.until, time(context, end)), Type.strong) }
    }
}

/** How far apart the hours and the minutes are, as a part of their size. */
private const val GAP = .12f
