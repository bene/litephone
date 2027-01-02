package dev.bene.zenphone

import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import dev.bene.zenphone.ui.Home
import dev.bene.zenphone.ui.KeyPanel
import dev.bene.zenphone.ui.Pages
import dev.bene.zenphone.ui.Sky
import dev.bene.zenphone.ui.WifiPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The launcher. Switched off in the manifest until the phone is locked. */
class HomeActivity : ComponentActivity() {
    private enum class Panel { Home, Wifi, Key }

    private val lockdown by lazy { Lockdown(this) }
    private var panel by mutableStateOf(Panel.Home)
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
            val view = spare.view(apps, onOpen = { open(it) }, onKey = { typed, say ->
                say(R.string.unlocking)
                lifecycleScope.launch { say(tryKey(typed)) }
            })
            isSpare = true
            return setContentView(view)
        }
        spare.watch()
        setContent {
            BackHandler(onBack = ::goHome)
            Sky {
                Pages(panel) { shown ->
                    when (shown) {
                        Panel.Home -> Home(apps, ::open, onWifi = { panel = Panel.Wifi }, onKey = { panel = Panel.Key })
                        Panel.Wifi -> WifiPanel(onBack = ::goHome)
                        Panel.Key -> KeyPanel(::tryKey, onBack = ::goHome)
                    }
                }
            }
        }
    }

    /** Waits until older versions of Android have calmed down after a restart. */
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
        if (!isUnlocking) panel = Panel.Home
    }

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
}
