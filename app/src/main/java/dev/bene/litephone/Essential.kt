package dev.bene.litephone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.annotation.StringRes
import androidx.core.net.toUri

/** The five apps, in the order they appear on the home screen. */
enum class Essential(@param:StringRes val label: Int) {
    Phone(R.string.phone),
    Messages(R.string.messages),
    Contacts(R.string.contacts),
    Signal(R.string.signal),
    WhatsApp(R.string.whatsapp);

    /** The app this phone uses for it, or null if there is none. */
    fun find(context: Context): String? = when (this) {
        Phone -> context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        Messages -> Telephony.Sms.getDefaultSmsPackage(context)
        Contacts -> context.packageManager.contactsApp()
        Signal -> SIGNAL.takeIf { context.packageManager.isInstalled(it) }
        WhatsApp -> WHATSAPP.takeIf { context.packageManager.isInstalled(it) }
    }

    /**
     * Opens the app. Looked up every time: apps rename their start screen in updates, and Signal does
     * whenever its icon is changed.
     */
    fun launchIntent(pm: PackageManager, packageName: String): Intent? {
        val intent = when {
            this == Contacts -> contactsIntent.setPackage(packageName)
            // Where one app is both phone and contacts, its icon may open either.
            this == Phone && pm.contactsApp() == packageName -> Intent(Intent.ACTION_DIAL).setPackage(packageName)
            else -> pm.getLaunchIntentForPackage(packageName)
        }
        return intent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
    }

    /** Where to get the app if it is missing. */
    val storePage: Intent?
        get() = when (this) {
            Signal -> SIGNAL
            WhatsApp -> WHATSAPP
            else -> null
        }?.let { Intent(Intent.ACTION_VIEW, "market://details?id=$it".toUri()) }
}

private const val SIGNAL = "org.thoughtcrime.securesms"
private const val WHATSAPP = "com.whatsapp"

private val contactsIntent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)

private fun PackageManager.contactsApp(): String? {
    val all = queryIntentActivities(contactsIntent, 0).map { it.activityInfo.packageName }
    // With several contacts apps and no favourite, Android answers with its own "open with" screen.
    return resolveActivity(contactsIntent, 0)?.activityInfo?.packageName?.takeIf { it in all } ?: all.firstOrNull()
}

private fun PackageManager.isInstalled(packageName: String): Boolean = try {
    getApplicationInfo(packageName, 0).enabled
} catch (_: PackageManager.NameNotFoundException) {
    false
}
