package dev.bene.litephone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.AlarmClock
import androidx.core.content.edit
import androidx.core.net.toUri
import java.text.Collator

/**
 * An app that can be allowed. The [id] of an [Essential] is its name, because which app does the job may change until
 * the phone is locked. For all others it is the package.
 */
data class App(val id: String, val name: String, val packageName: String) {
    val essential: Essential? get() = Essential.entries.find { it.name == id }

    /**
     * Opens the app. Looked up every time: apps rename their start screen in updates, and Signal does
     * whenever its icon is changed.
     */
    fun launchIntent(pm: PackageManager): Intent? {
        val intent = when {
            essential == Essential.Contacts -> contactsIntent.setPackage(packageName)
            // Where one app is both phone and contacts, its icon may open either.
            essential == Essential.Phone && pm.contactsApp() == packageName -> Intent(Intent.ACTION_DIAL).setPackage(packageName)
            else -> pm.getLaunchIntentForPackage(packageName)
        }
        return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }

    /** Where to get the app if it is missing. */
    val storePage: Intent get() = Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())
}

/** The apps of this phone, and which of them are [chosen] to stay when it is locked. */
class Apps(private val context: Context) {
    private val pm = context.packageManager
    private val store = context.getSharedPreferences("apps", Context.MODE_PRIVATE)

    /** Whether anybody has chosen yet, or the five are only a suggestion. */
    val isDecided: Boolean get() = store.contains(CHOSEN)

    /**
     * In the order of the home screen, and without what has been uninstalled since. Signal and WhatsApp stay in even if
     * they are missing, so that one can get them. Unlocking the phone does not forget the choice.
     */
    var chosen: List<App>
        get() = lookUp(store.getString(CHOSEN, null)?.split('\n').orEmpty()).ifEmpty { lookUp(five) }
        set(apps) = store.edit { putString(CHOSEN, apps.joinToString("\n") { it.id }) }

    /** Everything there is to choose from: the five first, then all others with an icon by name. */
    fun all(): List<App> {
        val withIcon = pm.queryIntentActivities(launcherIntent, 0).map { it.activityInfo.packageName }.toSet() - context.packageName
        val (essentials, others) = lookUp(five + withIcon).partition { it.essential != null }
        return essentials + others.sortedWith(compareBy(Collator.getInstance()) { it.name })
    }

    fun isInstalled(app: App): Boolean = try {
        pm.getApplicationInfo(app.packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Whether it rings in the morning. */
    fun isAlarmClock(app: App) = pm.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS).setPackage(app.packageName), 0).isNotEmpty()

    private fun lookUp(ids: List<String>): List<App> {
        val essentials = Essential.entries.mapNotNull { app ->
            app.packageName(context)?.let { App(app.name, context.getString(app.label), it) }
        }
        // An app that was chosen by its package may by now be the one for calls or messages.
        return ids.mapNotNull { id -> essentials.find { it.id == id } ?: essentials.find { it.packageName == id } ?: other(id) }.distinct()
    }

    /** Android allows whole packages, not single icons. If there are several, the first is the one that opens. */
    private fun other(packageName: String): App? =
        pm.queryIntentActivities(launcherIntent.setPackage(packageName), 0).firstOrNull()
            ?.let { App(packageName, it.loadLabel(pm).toString().trim(), packageName) }

    companion object {
        /** So many fit on the home screen without scrolling, and are still easy to read and to hit. */
        const val MOST = 16

        private const val CHOSEN = "chosen"
        private val five = Essential.entries.map { it.name }
        private val launcherIntent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    }
}
