package dev.bene.zenphone

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.app.admin.FactoryResetProtectionPolicy
import android.app.admin.SystemUpdatePolicy
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import android.provider.Settings
import android.provider.Telephony
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Turns the phone into a dumb phone, and back. ZenPhone is the device owner, so it is Android that
 * enforces all of this, in three layers that each hold without the others:
 *
 * 1. Lock task mode. Nothing but the chosen apps and the system screens they need can open.
 * 2. Every other app is hidden, as if it were not installed. Its data stays.
 * 3. The ways around the first two are closed: safe mode, USB debugging, resets, second users, APKs.
 */
class Lockdown(private val context: Context) {
    private val pm = context.packageManager
    private val dpm = context.getSystemService(DevicePolicyManager::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val admin = ComponentName(context, Admin::class.java)
    private val home = ComponentName(context, HomeActivity::class.java)
    private val setup = ComponentName(context, SetupActivity::class.java)
    private val parts = SystemParts(context)
    val focus = Focus(context)

    /** Readable before the first unlock after a restart, when the home screen is already running. */
    private val store = context.createDeviceProtectedStorageContext().getSharedPreferences("lock", Context.MODE_PRIVATE)

    val isOwner: Boolean get() = dpm.isDeviceOwnerApp(context.packageName)
    val isLocked: Boolean get() = store.contains(HASH)

    /** What is on the home screen: fixed when the phone is locked, so changing defaults changes nothing. */
    val apps: List<App>
        get() = List(store.getInt(COUNT, 0)) { place ->
            fun stored(what: String) = store.getString(what + place, null).orEmpty()
            App(stored(ID), stored(NAME), stored(PACKAGE))
        }

    /** Locks the phone, and leaves nothing but these [apps]. Only [key] opens it again. */
    fun lock(key: String, apps: List<App>): Unit = synchronized(turn) {
        check(isOwner) { "Not the device owner" }
        check(apps.isNotEmpty()) { "No apps" }
        val salt = Key.salt()
        store.edit(commit = true) {
            putInt(COUNT, apps.size)
            apps.forEachIndexed { place, app ->
                putString(ID + place, app.id)
                putString(NAME + place, app.name)
                putString(PACKAGE + place, app.packageName)
            }
            putString(SALT, salt.encoded())
            putString(HASH, Key.hash(key, salt).encoded())
        }
        try {
            enforce()
        } catch (e: RuntimeException) {
            // Better an open phone than half a lock.
            store.edit(commit = true) { clear() }
            lift()
            throw e
        }
    }

    /**
     * Lifts the lock if [typed] is the key, and says whether it was. Then the phone restarts. That ends lock task
     * mode for certain, and apps that were hidden set their alarms again, which they only do after a restart.
     */
    fun unlock(typed: String): Boolean = synchronized(turn) {
        if (focus.isOn) return false
        val salt = store.getString(SALT, null)?.decoded() ?: return false
        val hash = store.getString(HASH, null)?.decoded() ?: return false
        if (!MessageDigest.isEqual(hash, Key.hash(Key.clean(typed), salt))) return false
        lift()
        attempt("guardian") { dpm.setFactoryResetProtectionPolicy(admin, null) }
        // Last, so that a phone switched off halfway through is still locked and still has its key.
        store.edit(commit = true) { clear() }
        attempt("restart") { dpm.reboot(admin) } // Refused during a call
        true
    }

    /**
     * If an app is still hidden after a restart that should not be, Android 14 to 16 crash at every start, for good.
     * They save what is hidden ten seconds later in the background, and a restart does not wait for it. So this does.
     */
    private fun saveApps() {
        if (Build.VERSION.SDK_INT < 34) return
        // Android saves at once when a component is switched like this. This one is on either way.
        val isDefault = pm.getComponentEnabledSetting(setup) == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val other = if (isDefault) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        pm.setComponentEnabledSetting(setup, other, PackageManager.DONT_KILL_APP or PackageManager.SYNCHRONOUS)
        // The checksums do not matter, but the thread that saves makes them too, so they arrive when it is done.
        val isSaved = CountDownLatch(1)
        attempt("checksums") {
            pm.requestChecksums(context.packageName, false, 0, PackageManager.TRUST_NONE) { isSaved.countDown() }
        }
        if (!isSaved.await(2, TimeUnit.MINUTES)) Log.w(TAG, "Could not tell whether Android has saved the apps")
    }

    /**
     * Android 11 forgets what the shortcuts of a hidden app are called. It reads the names again when the app is back,
     * but saves them only three seconds later, and a restart does not wait for it. With shortcuts that have no name, the
     * launcher that came with the phone crashes at every start.
     */
    private fun saveShortcuts() {
        if (Build.VERSION.SDK_INT < 31) Thread.sleep(10_000)
    }

    /** The battery must not run out while unlocking, for the same reason. */
    val needsCharger: Boolean
        get() {
            if (Build.VERSION.SDK_INT !in 34..36) return false
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
            val isPlugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            return battery.getBooleanExtra(BatteryManager.EXTRA_BATTERY_LOW, false) && !isPlugged
        }

    /**
     * Android saves restrictions and the choice of a home screen late. A phone that restarts or loses power right
     * after unlocking may start with them as they were before. This undoes them again.
     */
    fun finishUnlocking(): Unit = synchronized(turn) {
        if (isLocked) return
        val isHomeOn = pm.getComponentEnabledSetting(home) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        if (isHomeOn || isOwner && restrictions.any(users::hasUserRestriction)) lift()
        else if (isOwner) attempt("pause") { pause(false) }
    }

    /** Puts every policy in place. Safe to repeat, which the guard does after restarts, installs and updates. */
    fun enforce(): Unit = synchronized(turn) {
        if (!isLocked || !isOwner) return
        openUp()
        pm.setComponentEnabledSetting(home, PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        if (pm.resolveActivity(SystemParts.homeIntent, SystemParts.ANY)?.activityInfo?.name != home.className) {
            dpm.addPersistentPreferredActivity(admin, homeFilter(), home)
        }
        restrictions.forEach { dpm.addUserRestriction(admin, it) }
        hideAllBut(chosen + parts.screens() + context.packageName + parts.background(chosen))

        // Links inside the five apps, such as those on a help page, could otherwise lead to the web. Others may be
        // of no use without it: tickets are paid for on web pages, and mail is one.
        essentials().forEach { attempt("web") { dpm.setApplicationRestrictions(admin, it, noWeb) } }
        // System updates cannot be started by hand any more, so they install themselves at night.
        attempt("updates") { dpm.setSystemUpdatePolicy(admin, SystemUpdatePolicy.createWindowedInstallPolicy(2 * 60, 5 * 60)) }
        // Lock task mode has no quick settings, so no brightness slider either.
        attempt("brightness") { dpm.setSystemSetting(admin, Settings.System.SCREEN_BRIGHTNESS_MODE, "1") }
    }

    /**
     * Nothing but the time for so many [minutes]. No app can open or make itself heard, and nothing ends it early: not the
     * key, not a restart. Only calls for help stay possible.
     */
    fun focus(minutes: Int): Unit = synchronized(turn) {
        check(isLocked && isOwner) { "Not locked" }
        if (!focus.isOn) focus.begin(minutes)
        settle()
    }

    /** Puts in place what may open right now. Safe to repeat, like [enforce], and never fails, as the home screen needs it. */
    fun settle(): Unit = synchronized(turn) {
        if (isLocked && isOwner) attempt("focus") { openUp() }
    }

    /** Lets everything open that may, and that is less during a [focus]. */
    private fun openUp() {
        val isFocused = focus.isOn
        val open = when {
            !isFocused -> chosen + parts.screens()
            areCallsAllowed || focus.hasCalledForHelp -> parts.help() + parts.calls()
            else -> parts.help()
        }
        val allowed = if (isStarting) open - parts.gestures() + parts.settings() else open
        dpm.setLockTaskPackages(admin, (allowed + context.packageName).toTypedArray())
        dpm.setLockTaskFeatures(admin, if (isFocused) FOCUS_FEATURES else FEATURES)
        attempt("pause") { pause(isFocused) }
        attempt("assistant") { muteAssistant(isFocused) }
        attempt("silence") { silence(isFocused) }
        if (isFocused) attempt("alarm") { focus.setAlarm() } else if (focus.exists) focus.putAway()
    }

    /**
     * Android 11 and 12 open two things on their own after a restart. The launcher that came with the phone brings up an empty
     * list of recent apps, if it may. So swiping home, which needs it, has to wait. And on Android 12, Settings open a page
     * about the SIM card that closes at once. If they may not, "App is not available" stays in front of the home screen.
     */
    fun settle(isStarting: Boolean): Unit = synchronized(turn) {
        Companion.isStarting = isStarting
        settle()
    }

    /** During a focus, whether the phone app may show a call. Only for as long as somebody may be calling for help. */
    fun allowCalls(areAllowed: Boolean): Unit = synchronized(turn) {
        if (areCallsAllowed == areAllowed) return
        areCallsAllowed = areAllowed
        settle()
    }

    /** Whoever has called for help has to be within reach for the rest of the focus. */
    fun expectCallBack(): Unit = synchronized(turn) {
        if (focus.hasCalledForHelp) return
        focus.hasCalledForHelp = true
        settle()
    }

    /** An app that is paused cannot open or make a sound, and its notifications wait until it goes on. */
    private fun pause(isPaused: Boolean) {
        val quiet = chosen + listOfNotNull(Telephony.Sms.getDefaultSmsPackage(context))
        val some = pm.getInstalledApplications(SystemParts.ANY)
            .filter { if (isPaused) it.packageName in quiet else it.flags and ApplicationInfo.FLAG_SUSPENDED != 0 }
            .map { it.packageName }.toTypedArray()
        if (some.isEmpty()) return
        // First in any case: Android 16 lets only those go on that it remembers to be paused. After a loss of power it may not.
        dpm.setPackagesSuspended(admin, some, true)
        if (!isPaused) dpm.setPackagesSuspended(admin, some, false)
    }

    /**
     * Even an assistant that is paused would answer to whoever holds the power button. It does that in a window of its own,
     * which lock task mode knows nothing about before late in Android 14. So for a while, the phone has no assistant.
     */
    private fun muteAssistant(isMute: Boolean) {
        val settings = context.contentResolver
        if (isMute) {
            val usual = Settings.Secure.getString(settings, ASSISTANT)
            if (usual.isNullOrEmpty()) return
            store.edit(commit = true) { putString(ASSISTANT, usual) }
            Settings.Secure.putString(settings, ASSISTANT, "")
        } else if (store.contains(ASSISTANT)) {
            Settings.Secure.putString(settings, ASSISTANT, store.getString(ASSISTANT, null))
            store.edit(commit = true) { remove(ASSISTANT) }
        }
    }

    /**
     * Do not disturb without exceptions: calls do not ring, and neither do alarms. Unless somebody has called for help.
     *
     * Android also has a filter for total silence, but that one turns the ringer off, and may forget to turn it on again.
     */
    private fun silence(isSilent: Boolean) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        val rules = notifications.automaticZenRules // Android shows only its own
        val callers = if (focus.hasCalledForHelp) ZenPolicy.PEOPLE_TYPE_ANYONE else ZenPolicy.PEOPLE_TYPE_NONE
        val isOn = notifications.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        if (isSilent && isOn && rules.values.any { it.zenPolicy?.priorityCallSenders == callers }) return

        rules.keys.forEach { notifications.removeAutomaticZenRule(it) }
        if (!isSilent) return
        val policy = ZenPolicy.Builder().disallowAllSounds().hideAllVisualEffects()
            .allowCalls(callers).allowRepeatCallers(focus.hasCalledForHelp)
        if (Build.VERSION.SDK_INT >= 35) policy.allowPriorityChannels(false)
        val (name, condition) = context.getString(R.string.focus) to "condition://${context.packageName}/focus".toUri()
        val id = notifications.addAutomaticZenRule(
            AutomaticZenRule(name, null, home, condition, policy.build(), NotificationManager.INTERRUPTION_FILTER_PRIORITY, true),
        )
        notifications.setAutomaticZenRuleState(id, Condition(condition, name, Condition.STATE_TRUE))
    }

    /** Goes on whatever happens, so that the phone ends up as open as it can. */
    private fun lift() {
        if (isOwner) {
            essentials().forEach { attempt("web") { dpm.setApplicationRestrictions(admin, it, Bundle.EMPTY) } }
            attempt("updates") { dpm.setSystemUpdatePolicy(admin, null) }
            restrictions.forEach {
                attempt(it) {
                    // Android clears only what it remembers to be set. After a loss of power it may not.
                    dpm.addUserRestriction(admin, it)
                    dpm.clearUserRestriction(admin, it)
                }
            }
            val hidden = pm.getInstalledApplications(SystemParts.ANY or PackageManager.MATCH_UNINSTALLED_PACKAGES)
                .filter { dpm.isApplicationHidden(admin, it.packageName) }
            hidden.forEach { attempt(it.packageName) { dpm.setApplicationHidden(admin, it.packageName, false) } }
            attempt("pause") { pause(false) }
            attempt("assistant") { muteAssistant(false) }
            attempt("silence") { silence(false) }
            // Now, because the home screen, which says not to switch the phone off, closes with the next step.
            saveApps()
            if (hidden.isNotEmpty()) saveShortcuts()
            // Before the launcher, or lock task mode would stop the other one with "App is not available".
            attempt("lock task mode") { dpm.setLockTaskPackages(admin, emptyArray()) }
            attempt("launcher") { dpm.clearPackagePersistentPreferredActivities(admin, context.packageName) }
        }
        // Has to stay last. finishUnlocking takes it as a sign that there is something left to do.
        pm.setComponentEnabledSetting(home, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }

    private val chosen get() = apps.map { it.packageName }.toSet()

    private fun essentials() = apps.filter { it.essential != null }.map { it.packageName }

    /** Hides everything a person can open: all apps they installed, the preinstalled ones with an icon, and assistants. */
    private fun hideAllBut(kept: Set<String>) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val withIcon = pm.queryIntentActivities(launcher, SystemParts.ANY).map { it.activityInfo.packageName }
        val reachable = withIcon.toSet() + parts.assistants()
        pm.getInstalledApplications(SystemParts.ANY)
            .filter { it.packageName !in kept }
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 || it.packageName in reachable }
            .forEach {
                dpm.setApplicationHidden(admin, it.packageName, true)
                if (!dpm.isApplicationHidden(admin, it.packageName)) Log.w(TAG, "Could not hide ${it.packageName}")
            }
    }

