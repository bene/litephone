package dev.bene.litephone.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.insert
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.bene.litephone.Key
import dev.bene.litephone.R
import kotlinx.coroutines.launch

/** Where the key goes in. [onTry] unlocks the phone if it is right, and returns what to say about it. */
@Composable
fun KeyPanel(onTry: suspend (String) -> Int, onBack: () -> Unit) {
    val typed = rememberTextFieldState()
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<Int?>(null) }

    fun tryKey() {
        if (status == R.string.unlocking) return
        status = R.string.unlocking
        scope.launch { status = onTry(typed.text.toString()) }
    }

    LaunchedEffect(typed.text) { if (status != R.string.unlocking) status = null }

    Page {
        Words(stringResource(R.string.unlock), Type.word, Modifier.padding(top = 40.dp))
        Paragraph(stringResource(R.string.unlock_hint), status?.let { stringResource(it) }, Modifier.padding(top = 8.dp))
        Field(
            typed, stringResource(R.string.key),
            KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Password, ImeAction.Done),
            Modifier.padding(top = 20.dp), input = keyInput, output = keyOutput, onDone = ::tryKey,
        )
        FlowRow(Modifier.padding(top = 20.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(stringResource(R.string.unlock), ::tryKey)
            Button(stringResource(R.string.back), onBack)
        }
    }
}

private val keyInput = InputTransformation {
    val clean = Key.clean(asCharSequence().toString())
    if (clean != asCharSequence().toString()) replace(0, length, clean)
}

/** In groups of four, as it was shown. */
private val keyOutput = OutputTransformation {
    for (end in 12 downTo 4 step 4) if (length > end) insert(end, " ")
}
