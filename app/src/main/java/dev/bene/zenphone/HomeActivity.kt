package dev.bene.zenphone

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserManager
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.bene.zenphone.ui.FocusPanel
import dev.bene.zenphone.ui.Home
import dev.bene.zenphone.ui.KeyPanel
import dev.bene.zenphone.ui.Pages
import dev.bene.zenphone.ui.Sky
import dev.bene.zenphone.ui.TimerPanel
import dev.bene.zenphone.ui.WifiPanel
import dev.bene.zenphone.ui.switchOffTorch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The launcher. Switched off in the manifest until the phone is locked. */
class HomeActivity : ComponentActivity() {
    private enum class Panel { Home, Wifi, Key, Timer, Focus }

    private val lockdown by lazy { Lockdown(this) }
    private val focus get() = lockdown.focus
    private val calls by lazy { Calls(this) }
    private var panel by mutableStateOf(Panel.Home)

    /** How much of a focus has passed, from 0 to 1. Null without one. */
    private var passed by mutableStateOf<Float?>(null)
    private var watch: Job? = null

    /** Whether there is a call for help, or one back. */
    private var isCalling by mutableStateOf(false)

    /** When it began, and until when one may begin, as [SystemClock.elapsedRealtime] counts */
    private var callSince = 0L
    private var helpUntil = 0L

