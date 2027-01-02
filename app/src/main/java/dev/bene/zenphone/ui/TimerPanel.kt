package dev.bene.zenphone.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toOffset
import dev.bene.zenphone.Countdown
import dev.bene.zenphone.R
import java.util.Date
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Where a focus begins. Turning the sun sets how long it takes, and the sky shows the light there will be at its end.
 * Holding the sun makes it set, and then [onStart] gets the minutes. It returns what is in the way, if anything is.
 */
@Composable
fun TimerPanel(lastMinutes: Int, onStart: suspend (minutes: Int) -> Int?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scene = LocalScene.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val now by broadcastValue(Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) { System.currentTimeMillis() }
    val alarm by broadcastValue(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED) {
        context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime
    }
    val minutes by remember { derivedStateOf { scene.wound.value.roundToInt().coerceIn(1, Timer.STEPS) * Timer.MINUTES } }
    var isTurning by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }

    suspend fun wind(steps: Float, velocity: Float = 0f) =
        scene.wound.animateTo(steps.roundToInt().coerceIn(1, Timer.STEPS).toFloat(), spring(stiffness = 120f), velocity)

    val sunset = rememberSunset {
        scope.launch {
            problem = onStart(minutes)
            if (problem != null) scene.night.animateTo(0f, tween(500))
        }
    }
    LaunchedEffect(Unit) {
        scene.wound.snapTo(0f)
        launch { wind(lastMinutes / Timer.MINUTES.toFloat()) }
        snapshotFlow { minutes }.drop(1).collect { if (isTurning) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    }
    LaunchedEffect(minutes) { scene.ahead = minutes.toFloat() }
    DisposableEffect(Unit) { onDispose { scene.ahead = 0f } }

    val end = Countdown.end(minutes, now)
    val until = stringResource(R.string.until, time(context, end))
    val length = spoken(context, minutes)
    val start = stringResource(R.string.hold_to_start)
    Page(
        stringResource(R.string.focus), onBack, start,
        actionModifier = Modifier
            .pointerInput(Unit) {
                val center = size.center.toOffset()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    problem = null
                    sunset.begin()
                    // Whoever moves the finger wants to turn the sun, and not to start.
                    val start = awaitTouchSlopOrCancellation(down.id) { finger, _ -> finger.consume() }
                    sunset.cancel()
                    if (start == null || scene.night.value == 1f) return@awaitEachGesture

                    isTurning = true
                    val tracker = VelocityTracker()
                    var place = start.position - center
                    var wound = scene.wound.value
                    do {
                        val finger = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                        tracker.addPointerInputChange(finger)
                        if (finger.pressed) {
                            wound = (wound + Timer.steps(place, finger.position - center)).coerceIn(1f, Timer.STEPS.toFloat())
                            place = finger.position - center
                            scope.launch { scene.wound.snapTo(wound) }
                        }
                        finger.consume()
                    } while (finger.pressed)
                    val speed = Timer.speed(place, tracker.calculateVelocity())
                    scope.launch {
                        wind(exponentialDecay<Float>(1.6f).calculateTargetValue(wound, speed), speed)
                        isTurning = false
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = start
                stateDescription = "$length, $until"
                progressBarRangeInfo = ProgressBarRangeInfo(
                    minutes.toFloat(), Timer.MINUTES.toFloat()..(Timer.STEPS * Timer.MINUTES).toFloat(), Timer.STEPS - 2,
                )
                setProgress { scope.launch { wind(it / Timer.MINUTES) }; true }
                onClick { sunset.begin(millis = 600); true }
            },
        rays = true,
        above = { size ->
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).clearAndSetSemantics { contentDescription = "$length, $until" },
                Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally,
            ) {
                Length(minutes, size)
                Words(until, Type.strong)
                val isMissed = alarm.let { it != null && it > now && it < end }
                Words(
                    if (isMissed) stringResource(R.string.alarm_silent, time(context, alarm ?: 0)) else "",
                    Type.text.copy(textAlign = TextAlign.Center), maxLines = 1, smallest = 12.sp,
                )
            }
        },
    ) {
        Paragraph(stringResource(R.string.focus_hint), Modifier.padding(top = 12.dp), problem?.let { stringResource(it) })
    }
}

/** So many minutes, with numbers of this [size] and much smaller units: 45 min, 1 h, 1 h 30. */
@Composable
private fun Length(minutes: Int, size: Dp) = Row(horizontalArrangement = Arrangement.spacedBy(size * .09f), verticalAlignment = Alignment.Bottom) {
    val large = Type.clock.copy(fontSize = with(LocalDensity.current) { size.toSp() })
    val small = size * .36f
    val unit = Type.action.copy(fontSize = with(LocalDensity.current) { small.toSp() })
    val (hours, rest) = minutes / 60 to minutes % 60
    if (hours > 0) {
        Words("$hours", large, Modifier.justCapitals(size), maxLines = 1)
        Words("h", unit, Modifier.justCapitals(small), maxLines = 1)
    }
    if (rest > 0) Words(if (hours > 0) "%02d".format(rest) else "$rest", large, Modifier.justCapitals(size), maxLines = 1)
    if (hours == 0) Words("min", unit, Modifier.justCapitals(small), maxLines = 1)
}

/** 1 hour, 30 minutes */
private fun spoken(context: Context, minutes: Int): String {
    val parts = listOf(minutes / 60 to MeasureUnit.HOUR, minutes % 60 to MeasureUnit.MINUTE).filter { it.first > 0 }
    val format = MeasureFormat.getInstance(context.resources.configuration.locales[0], MeasureFormat.FormatWidth.WIDE)
    return format.formatMeasures(*parts.map { Measure(it.first, it.second) }.toTypedArray())
}

/** As people write it here, with am or pm if they do not count to 24. */
fun time(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))
