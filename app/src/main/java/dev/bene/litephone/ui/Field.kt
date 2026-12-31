package dev.bene.litephone.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/** Something to type: writing on a line, like on paper. */
@Composable
fun Field(
    state: TextFieldState,
    hint: String,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.line,
    focus: Boolean = true,
    input: InputTransformation? = null,
    output: OutputTransformation? = null,
    onDone: (() -> Unit)? = null,
) {
    val color = LocalWriting.current
    val requester = remember { FocusRequester() }
    if (focus) LaunchedEffect(Unit) { requester.requestFocus() }
    BasicTextField(
        state,
        modifier.fillMaxWidth().focusRequester(requester),
        inputTransformation = input,
        outputTransformation = output,
        textStyle = style.copy(color = color),
        keyboardOptions = keyboard,
        // Without onDone, "Next" on the keyboard goes to the next field.
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(color),
        decorator = { field ->
            Box(
                Modifier.drawBehind {
                    drawLine(color, Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
                }.padding(vertical = 8.dp)
            ) {
                if (state.text.isEmpty()) Words(hint, style, Modifier.alpha(.6f), maxLines = 1)
                field()
            }
        },
    )
}
