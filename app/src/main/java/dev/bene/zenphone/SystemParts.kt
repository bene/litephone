package dev.bene.zenphone

import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.media.RingtoneManager
import android.provider.Settings
import android.provider.Telephony
import android.service.voice.VoiceInteractionService
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView

/**
 * The parts of Android the chosen apps cannot do without. Which package does the job differs between phones
 * and Android versions, so they are looked up, and only among those that came with the phone.
 */
class SystemParts(private val context: Context) {
    private val pm = context.packageManager

    /**
     * System screens that may open while the phone is locked. None has a place on the home screen or leads
     * anywhere else.
     */
    fun screens(): Set<String> = buildSet {
        addAll(help()) // Has the call settings too
        addAll(calls()) // Calls come in whether Phone is on the home screen or not
        add("com.android.stk") // Questions from the SIM card
        addAll(gestures()) // Swiping home

        // "Open with", permission prompts, attachments, contacts to share, sharing between the apps, ringtones
        add("android")
        addAll(screensFor(Intent("android.content.pm.action.REQUEST_PERMISSIONS")))
        addAll(screensFor(Intent("android.provider.action.PICK_IMAGES")))
        addAll(screensFor(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")))
        addAll(screensFor(Intent("android.provider.action.PICK_CONTACTS")))
        addAll(screensFor(Intent(Intent.ACTION_CHOOSER)))
        addAll(screensFor(Intent(RingtoneManager.ACTION_RINGTONE_PICKER)))
    }

    /** All that has to open at any time: the emergency dialer, emergency alerts, the SOS gesture on the power button, medical info. */
    fun help(): Set<String> = buildSet {
        add("com.android.phone")
        dialers.forEach { addAll(screensFor(it)) }
        add("com.android.server.telecom") // Places every call that starts outside the phone app,
        addAll(screensFor(Intent("com.android.internal.telecom.action.CALL_TRAMPOLINE"))) // since Android 17 with this
        addAll(receiversOf(Intent("android.provider.Telephony.SMS_CB_RECEIVED")))
        addAll(screensFor(Intent("com.android.systemui.action.LAUNCH_EMERGENCY")))
        addAll(screensFor(Intent("android.telephony.action.EMERGENCY_ASSISTANCE")))
    }

    /**
     * The emergency dialers that can open right now, and first the one that the lock screen opens. There may be two, and
     * then Android has a setting for it. One of them may not run before the first unlock after a restart.
     */
    @SuppressLint("DiscouragedApi") // There is no other way to read it.
    fun emergencyDialers(): List<Intent> {
        val setting = context.resources.getIdentifier("config_emergency_dialer_package", "string", "android")
        val usual = if (setting == 0) null else context.getString(setting)
        return dialers.flatMap { pm.queryIntentActivities(it, PackageManager.MATCH_SYSTEM_ONLY) }.map { it.activityInfo }
            .distinctBy { it.name }.sortedByDescending { it.packageName == usual }
            .map { Intent(dialers.first()).setClassName(it.packageName, it.name) }
    }

    /** What shows a call. Some phones (Samsung) have an app for that, besides the dialer. */
    fun calls(): Set<String> = buildSet {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(::add)
        addAll(packages(servicesFor(Intent("android.telecom.InCallService"), PackageManager.GET_META_DATA)
            .filter { it.serviceInfo.metaData?.getBoolean("android.telecom.IN_CALL_SERVICE_UI") == true }))
    }

    /** Apps with an icon that have to keep working in the background, but may not open. */
    fun background(apps: Collection<String>): Set<String> = buildSet {
        // Updates. Signal and WhatsApp refuse to run once they are too old.
        add("com.android.vending")
        apps.forEach { app -> installerOf(app)?.let(::add) }
        add("com.google.android.gms") // Wakes Signal and WhatsApp when a message arrives
        Telephony.Sms.getDefaultSmsPackage(context)?.let(::add) // Nothing else keeps the text messages that arrive

        addAll(settings())
        WebView.getCurrentWebViewPackage()?.let { add(it.packageName) }
        addAll(screensFor(homeIntent)) // The launcher that came with the phone, should gestures() not have found it

        // Without their keyboard, screen reader or voice control, somebody may not be able to use the phone at all.
        context.getSystemService(InputMethodManager::class.java).enabledInputMethodList
            .filterNot(::isForDictation).forEach { add(it.packageName) }
        context.getSystemService(AccessibilityManager::class.java)
            .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .forEach { add(it.resolveInfo.serviceInfo.packageName) }
    }

    fun settings(): Set<String> = screensFor(Intent(Settings.ACTION_SETTINGS)).toSet()

    /** Up to Android 12, this can be the Google app. It is no keyboard, and the assistant would stay with it. */
    private fun isForDictation(method: InputMethodInfo) =
        method.subtypeCount > 0 && List(method.subtypeCount, method::getSubtypeAt).all { it.isAuxiliary }

    /** What may answer when somebody holds the power button, with or without an icon. */
    fun assistants(): Set<String> =
        packages(pm.queryIntentServices(Intent(VoiceInteractionService.SERVICE_INTERFACE), ANY)).toSet()

    fun installerOf(app: String): String? = try {
        pm.getInstallSourceInfo(app).installingPackageName
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun screensFor(intent: Intent) = packages(pm.queryIntentActivities(intent, ANY or PackageManager.MATCH_SYSTEM_ONLY))

    private fun receiversOf(intent: Intent) =
        packages(pm.queryBroadcastReceivers(intent, ANY or PackageManager.MATCH_SYSTEM_ONLY))

    /**
     * The launcher that came with the phone draws the gestures at the lower edge, and swiping home goes by way of its
     * recent apps. Holding does not keep them open, as lock task mode switches them off. On some Android versions a key
     * on a keyboard still opens them, but only allowed apps start from there. The launcher is found by this service,
     * because Settings counts as a home screen too.
     */
    fun gestures(): Set<String> = packages(servicesFor(Intent("android.intent.action.QUICKSTEP_SERVICE"))).toSet()

    private fun servicesFor(intent: Intent, more: Int = 0) =
        pm.queryIntentServices(intent, ANY or PackageManager.MATCH_SYSTEM_ONLY or more)

    private fun packages(found: List<ResolveInfo>) =
        found.map { (it.activityInfo ?: it.serviceInfo).packageName }

    companion object {
        /** Also what cannot run yet because the phone has not been unlocked since it started. */
        const val ANY = PackageManager.MATCH_DIRECT_BOOT_AWARE or PackageManager.MATCH_DIRECT_BOOT_UNAWARE

        /** How to ask for an emergency dialer in newer versions of Android, and in older ones */
        private val dialers = listOf("android.intent.action.DIAL_EMERGENCY", "com.android.phone.EmergencyDialer.DIAL").map(::Intent)

        val homeIntent: Intent get() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    }
}
