package dev.bene.zenphone.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Holding the sun of a page makes it set. With the night comes what cannot be taken back. */
class Sunset(
    private val scene: Scene, private val scope: CoroutineScope, private val haptics: HapticFeedback, private val onNight: () -> Unit,
) {
    private var setting: Job? = null

    fun begin(millis: Int = 2_200) {
        setting?.cancel()
        setting = scope.launch(RealTime) {
            scene.isEvening = true
            scene.night.animateTo(1f, tween(millis, easing = LinearEasing))
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onNight()
        }
    }

    /** Whoever lets go too early gets the sun back. */
    fun cancel() {
        if (scene.night.value == 1f) return
        setting?.cancel()
        scope.launch { scene.night.animateTo(0f, tween(500)) }
    }

    /** Even with animations switched off in Android, holding has to take its time, or a mere tap would do. */
    private object RealTime : MotionDurationScale {
        override val scaleFactor = 1f
    }
}

@Composable
fun rememberSunset(onNight: () -> Unit): Sunset {
    val scene = LocalScene.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val night by rememberUpdatedState(onNight)
    return remember(scene, haptics, scope) { Sunset(scene, scope, haptics) { night() } }
}
