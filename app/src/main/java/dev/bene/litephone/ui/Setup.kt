package dev.bene.litephone.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.bene.litephone.Essential
import dev.bene.litephone.Key
import dev.bene.litephone.Lockdown
import dev.bene.litephone.R
import dev.bene.litephone.SystemParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step { Overview, Guardian, ShowKey }

/** Everything before the lock. [visit] changes whenever the person comes back, for example from the Play Store. */
@Composable
fun Setup(lockdown: Lockdown, visit: Int, onLocked: () -> Unit) {
    val isOwner = remember(visit) { lockdown.isOwner }
    var step by remember { mutableStateOf(Step.Overview) }
    // Stays the same until the phone is locked, or the key that was written down might not be the one that counts.
    val key = rememberSaveable { Key.create() }
    val dusk = remember { Animatable(0f) }

    Sky(dusk = { dusk.value }) {
        when {
            !isOwner -> NotOwner()
            step == Step.Overview -> Overview(lockdown, visit, onGuardian = { step = Step.Guardian }, onLock = { step = Step.ShowKey })
            step == Step.Guardian -> Guardian(lockdown, onBack = { step = Step.Overview })
            step == Step.ShowKey -> ShowKey(lockdown, key, dusk, onLocked, onBack = { step = Step.Overview })
        }
    }
}

@Composable
private fun NotOwner() = Page {
    Words(stringResource(R.string.app_name), Type.word, Modifier.padding(top = 40.dp))
    Paragraph(stringResource(R.string.not_owner), Modifier.padding(top = 12.dp))
}

@Composable
private fun Overview(lockdown: Lockdown, visit: Int, onGuardian: () -> Unit, onLock: () -> Unit) {
    val context = LocalContext.current
    val parts = remember { SystemParts(context) }
    val found = remember(visit) { Essential.entries.associateWith { it.find(context) } }
    var leaving by remember { mutableStateOf(false) }

    Page {
        Words(stringResource(R.string.app_name), Type.word, Modifier.padding(top = 40.dp))
        Paragraph(stringResource(R.string.overview), Modifier.padding(top = 12.dp))

        Column(Modifier.padding(vertical = 20.dp)) {
            found.forEach { (app, packageName) ->
                val note = when {
                    packageName == null -> R.string.not_installed
                    app.storePage != null && parts.installerOf(packageName) != "com.android.vending" -> R.string.no_updates
                    else -> null
                }
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Words(stringResource(app.label), Type.line, Modifier.padding(vertical = 3.dp).alpha(if (packageName == null) .6f else 1f))
                    if (note != null) Button(
                        stringResource(note), { app.storePage?.let(context::startActivity) }, style = Type.text, minHeight = 42.dp,
                    )
                }
            }
        }

        Paragraph(stringResource(R.string.before_locking))
        Spacer(Modifier.weight(1f).heightIn(min = 16.dp))
        Button(stringResource(R.string.lock_this_phone), onLock)
        FlowRow(Modifier.padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(stringResource(R.string.wipe_protection), onGuardian, style = Type.text, dot = lockdown.guardian != null)
            Button(
                stringResource(if (leaving) R.string.remove_confirm else R.string.remove),
                onClick = {
                    if (leaving) {
                        lockdown.resign()
                        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${context.packageName}")))
                    }
                    leaving = !leaving
                },
                style = Type.text,
            )
        }
    }
}

/** Closes the last way around the lock, a wipe from recovery mode, with the help of a second person. */
@Composable
private fun Guardian(lockdown: Lockdown, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val account = rememberTextFieldState(lockdown.guardian.orEmpty())
    var problem by remember { mutableStateOf<Int?>(null) }

    fun save() {
        val id = account.text.toString()
        when {
            id.isNotEmpty() && id.length != ACCOUNT_ID_LENGTH -> problem = R.string.guardian_incomplete
            lockdown.setGuardian(id.ifEmpty { null }) -> onBack()
            else -> problem = R.string.guardian_unsupported
        }
    }

    Page {
        Words(stringResource(R.string.wipe_protection), Type.word, Modifier.padding(top = 40.dp))
        Paragraph(stringResource(R.string.guardian), Modifier.padding(top = 12.dp))
        Field(
            account, stringResource(R.string.guardian_field),
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            Modifier.padding(top = 20.dp), focus = false, input = digits, onDone = ::save,
        )
        Paragraph(stringResource(R.string.guardian_warning), problem?.let { stringResource(it) }, Modifier.padding(top = 12.dp))
        FlowRow(Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Button(stringResource(R.string.save), ::save)
            Button(stringResource(R.string.back), onBack)
        }
    }
}

private const val ACCOUNT_ID_LENGTH = 21

private val digits = InputTransformation {
    val clean = asCharSequence().filter { it in '0'..'9' }.take(ACCOUNT_ID_LENGTH)
    if (clean.length != length) replace(0, length, clean)
}

/** The key, once. Holding the button brings the night down, and with it the lock. */
@Composable
private fun ShowKey(lockdown: Lockdown, key: String, dusk: Animatable<Float, *>, onLocked: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var locking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun goBack() {
        if (!locking && dusk.value == 0f) onBack()
    }

    BackHandler(onBack = ::goBack)
    if (locking) LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.Default) { lockdown.lock(key) }
            onLocked()
        } catch (e: RuntimeException) {
            problem = e.message ?: e.javaClass.simpleName
            locking = false
            dusk.animateTo(0f)
        }
    }

    Page {
        Column(Modifier.graphicsLayer { alpha = 1 - dusk.value }) {
            Words(stringResource(R.string.your_key), Type.text, Modifier.padding(top = 40.dp))
            Key.groups(key).chunked(2).forEach { Words(it.joinToString(" "), Type.word) }
            Paragraph(
                problem?.let { stringResource(R.string.refused, it) } ?: stringResource(R.string.key_explained),
                Modifier.padding(top = 20.dp),
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
        if (locking) {
            Words(stringResource(R.string.locking), Type.line, Modifier.padding(vertical = 6.dp))
        } else {
            Words(
                stringResource(R.string.hold_to_lock), Type.line,
                Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            val sunset = scope.launch {
                                dusk.animateTo(1f, tween(2_200, easing = LinearEasing))
                                locking = true
                            }
                            tryAwaitRelease()
                            if (dusk.value < 1f) {
                                sunset.cancel()
                                scope.launch { dusk.animateTo(0f, tween(500)) }
                            }
                        })
                    }
                    .semantics {
                        role = Role.Button
                        onClick { locking = true; true }
                    }
                    .padding(vertical = 6.dp),
            )
        }
        Button(
            stringResource(R.string.back), ::goBack,
            Modifier.padding(bottom = 20.dp).graphicsLayer { alpha = 1 - dusk.value }, Type.text,
        )
    }
}
