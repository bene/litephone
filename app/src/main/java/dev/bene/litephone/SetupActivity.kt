package dev.bene.litephone

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.bene.litephone.ui.Setup

/** What the Litephone icon opens while the phone is not locked. */
class SetupActivity : ComponentActivity() {
    private var visit by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lockdown = Lockdown(this)
        if (lockdown.isLocked) {
            lockdown.enforce()
            return goHome()
        }
        enableEdgeToEdge()
        setContent { Setup(lockdown, visit, onLocked = ::goHome) }
    }

    override fun onResume() {
        super.onResume()
        visit++
    }

    private fun goHome() {
        startActivity(SystemParts.homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finishAndRemoveTask()
    }
}
