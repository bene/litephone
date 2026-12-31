package dev.bene.litephone.ui

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.bene.litephone.Essential
import dev.bene.litephone.R
import dev.bene.litephone.Unread
import java.util.Date

/** The home screen: the time, the five apps, three switches. There is no second page. */
@Composable
fun Home(apps: Map<Essential, String>, onOpen: (Essential, Rect) -> Unit, onWifi: () -> Unit, onKey: () -> Unit) {
    Page {
        Clock(onKey, Modifier.padding(top = 28.dp))
        Spacer(Modifier.weight(1f).heightIn(min = 32.dp))
        Apps(apps, onOpen)
        Switches(onWifi, Modifier.padding(top = 28.dp, bottom = 20.dp))
    }
}

/** Holding the clock is the way to the key. Deliberately not written on the screen. */
@Composable
private fun Clock(onKey: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val unlock = stringResource(R.string.unlock_this_phone)
    val now by broadcastValue(
        Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED,
    ) { timeAndDate(context) }

    Column(
        modifier
            .pointerInput(onKey) {
                detectTapGestures(onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onKey()
                })
            }
            .semantics(mergeDescendants = true) {
                customActions = listOf(CustomAccessibilityAction(unlock) { onKey(); true })
            }
    ) {
        // The digits carry some white of their own on the left; this lines them up with the words.
        Words(now.first, Type.clock, Modifier.offset(x = (-4).dp), maxLines = 1)
        Words(now.second, Type.text, Modifier.padding(top = 4.dp))
    }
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
private fun Apps(apps: Map<Essential, String>, onOpen: (Essential, Rect) -> Unit) {
    val unread by Unread.apps.collectAsState()
    var touched by remember { mutableStateOf<Essential?>(null) }

    apps.forEach { (app, packageName) ->
        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val focused by interaction.collectIsFocusedAsState()
        LaunchedEffect(pressed, focused) {
            if (pressed || focused) touched = app else if (touched == app) touched = null
        }
        // Touching one word makes the others step back.
        val presence by animateFloatAsState(if (touched == null || touched == app) 1f else .3f)
        var bounds by remember { mutableStateOf(Rect.Zero) }
        val hasNews = packageName in unread
        val news = stringResource(R.string.something_new)

        Row(
            Modifier
                .fillMaxWidth()
                .clickable(interaction, indication = null, role = Role.Button) { onOpen(app, bounds) }
                .semantics { if (hasNews) stateDescription = news }
                .heightIn(min = 58.dp)
                .graphicsLayer { alpha = presence },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Words(
                stringResource(app.label), Type.word,
                Modifier.weight(1f, fill = false).onGloballyPositioned { bounds = it.boundsInRoot() }, maxLines = 1,
            )
            Dot(hasNews, 9.dp)
        }
    }
}

@Composable
private fun Switches(onWifi: () -> Unit, modifier: Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        torch()?.let { SwitchWord(R.string.torch, it) }
        SwitchWord(R.string.wifi, wifi(onWifi))
        bluetooth()?.let { SwitchWord(R.string.bluetooth, it) }
    }
}

@Composable
private fun SwitchWord(name: Int, switch: Switch) {
    val state = stringResource(if (switch.isOn) R.string.on else R.string.off)
    Button(stringResource(name), switch.toggle, Modifier.semantics { stateDescription = state }, Type.text, switch.isOn)
}
