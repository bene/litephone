package dev.bene.litephone.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import dev.bene.litephone.Essential
import dev.bene.litephone.Key
import dev.bene.litephone.Lockdown
import dev.bene.litephone.R
import dev.bene.litephone.SystemParts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Step { Welcome, Checklist, Guardian, ShowKey }

/** Everything before the lock. [visit] changes whenever the person comes back, for example from the Play Store. */
@Composable
fun Setup(lockdown: Lockdown, visit: Int, onLocked: () -> Unit) {
    val isOwner = remember(visit) { lockdown.isOwner }
    var step by remember { mutableStateOf(Step.Welcome) }
    // Stays the same until the phone is locked, or the key that was written down might not be the one that counts.
    val key = rememberSaveable { Key.create() }

    Sky {
        if (!isOwner) Page(stringResource(R.string.not_owner_title)) {
            Paragraph(stringResource(R.string.not_owner), Modifier.padding(top = 12.dp))
        } else Pages(step) { shown ->
            when (shown) {
                Step.Welcome -> Welcome(visit, onLock = { step = Step.Checklist })
                Step.Checklist -> Checklist(
                    lockdown, onGuardian = { step = Step.Guardian }, onShowKey = { step = Step.ShowKey }, onBack = { step = Step.Welcome },
                )
                Step.Guardian -> Guardian(lockdown, onBack = { step = Step.Checklist })
                Step.ShowKey -> ShowKey(lockdown, key, onLocked, onBack = { step = Step.Checklist })
            }
        }
    }
}

/** Already looks and works like the home screen, so that each app can be opened and set up from here. */
@Composable
private fun Welcome(visit: Int, onLock: () -> Unit) {
    val context = LocalContext.current
    val parts = remember { SystemParts(context) }
    val found = remember(visit) { Essential.entries.associateWith { it.find(context) } }

    fun isFromElsewhere(app: Essential) =
        found[app].let { app.storePage != null && it != null && parts.installerOf(it) != "com.android.vending" }

    fun open(app: Essential): Boolean {
        val intent = found[app]?.takeUnless { isFromElsewhere(app) }?.let { app.launchIntent(context.packageManager, it) }
        return try {
            context.startActivity(intent ?: app.storePage ?: return false)
            true
        } catch (_: RuntimeException) {
            false // No Play Store on this phone
        }
    }

    Bands(Essential.entries) { bands ->
        Box(
            Modifier.fillMaxWidth().height(bands.horizon)
                .padding(start = 24.dp, top = bands.top + 8.dp, end = 24.dp, bottom = 34.dp).fading(),
            Alignment.BottomCenter,
        ) { Words(stringResource(R.string.headline), Type.headline.copy(textAlign = TextAlign.Center), smallest = 20.sp) }
        val missing = stringResource(R.string.not_installed)
        val absent = stringResource(R.string.not_here)
        val outdated = stringResource(R.string.no_updates)
        Rings(bands, ::open, note = { app ->
            when {
                found[app] == null -> if (app.storePage != null) missing else absent
                isFromElsewhere(app) -> outdated
                else -> null
            }
        })
        Foot(bands) { Pill(stringResource(R.string.lock_this_phone), onLock, isFilled = true, on = LocalLight.current.sun) }
    }
}

/** What has to be done while Settings and the Play Store can still be opened. */
@Composable
private fun Checklist(lockdown: Lockdown, onGuardian: () -> Unit, onShowKey: () -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var leaving by remember { mutableStateOf(false) }

    Page(stringResource(R.string.before_locking), onBack, stringResource(R.string.show_key), onShowKey) {
        CHECKLIST.forEach { (what, why) ->
            Words(stringResource(what), Type.strong, Modifier.padding(top = 20.dp, bottom = 1.dp))
            Words(stringResource(why), Type.text)
        }
        FlowRow(Modifier.padding(top = 28.dp), Arrangement.spacedBy(10.dp), Arrangement.spacedBy(10.dp)) {
            Pill(stringResource(if (lockdown.guardian != null) R.string.wipe_protection_on else R.string.wipe_protection), onGuardian)
            Pill(
                stringResource(if (leaving) R.string.remove_confirm else R.string.remove),
                onClick = {
                    if (leaving) {
                        lockdown.resign()
                        context.startActivity(Intent(Intent.ACTION_DELETE, "package:${context.packageName}".toUri()))
                    }
                    leaving = !leaving
                },
            )
        }
    }
}

private val CHECKLIST = listOf(
    R.string.sign_in to R.string.sign_in_why,
    R.string.pair to R.string.pair_why,
    R.string.updates to R.string.updates_why,
    R.string.alarm to R.string.alarm_why,
)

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

    Page(stringResource(R.string.wipe_protection), onBack, stringResource(R.string.save), ::save) {
        Paragraph(stringResource(R.string.guardian), Modifier.padding(top = 12.dp))
        Field(
            account, stringResource(R.string.guardian_field),
            KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            Modifier.padding(top = 22.dp), focus = false, input = digits, onDone = ::save,
        ) {
            Paragraph(stringResource(R.string.guardian_warning), Modifier.padding(top = 14.dp), problem?.let { stringResource(it) })
        }
    }
}

private const val ACCOUNT_ID_LENGTH = 21

private val digits = InputTransformation {
    val clean = asCharSequence().filter { it in '0'..'9' }.take(ACCOUNT_ID_LENGTH)
    if (clean.length != length) replace(0, length, clean)
}

/** Even with animations switched off in Android, holding has to take its time, or a mere tap would lock the phone. */
private object RealTime : MotionDurationScale {
    override val scaleFactor = 1f
}

/** The key, once. Holding the sun makes it set, and with the night comes the lock. */
@Composable
private fun ShowKey(lockdown: Lockdown, key: String, onLocked: () -> Unit, onBack: () -> Unit) {
    val scene = LocalScene.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var locking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    fun sunset(millis: Int) = scope.launch(RealTime) {
        scene.isEvening = true
        scene.night.animateTo(1f, tween(millis, easing = LinearEasing))
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        locking = true
    }

    fun goBack() {
        if (!locking && scene.night.value == 0f) onBack()
    }

    BackHandler(onBack = ::goBack)
    if (locking) LaunchedEffect(Unit) {
        try {
            withContext(Dispatchers.Default) { lockdown.lock(key) }
            onLocked()
        } catch (e: RuntimeException) {
            problem = e.message ?: e.javaClass.simpleName
            locking = false
            scene.night.animateTo(0f)
        }
    }

    Page(
        stringResource(R.string.your_key), ::goBack, stringResource(R.string.hold_to_lock),
        actionModifier = Modifier
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (locking) return@detectTapGestures
                    val sunset = sunset(millis = 2_200)
                    tryAwaitRelease()
                    if (scene.night.value < 1f) {
                        sunset.cancel()
                        scope.launch { scene.night.animateTo(0f, tween(500)) }
                    }
                })
            }
            .semantics {
                role = Role.Button
                onClick { sunset(millis = 600); true }
            },
    ) {
        // Read out one by one
        KeyPlaces(key, Modifier.padding(top = 16.dp).clearAndSetSemantics { contentDescription = key.toList().joinToString(" ") })
        val text = problem?.let { stringResource(R.string.refused, it) } ?: stringResource(R.string.key_explained)
        Paragraph(text, Modifier.padding(top = 18.dp))
    }
    if (locking) Box(Modifier.fillMaxSize(), Alignment.Center) { Words(stringResource(R.string.locking), Type.action) }
}
