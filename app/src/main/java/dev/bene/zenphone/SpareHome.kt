package dev.bene.zenphone

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import androidx.core.content.edit

/**
 * Stands in for the home screen for ten minutes after a crash. A locked phone has no other launcher and
 * cannot be given a repaired one, so whatever went wrong, it has to be able to make a call and to be
 * unlocked. Plain on purpose: nothing in here should be able to fail.
 */
class SpareHome(private val context: Context) {
    private val store = context.createDeviceProtectedStorageContext().getSharedPreferences("crash", Context.MODE_PRIVATE)

    val isNeeded: Boolean get() = System.currentTimeMillis() - store.getLong(TIME, 0) in 0..600_000

    /** Remembers when this process crashes. */
    fun watch() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        if (before is Recorder) return
        Thread.setDefaultUncaughtExceptionHandler(Recorder { thread, error ->
            store.edit(commit = true) { putLong(TIME, System.currentTimeMillis()) }
            before?.uncaughtException(thread, error)
        })
    }

    fun view(apps: List<App>, onOpen: (App) -> Unit, onKey: (typed: String, say: (Int) -> Unit) -> Unit): View {
        val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun button(label: String, onClick: () -> Unit) =
            column.addView(Button(context).apply { text = label; setOnClickListener { onClick() } })

        apps.forEach { app -> button(app.name) { onOpen(app) } }
        val key = EditText(context).apply { setHint(R.string.key) }
        column.addView(key)
        button(context.getString(R.string.unlock)) { onKey(key.text.toString()) { key.error = context.getString(it) } }
        return ScrollView(context).apply { fitsSystemWindows = true; addView(column) }
    }

    /** The same during a focus, when there is only the time. */
    fun clock(onHelp: () -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        addView(TextClock(context).apply { textSize = 80f; gravity = Gravity.CENTER })
        addView(Button(context).apply { setText(R.string.emergency_call); setOnClickListener { onHelp() } })
    }

    private class Recorder(handler: Thread.UncaughtExceptionHandler) : Thread.UncaughtExceptionHandler by handler

    private companion object {
        const val TIME = "time"
    }
}