    /**
     * After a wipe from recovery mode, which no app can prevent, only this Google account can set the phone
     * up again. False if the phone cannot do that.
     */
    fun setGuardian(accountId: String?): Boolean = try {
        dpm.setFactoryResetProtectionPolicy(admin, accountId?.let {
            FactoryResetProtectionPolicy.Builder().setFactoryResetProtectionAccounts(listOf(it)).build()
        })
        true
    } catch (_: UnsupportedOperationException) {
        false
    }

    val guardian: String?
        get() = try {
            dpm.getFactoryResetProtectionPolicy(admin)?.factoryResetProtectionAccounts?.firstOrNull()
        } catch (_: UnsupportedOperationException) {
            null
        }

    /** Gives the phone back for good. ZenPhone can be uninstalled afterwards. */
    @Suppress("DEPRECATION") // Meant for testing, says Android. Leaving is a feature here.
    fun resign() {
        check(!isLocked) { "Unlock first" }
        // Android would drop it without telling Google Play services, which ask for the account after a wipe.
        setGuardian(null)
        dpm.clearDeviceOwnerApp(context.packageName)
    }

    private fun homeFilter() = IntentFilter(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_HOME)
        addCategory(Intent.CATEGORY_DEFAULT)
    }

    /** For the steps that must not stand in the way of the others. */
    private inline fun attempt(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Skipped: $what", e)
        }
    }

    private companion object {
        const val TAG = "ZenPhone"
        const val COUNT = "count"
        const val ID = "id"
        const val NAME = "name"
        const val PACKAGE = "package"
        const val SALT = "salt"
        const val HASH = "hash"
        const val ASSISTANT = "voice_interaction_service" // As Android calls it

        /** One change at a time: apps coming back while unlocking must not be hidden again. */
        val turn = Any()

        /** See [settle] and [allowCalls]. One for all, as they are called from several places. */
        @Volatile var isStarting = false
        @Volatile var areCallsAllowed = false

        const val FEATURES = DevicePolicyManager.LOCK_TASK_FEATURE_HOME or
            DevicePolicyManager.LOCK_TASK_FEATURE_NOTIFICATIONS or
            DevicePolicyManager.LOCK_TASK_FEATURE_SYSTEM_INFO or
            DevicePolicyManager.LOCK_TASK_FEATURE_KEYGUARD or
            DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
            // Without this, a link tapped in WhatsApp opens a browser inside WhatsApp's own window.
            DevicePolicyManager.LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK

        /**
         * During a focus there is no status bar, no notification and no way home, as one is always there. Even the lock
         * screen stays away: there is nothing to protect. Android brings it back at the end, if the phone slept meanwhile.
         */
        const val FOCUS_FEATURES = DevicePolicyManager.LOCK_TASK_FEATURE_GLOBAL_ACTIONS or
            DevicePolicyManager.LOCK_TASK_FEATURE_BLOCK_ACTIVITY_START_IN_TASK

        /**
         * DISALLOW_INSTALL_APPS is missing on purpose. It also stops updates, and Signal and WhatsApp stop
         * working without them. The guard hides whatever else arrives from the Play Store.
         */
        val restrictions = buildList {
            add(UserManager.DISALLOW_FACTORY_RESET) // From Settings, or by erasing the phone in Find Hub
            add(UserManager.DISALLOW_SAFE_BOOT) // Safe mode starts without ZenPhone
            if (!BuildConfig.DEBUG) add(UserManager.DISALLOW_DEBUGGING_FEATURES) // adb can undo anything
            add(UserManager.DISALLOW_ADD_USER) // A second user or a guest would have an ordinary phone
            add(UserManager.DISALLOW_USER_SWITCH)
            add(UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES_GLOBALLY) // APK files
            add(UserManager.DISALLOW_UNINSTALL_APPS)
            add(UserManager.DISALLOW_APPS_CONTROL) // Force stop, disable, clear data
            if (Build.VERSION.SDK_INT >= 34) add(UserManager.DISALLOW_CONFIG_DEFAULT_APPS)
            if (Build.VERSION.SDK_INT >= 31) {
                // Not to lock anything, but because a microphone muted in quick settings would stay muted.
                add(UserManager.DISALLOW_MICROPHONE_TOGGLE)
                add(UserManager.DISALLOW_CAMERA_TOGGLE)
            }
        }

        /** Android's WebView follows these on behalf of the app it is in. */
        val noWeb = Bundle().apply {
            putString("com.android.browser:URLBlocklist", """["*"]""")
            // Signal asks for a captcha when a number is registered again.
            putString("com.android.browser:URLAllowlist", """["signalcaptchas.org", "hcaptcha.com"]""")
        }

        fun ByteArray.encoded(): String = Base64.encodeToString(this, Base64.NO_WRAP)
        fun String.decoded(): ByteArray = Base64.decode(this, Base64.NO_WRAP)
    }
}