    /**
     * There is no lock screen during a focus. But after a restart, Android still keeps it in front, where nobody can see it,
     * and no touch would get through to the clock.
     */
    private var isBeforeLockScreen = false
        set(value) {
            if (field != value) setShowWhenLocked(value)
            field = value
        }
    private var isUnlocking = false
    private var isSpare = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!lockdown.isLocked) {
            // Only closing would not do: Android would start its launcher again, forever.
            lockdown.finishUnlocking()
            return finish()
        }
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        lifecycleScope.launch(Dispatchers.Default) { settle() }
        val apps = lockdown.apps
        val spare = SpareHome(this)
        if (spare.isNeeded) {
            isSpare = true
            return setContentView(if (focus.isOn) spare.clock(onHelp = ::callForHelp) else {
                spare.view(apps, onOpen = { open(it) }, onKey = { typed, say ->
                    say(R.string.unlocking)
                    lifecycleScope.launch { say(tryKey(typed)) }
                })
            })
        }
        spare.watch()
        if (focus.isOn) {
            passed = focus.passed
            panel = Panel.Focus
        }
        setContent {
            BackHandler(onBack = ::goHome)
            Sky(passed) {
                Pages(panel) { shown ->
                    when (shown) {
                        Panel.Home -> Home(
                            apps, ::open, onWifi = { panel = Panel.Wifi }, onFocus = { panel = Panel.Timer }, onKey = { panel = Panel.Key },
                        )
                        Panel.Wifi -> WifiPanel(onBack = ::goHome)
                        Panel.Key -> KeyPanel(::tryKey, onBack = ::goHome)
                        Panel.Timer -> TimerPanel(focus.lastMinutes, ::startFocus, onBack = ::goHome)
                        Panel.Focus -> FocusPanel(remember { focus.end }, isCalling, ::callForHelp)
                    }
                }
            }
        }
    }

    /** Puts in place whatever a restart has left behind of a focus, and waits until older versions of Android have calmed down. */
    private suspend fun settle() {
        val users = getSystemService(UserManager::class.java)
        val isStarting = Build.VERSION.SDK_INT < 33 && !users.isUserUnlocked
        lockdown.settle(isStarting)
        if (!isStarting) return
        while (!users.isUserUnlocked) delay(1_000)
        delay(20_000)
        lockdown.settle(isStarting = false)
    }

    /** Whoever comes back once the spare screen has had its time gets the real one again. */
    override fun onStart() {
        super.onStart()
        if (isSpare && !isUnlocking && !SpareHome(this).isNeeded) recreate()
        watchFocus(isHidden = false)
    }

    override fun onStop() {
        super.onStop()
        watchFocus(isHidden = true)
    }

    /** The manifest already asks for lock task mode. This is for the case that it ever ended. */
    override fun onResume() {
        super.onResume()
        val isFree = getSystemService(ActivityManager::class.java).lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
        if (isFree && getSystemService(DevicePolicyManager::class.java).isLockTaskPermitted(packageName)) startLockTask()
    }

    /** The home button, pressed at home. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        goHome()
    }

    private fun goHome() {
        // Or it would no longer say not to switch the phone off.
        if (!isUnlocking && panel != Panel.Focus) panel = Panel.Home
    }

    /** From now on there is nothing but the time. Returns what is in the way, if anything is. */
    private suspend fun startFocus(minutes: Int): Int? {
        if (!calls.isQuiet) return R.string.end_call_first
        switchOffTorch(this)
        withContext(Dispatchers.Default) { lockdown.focus(minutes) }
        watchFocus(isHidden = false)
        return null
    }

    /**
     * Keeps the light in step with a focus, and opens the phone again when it is over.
     *
     * Whatever hides the clock until then is there to call for help, be it from here, from the power menu or by pressing
     * the power button five times. So the app that shows the call has to open too.
     */
    private fun watchFocus(isHidden: Boolean) {
        val power = getSystemService(PowerManager::class.java)
        val users = getSystemService(UserManager::class.java)
        watch?.cancel()
        watch = lifecycleScope.launch {
            while (focus.isOn) {
                passed = focus.passed
                panel = Panel.Focus
                isBeforeLockScreen = !users.isUserUnlocked

                val now = SystemClock.elapsedRealtime()
                if (isHidden && power.isInteractive) helpUntil = now + 10_000 // Some of them are gone before the call is there.
                withContext(Dispatchers.Default) {
                    lockdown.allowCalls(now < helpUntil)
                    if (now < helpUntil && calls.isOnPhone) lockdown.expectCallBack()
                }
                val wasCalling = isCalling
                isCalling = focus.hasCalledForHelp && calls.isThere
                if (isCalling && !wasCalling) callSince = now
                // More than once, as the phone app hears of a call a little later, and only then comes to the front.
                if (isCalling && now - callSince < 3_000) calls.show()
                // Otherwise the phone app could stay open.
                if (wasCalling && !isCalling && isHidden) startActivity(Intent(this@HomeActivity, HomeActivity::class.java))
                delay(if (isHidden || isCalling) 500 else (focus.length / 3_000).coerceIn(40, 1_000))
            }
            if (focus.exists) withContext(Dispatchers.Default) { lockdown.settle() }
            if (isSpare && passed != null) recreate()
            if (panel == Panel.Focus) panel = Panel.Home
            passed = null
            isCalling = false
            isBeforeLockScreen = false
        }
    }

    /** Opens the emergency dialer, or the call if there already is one. */
    private fun callForHelp() {
        if (isCalling) calls.show() else SystemParts(this).emergencyDialers().any {
            try {
                startActivity(it)
                true
            } catch (_: RuntimeException) {
                false // On to the next one
            }
        }
    }

    /** During a focus there is nothing to hear, and the volume would only cover the clock. A call for help needs it. */
    override fun onKeyDown(key: Int, event: KeyEvent?): Boolean =
        passed != null && !isCalling && key in volumeKeys || super.onKeyDown(key, event)

    /** Opens an app. False if there is nothing to open. */
    private fun open(app: App): Boolean {
        val intent = app.launchIntent(packageManager) ?: return false
        return try {
            // Its own hill has just filled the screen. Another movement on top would only be in the way.
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
            true
        } catch (_: RuntimeException) {
            false // Being updated at this very moment
        }
    }

    /** Unlocks the phone if it can. Returns what to say about it. */
    private suspend fun tryKey(typed: String): Int {
        if (lockdown.needsCharger) return R.string.charge_first
        isUnlocking = true
        val isRight = withContext(Dispatchers.Default) { lockdown.unlock(typed) }
        isUnlocking = false
        if (!isRight) return R.string.wrong_key
        // The phone is about to restart. If it cannot, because of a call, this leads to the launcher from before.
        startActivity(SystemParts.homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
        return R.string.unlocking
    }

    private companion object {
        val volumeKeys = setOf(KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE)
    }
}
