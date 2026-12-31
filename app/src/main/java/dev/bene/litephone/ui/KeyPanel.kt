package dev.bene.litephone.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.bene.litephone.Key
import dev.bene.litephone.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Where the key goes in. With every character the sun comes up a little. [onTry] unlocks the phone if the key
 * is right, and returns what to say about it.
 */
@Composable
fun KeyPanel(onTry: suspend (String) -> Int, onBack: () -> Unit) {
    val scene = LocalScene.current
    val keyboard = LocalSoftwareKeyboardController.current
    val typed = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Int?>(null) }

    fun tryKey() {
        if (status == R.string.unlocking) return
        status = R.string.unlocking
        scope.launch { status = onTry(typed.text.toString()) }
    }

    LaunchedEffect(typed.text) { if (status != R.string.unlocking) status = null }
    DisposableEffect(status) {
        scene.isBusy = status == R.string.unlocking
        onDispose { scene.isBusy = false }
    }
    LaunchedEffect(status) {
        // A wrong key is noticed at once. If it takes longer, there is nothing left to type.
        delay(400)
        if (status == R.string.unlocking) keyboard?.hide()
    }

    val risen = typed.text.length / Key.LENGTH.toFloat()
    Page(stringResource(R.string.unlock), onBack, stringResource(R.string.unlock), ::tryKey, risen = risen, compact = true) {
        Paragraph(stringResource(R.string.unlock_hint), Modifier.padding(top = 12.dp), status?.let { stringResource(it) })
        KeyField(typed, stringResource(R.string.key), ::tryKey, Modifier.padding(top = 20.dp))
    }
}
