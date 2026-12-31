package dev.bene.litephone.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.bene.litephone.Key

/** Something to type, and [below] it what there is to say about it. */
@Composable
fun Field(
    state: TextFieldState,
    hint: String,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    focus: Boolean = true,
    input: InputTransformation? = null,
    onDone: (() -> Unit)? = null,
    below: @Composable () -> Unit = { },
) = Typing(state, modifier, focus) { typing ->
    val ink = LocalInk.current
    Words(hint, Type.strong, Modifier.padding(bottom = 8.dp))
    BasicTextField(
        state,
        typing.fillMaxWidth().semantics { contentDescription = hint },
        inputTransformation = input,
        textStyle = Type.line.copy(color = ink),
        keyboardOptions = keyboard,
        // Without onDone, "Next" on the keyboard goes to the next field.
        onKeyboardAction = onDone?.let { done -> KeyboardActionHandler { done() } },
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(ink),
        decorator = { field ->
            Box(Modifier.background(ink.copy(alpha = FAINT), RoundedCornerShape(20.dp)).padding(18.dp, 15.dp)) { field() }
        },
    )
    below()
}

/**
 * Keeps what is being typed in view, as the keyboard often leaves little room, and clear of the edge where words
 * fade out. The text field inside has to use the modifier it is given. With [focus], one can type at once.
 */
@Composable
private fun Typing(
    state: TextFieldState, modifier: Modifier = Modifier, focus: Boolean = true, content: @Composable ColumnScope.(Modifier) -> Unit,
) {
    val place = remember { BringIntoViewRequester() }
    val focusing = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    LaunchedEffect(Unit) { if (focus) focusing.requestFocus() }
    LaunchedEffect(isFocused, keyboard, state.text.length) { if (isFocused && keyboard > 0.dp) place.bringIntoView() }
    Column(modifier.bringIntoViewRequester(place).padding(bottom = FADE)) {
        content(Modifier.focusRequester(focusing).onFocusChanged { isFocused = it.isFocused })
    }
}

/** Where the key is typed: the same sixteen places in which it was shown. */
@Composable
fun KeyField(state: TextFieldState, hint: String, onDone: () -> Unit, modifier: Modifier = Modifier) = Typing(state, modifier) { typing ->
    BasicTextField(
        state,
        typing.fillMaxWidth().semantics { contentDescription = hint },
        inputTransformation = keyInput,
        keyboardOptions = KeyboardOptions(
            KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Password, ImeAction.Done,
        ),
        onKeyboardAction = { onDone() },
        lineLimits = TextFieldLineLimits.SingleLine,
        decorator = { field ->
            Box {
                // The text itself is one long line. It has to be there, but is not what one sees.
                Box(Modifier.matchParentSize().alpha(0f)) { field() }
                KeyPlaces(state.text.toString())
            }
        },
    )
}

private val keyInput = InputTransformation {
    val clean = Key.clean(asCharSequence().toString())
    if (clean != asCharSequence().toString()) replace(0, length, clean)
}

/** The key in two lines and groups of four, every character in a place of its own. Dots stand for what is missing. */
@Composable
fun KeyPlaces(key: String, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val place = min((maxWidth - GAP) / 8, 46.dp)
    Column {
        repeat(2) { line ->
            Row {
                repeat(8) { column ->
                    if (column == 4) Spacer(Modifier.width(GAP))
                    val index = line * 8 + column
                    Box(Modifier.size(place, place * 1.42f), Alignment.Center) {
                        Place(key.getOrNull(index), isNext = index == key.length, place)
                    }
                }
            }
        }
    }
}

@Composable
private fun Place(character: Char?, isNext: Boolean, width: Dp) {
    if (character == null) {
        Box(Modifier.size(width * .2f).alpha(if (isNext) 1f else .4f).background(LocalInk.current, CircleShape))
    } else {
        val size = remember { Animatable(.4f) }
        LaunchedEffect(Unit) { size.animateTo(1f, spring(.55f, 900f)) }
        // As large as it can be with two W next to each other.
        val height = width * 1.05f
        val fontSize = with(LocalDensity.current) { height.toSp() }
        Words(
            character.toString(), Type.key.copy(fontSize = fontSize),
            Modifier.graphicsLayer { scaleX = size.value; scaleY = size.value }.justCapitals(height),
        )
    }
}

private val GAP = 22.dp
