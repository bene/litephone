package dev.bene.zenphone

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.telecom.TelecomManager

/** What the home screen has to know about calls during a focus, as no notification tells anyone about them. */
@SuppressLint("MissingPermission") // install.sh grants it
class Calls(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val telecom = context.getSystemService(TelecomManager::class.java)

    /** Whether somebody is on the phone, or waits for the other side to pick up. */
    val isOnPhone: Boolean get() = audio.mode == AudioManager.MODE_IN_CALL

    /** Whether there is no call in any app, and nothing rings. */
    val isQuiet: Boolean get() = audio.mode == AudioManager.MODE_NORMAL

    /** Whether there is a call, even if it only rings so far. */
    val isThere: Boolean
        get() = try {
            telecom?.isInCall == true
        } catch (_: SecurityException) {
            false
        }

    fun show() = try {
        telecom?.showInCallScreen(false)
    } catch (_: SecurityException) {
        null // The call goes on without it.
    }
}
