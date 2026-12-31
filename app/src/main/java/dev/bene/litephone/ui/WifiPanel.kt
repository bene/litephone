package dev.bene.litephone.ui

import android.net.wifi.WifiManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.bene.litephone.R
import dev.bene.litephone.Wifi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The networks around, and joining one. */
@Composable
fun WifiPanel(onBack: () -> Unit) {
    val context = LocalContext.current
    val scene = LocalScene.current
    val wifi = remember { Wifi(context) }
    val scope = rememberCoroutineScope()
    val seen by broadcastValue(
        WifiManager.WIFI_STATE_CHANGED_ACTION, WifiManager.SCAN_RESULTS_AVAILABLE_ACTION, WifiManager.NETWORK_STATE_CHANGED_ACTION,
    ) { wifi.isOn to wifi.networks() }
    val (isOn, networks) = seen
    var asking by remember { mutableStateOf<Wifi.Network?>(null) }
    var joining by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isOn) {
        if (!isOn) failed = null
        while (isOn) {
            wifi.scan()
            delay(30_000)
        }
    }
    DisposableEffect(joining) {
        scene.isBusy = joining != null
        onDispose { scene.isBusy = false }
    }

    fun join(network: Wifi.Network, password: String) {
        asking = null
        failed = null
        joining = network.name
        scope.launch {
            var connected = false
            if (wifi.join(network, password)) repeat(40) {
                if (!connected) {
                    delay(500)
                    connected = wifi.isConnected(network.name)
                }
            }
            joining = null
            if (!connected) {
                failed = network.name
                if (network.savedId == null) wifi.forget(network.name) // so the password can be typed again
                wifi.reconnect()
            }
        }
    }

    asking?.let { network ->
        PasswordPage(network, onJoin = ::join, onBack = { asking = null })
        return
    }

    Page(
        stringResource(R.string.wifi), onBack,
        action = if (isOn) null else stringResource(R.string.turn_on), onAction = { wifi.isOn = true },
        aside = { Toggle(isOn, stringResource(R.string.wifi)) { wifi.isOn = it } },
    ) {
        val status = when {
            !isOn -> stringResource(R.string.wifi_off)
            joining != null -> stringResource(R.string.wifi_joining, joining.orEmpty())
            failed != null -> stringResource(R.string.wifi_failed, failed.orEmpty())
            networks.isEmpty() -> stringResource(R.string.wifi_searching)
            else -> null
        }
        if (status != null) Paragraph(status, Modifier.padding(top = 12.dp))

        if (isOn) Column(Modifier.padding(top = 16.dp)) {
            networks.take(12).forEach { network ->
                val hasPassword = network.security in setOf(Wifi.Security.Wpa2, Wifi.Security.Wpa3)
                // A known network that just failed may have a new password.
                val isKnown = network.savedId != null && failed != network.name
                val connected = stringResource(R.string.connected)
                Line(
                    network.name, isOn = network.isConnected, state = connected.takeIf { network.isConnected },
                    onClick = { if (hasPassword && !isKnown) asking = network else join(network, "") },
                    before = { Strength(network.strength, it) },
                    after = { if (hasPassword && !isKnown) Icon(R.drawable.lock, it, size = 20.dp) },
                )
            }
            Line(
                stringResource(R.string.other_network), onClick = { asking = Wifi.Network("", Wifi.Security.Wpa2) },
                before = { Icon(R.drawable.plus, it, size = 26.dp) },
            )
        }
    }
}

/** One of several things to choose from. The one that [isOn] is filled. */
@Composable
private fun Line(
    text: String, onClick: () -> Unit, isOn: Boolean = false, state: String? = null,
    before: @Composable (Color) -> Unit = { }, after: @Composable (Color) -> Unit = { },
) {
    val ink = LocalInk.current
    val color = if (isOn) LocalLight.current.horizon else ink
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .yielding(interaction)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .semantics { if (state != null) stateDescription = state }
            .drawBehind {
                // Reaches into the margin, so that all lines begin at the same edge.
                val margin = 16.dp.toPx()
                if (isOn) drawRoundRect(ink, Offset(-margin, 0f), Size(size.width + 2 * margin, size.height), CornerRadius(size.height / 2))
            }
            .heightIn(min = 60.dp)
            .padding(vertical = 8.dp),
        Arrangement.spacedBy(18.dp), Alignment.CenterVertically,
    ) {
        before(color)
        Words(text, Type.line, Modifier.weight(1f), color, maxLines = 1)
        after(color)
    }
}

/** How well a network can be heard, in waves like those around the sun. */
@Composable
private fun Strength(strength: Float, color: Color, size: Dp = 26.dp) = Canvas(Modifier.size(size)) {
    val unit = this.size.width / 24
    val source = Offset(12 * unit, 18.2f * unit)
    drawCircle(color, 1.9f * unit, source)
    listOf(6.8f, 12f).forEachIndexed { i, radius ->
        drawArc(
            color, -135f, 90f, useCenter = false, source - Offset(radius, radius) * unit, Size(2 * radius, 2 * radius) * unit,
            alpha = if (strength > (i + 1) / 3f) 1f else .3f, style = Stroke(2.2f * unit, cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun Toggle(isOn: Boolean, name: String, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    val track by animateColorAsState(if (isOn) ink else ink.copy(alpha = 2 * FAINT))
    val knob by animateColorAsState(if (isOn) LocalLight.current.horizon else ink)
    val place by animateDpAsState(if (isOn) 26.dp else 0.dp)
    Box(
        Modifier.clip(CircleShape).toggleable(isOn, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = name }
            .padding(vertical = 6.dp).size(64.dp, 38.dp).background(track, CircleShape).padding(5.dp),
        Alignment.CenterStart,
    ) { Box(Modifier.offset { IntOffset(place.roundToPx(), 0) }.size(28.dp).background(knob, CircleShape)) }
}

/** Asks for the password, and for the name if the network was not in the list. */
@Composable
private fun PasswordPage(network: Wifi.Network, onJoin: (Wifi.Network, String) -> Unit, onBack: () -> Unit) {
    val name = rememberTextFieldState()
    val password = rememberTextFieldState()
    val isTyped = network.name.isEmpty()
    BackHandler(onBack = onBack)

    fun done() {
        val typed = name.trimmed()
        when {
            !isTyped -> onJoin(network, password.text.toString())
            typed.isEmpty() -> Unit
            password.text.isEmpty() -> onJoin(Wifi.Network(typed, Wifi.Security.None), "")
            else -> onJoin(Wifi.Network(typed, Wifi.Security.Wpa2), password.text.toString())
        }
    }

    Page(network.name.ifEmpty { stringResource(R.string.other_network) }, onBack, stringResource(R.string.join), ::done, compact = true) {
        if (isTyped) Field(
            name, stringResource(R.string.network_name),
            KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next), Modifier.padding(top = 22.dp),
        )
        Field(
            password, stringResource(R.string.password),
            KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            Modifier.padding(top = if (isTyped) 0.dp else 22.dp), focus = !isTyped, onDone = ::done,
        )
    }
}

private fun TextFieldState.trimmed() = text.toString().trim()
