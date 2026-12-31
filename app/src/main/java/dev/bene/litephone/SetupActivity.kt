package dev.bene.litephone

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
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
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent { Setup(lockdown, visit, onLocked = ::goHome) }
    }

    override fun onResume() {
        super.onResume()
        visit++
    }

    private fun goHome() {
        // Without a movement: one screen ends in the dark, the other begins in it.
        startActivity(SystemParts.homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        finishAndRemoveTask()
    }
}
