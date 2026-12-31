package dev.bene.litephone.ui

import android.net.wifi.WifiManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.bene.litephone.R
import dev.bene.litephone.Wifi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The networks around, and joining one. */
@Composable
fun WifiPanel(onBack: () -> Unit) {
    val context = LocalContext.current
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
        while (isOn) {
            wifi.scan()
            delay(30_000)
        }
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

    Page {
        Words(stringResource(R.string.wifi), Type.word, Modifier.padding(top = 40.dp))
        val status = when {
            !isOn -> stringResource(R.string.wifi_off)
            joining != null -> stringResource(R.string.wifi_joining, joining.orEmpty())
            failed != null -> stringResource(R.string.wifi_failed, failed.orEmpty())
            networks.isEmpty() -> stringResource(R.string.wifi_searching)
            else -> null
        }
        if (status != null) Paragraph(status, Modifier.padding(top = 8.dp))

        Column(Modifier.padding(top = 20.dp)) {
            if (isOn) networks.take(12).forEach { network ->
                Button(
                    network.name,
                    onClick = {
                        val hasPassword = network.security in setOf(Wifi.Security.Wpa2, Wifi.Security.Wpa3)
                        // A known network that just failed may have a new password.
                        val isKnown = network.savedId != null && failed != network.name
                        if (hasPassword && !isKnown) asking = network else join(network, "")
                    },
                    Modifier.fillMaxWidth(),
                    dot = network.isConnected,
                )
            }
        }

        Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
        FlowRow(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(stringResource(R.string.back), onBack, style = Type.text)
            Button(stringResource(if (isOn) R.string.turn_off else R.string.turn_on), { wifi.isOn = !isOn }, style = Type.text)
            if (isOn) Button(
                stringResource(R.string.other_network), { asking = Wifi.Network("", Wifi.Security.Wpa2) }, style = Type.text,
            )
        }
    }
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

    Page {
        Words(
            network.name.ifEmpty { stringResource(R.string.other_network) }, Type.word, Modifier.padding(top = 40.dp), maxLines = 1,
        )
        if (isTyped) Field(
            name, stringResource(R.string.network_name),
            KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next), Modifier.padding(top = 20.dp),
        )
        Field(
            password, stringResource(R.string.password),
            KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            Modifier.padding(top = 20.dp), focus = !isTyped, onDone = ::done,
        )
        FlowRow(Modifier.padding(top = 20.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(stringResource(R.string.join), ::done)
            Button(stringResource(R.string.back), onBack)
        }
    }
}

private fun TextFieldState.trimmed() = text.toString().trim()
