package dev.bene.zenphone

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlin.concurrent.thread

/**
 * A while in which the phone shows nothing but the time. This only counts it. What is shut meanwhile is up to [Lockdown],
 * and neither of them has a way to end it early.
 */
class Focus(private val context: Context) {
    /** Readable before the first unlock after a restart, as a restart does not end it. */
    private val store = context.createDeviceProtectedStorageContext().getSharedPreferences("focus", Context.MODE_PRIVATE)

    private var countdown: Countdown?
        get() = if (!exists) null else {
            Countdown(store.getLong(LENGTH, 0), store.getLong(END, 0), store.getLong(STOP, 0), store.getInt(START, 0))
        }
        set(value) = store.edit(commit = true) {
            if (value == null) listOf(LENGTH, END, STOP, START, HELP).forEach(::remove) else {
                putLong(LENGTH, value.length)
                putLong(END, value.end)
                putLong(STOP, value.stop)
                putInt(START, value.start)
            }
        }

    /** Whether there is one that has not been put away yet, be it over or not. */
    val exists: Boolean get() = store.contains(LENGTH)

    val isOn: Boolean get() = left > 0

    /** How much of it is left, in milliseconds. */
    val left: Long
        get() {
            val now = now()
            val counted = countdown ?: return 0
            return counted.since(now).also { if (it != counted) countdown = it }.left(now)
        }

    /** How long it takes in all, in milliseconds. */
    val length: Long get() = countdown?.length ?: 0

    /** From 0 at the beginning to 1 at the end. */
    val passed: Float get() = countdown?.let { 1 - left / it.length.toFloat() } ?: 1f

    /** When it is over, as the clock will show it: with a full minute. */
    val end: Long get() = (System.currentTimeMillis() + left + 30_000) / 60_000 * 60_000

    /** How many minutes the last one was to take. */
    val lastMinutes: Int get() = store.getInt(MINUTES, 30)

    /** Whether somebody has called for help since it began. Whoever does that has to be within reach afterwards. */
    var hasCalledForHelp: Boolean
        get() = store.getBoolean(HELP, false)
        set(value) = store.edit(commit = true) { putBoolean(HELP, value) }

    fun begin(minutes: Int) {
        store.edit { putInt(MINUTES, minutes); remove(HELP) }
        countdown = Countdown.of(minutes, now())
    }

    /** Only when everything is open again, or a phone that restarts in between would stay shut. */
    fun putAway() {
        check(!isOn) { "It is not over" }
        countdown = null
    }

    /** Has Android call [TimeUp], even if the phone sleeps then. Needed again after a restart. */
    fun setAlarm() = context.getSystemService(AlarmManager::class.java).setExactAndAllowWhileIdle(
        AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + left,
        PendingIntent.getBroadcast(context, 0, Intent(context, TimeUp::class.java), PendingIntent.FLAG_IMMUTABLE),
    )

    private fun now() = Now(
        System.currentTimeMillis(), SystemClock.elapsedRealtime(),
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
    )

    private companion object {
        const val LENGTH = "length"
        const val END = "end"
        const val STOP = "stop"
        const val START = "start"
        const val HELP = "help"
        const val MINUTES = "minutes"
    }
}

/** What the clocks of the phone say: the [date], and how long it has been [on] since it was started for the nth time. */
data class Now(val date: Long, val on: Long, val start: Int)

/**
 * So much time, in milliseconds. It is over when the date is [end], and no later than when the phone has been on for
 * [stop] since its nth [start]. Nobody can change that second clock, but it begins again with every start.
 */
data class Countdown(val length: Long, val end: Long, val stop: Long, val start: Int) {
    /** Never more than was agreed on, whatever happens to the clocks. */
    fun left(now: Now): Long = minOf(end - now.date, stop - now.on).coerceIn(0, length)

    /** After a restart, only the date tells how long the phone was off. Should that be lost as well, it all begins again. */
    fun since(now: Now): Countdown =
        if (now.start == start) this else copy(stop = now.on + (end - now.date).coerceIn(0, length), start = now.start)

    companion object {
        fun of(minutes: Int, now: Now): Countdown {
            val length = end(minutes, now.date) - now.date
            return Countdown(length, now.date + length, now.on + length, now.start)
        }

        /** With a full minute, as the clock shows no seconds: 45 minutes from 14:20 is 15:05. */
        fun end(minutes: Int, from: Long): Long = (from / MINUTE + minutes) * MINUTE

        private const val MINUTE = 60_000L
    }
}

/** Opens the phone again when a [Focus] is over, also while nobody is looking. */
class TimeUp : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        thread {
            Lockdown(context).settle()
            result.finish()
        }
    }
}
