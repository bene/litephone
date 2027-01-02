package dev.bene.zenphone.ui

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import dev.bene.zenphone.App
import dev.bene.zenphone.R
import dev.bene.zenphone.Unread
import java.util.Date

/** The home screen: the time in the sky, below it a hill for every app, three switches and the focus. There is no second page. */
@Composable
fun Home(apps: List<App>, onOpen: (App) -> Boolean, onWifi: () -> Unit, onFocus: () -> Unit, onKey: () -> Unit) {
    val news by Unread.apps.collectAsState()
    Valley(apps) { valley ->
        Hills(valley, apps, onOpen, hasNews = { it.packageName in news })
        InSky(valley) { Clock(valley, onKey) }
        OnGround(valley) { Switches(onWifi, onFocus) }
    }
}

/** Holding the clock is the way to the key. Deliberately not written on the screen. */
@Composable
private fun Clock(valley: Valley, onKey: () -> Unit) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val unlock = stringResource(R.string.unlock_this_phone)
    val now by broadcastValue(
        Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED,
    ) { timeAndDate(context) }

    Column(
        Modifier
            .pointerInput(onKey) {
                detectTapGestures(onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onKey()
                })
            }
            .semantics(mergeDescendants = true) {
                customActions = listOf(CustomAccessibilityAction(unlock) { onKey(); true })
                traversalIndex = -1f
            },
        Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
    ) {
        // The digits get what the date leaves of the sky, but are never so wide that 20:00 would not fit.
        val date = min(with(LocalDensity.current) { Type.text.fontSize.toDp() }, valley.sky.dp * .17f)
        Words(now.second, Type.text.copy(fontSize = with(LocalDensity.current) { date.toSp() }), maxLines = 1)
        val room = valley.sky.dp - 28.dp - 12.dp - date * 1.45f
        Digits(now.first, minOf(room / Type.CAPITALS, valley.width.dp * .385f, 176.dp).coerceAtLeast(24.dp))
    }
}

@Composable
private fun Digits(time: String, size: Dp) {
    val fontSize = with(LocalDensity.current) { size.toSp() }
    // Android gets the width of Arabic and Indian digits wrong if they are to stand closer together.
    val spacing = if (time.all { it.code < 128 }) Type.clock.letterSpacing else 0.sp
    // Some languages write more than digits, so it may have to shrink.
    Words(
        time, Type.clock.copy(fontSize = fontSize, letterSpacing = spacing),
        Modifier.justCapitals(size, isWide = false), maxLines = 1, smallest = 24.sp,
    )
}

private fun timeAndDate(context: Context): Pair<String, String> {
    val locale = context.resources.configuration.locales[0]
    val time = DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm")
    val now = Date()
    // Without am and pm: the sky tells them apart.
    return DateFormat.format(time.filterNot { it in "abB" }.trim(), now).toString() to
        DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now).toString()
}

@Composable
private fun Switches(onWifi: () -> Unit, onFocus: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
    torch()?.let { SwitchButton(R.drawable.torch, R.string.torch, it) }
    SwitchButton(R.drawable.wifi, R.string.wifi, wifi(onWifi))
    bluetooth()?.let { SwitchButton(R.drawable.bluetooth, R.string.bluetooth, it) }
    RoundButton(R.drawable.focus, stringResource(R.string.focus), onFocus)
}

@Composable
private fun SwitchButton(icon: Int, name: Int, switch: Switch) = RoundButton(
    icon, stringResource(name), switch.toggle,
    isOn = switch.isOn, state = stringResource(if (switch.isOn) R.string.on else R.string.off), on = LocalLight.current.ground,
)
