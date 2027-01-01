package dev.bene.litephone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony
import android.telecom.TelecomManager
import androidx.annotation.StringRes

/** The five apps that are chosen to begin with, in the order they appear on the home screen. */
enum class Essential(@param:StringRes val label: Int) {
    Phone(R.string.phone),
    Messages(R.string.messages),
    Contacts(R.string.contacts),
    Signal(R.string.signal),
    WhatsApp(R.string.whatsapp);

    /** The app this phone uses for it, or null if there is none. Signal and WhatsApp may still have to be installed. */
    fun packageName(context: Context): String? = when (this) {
        Phone -> context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
        Messages -> Telephony.Sms.getDefaultSmsPackage(context)
        Contacts -> context.packageManager.contactsApp()
        Signal -> "org.thoughtcrime.securesms"
        WhatsApp -> "com.whatsapp"
    }
}

val contactsIntent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS)

fun PackageManager.contactsApp(): String? {
    val all = queryIntentActivities(contactsIntent, 0).map { it.activityInfo.packageName }
    // With several contacts apps and no favourite, Android answers with its own "open with" screen.
    return resolveActivity(contactsIntent, 0)?.activityInfo?.packageName?.takeIf { it in all } ?: all.firstOrNull()
}
