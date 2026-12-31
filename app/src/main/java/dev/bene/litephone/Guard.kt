package dev.bene.litephone

import android.app.ActivityManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DeviceAdminService
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import java.util.concurrent.Executors

/** What Android knows Litephone by as the owner of the device. */
class Admin : DeviceAdminReceiver()

/**
 * Android keeps this service of the device owner running from the first unlock on, and starts it again
 * after an update. It hides new apps the moment they arrive, for example when installed from the Play
 * Store website.
 */
class Guard : DeviceAdminService() {
    private val worker = Executors.newSingleThreadExecutor()

    private val installs = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = enforce()
    }

    override fun onCreate() {
        enforce()
        registerReceiver(installs, IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") })
    }

    override fun onDestroy() {
        unregisterReceiver(installs)
        worker.shutdown()
    }

    private fun enforce() = worker.execute {
        try {
            undoSideEffects()
            val lockdown = Lockdown(this)
            lockdown.finishUnlocking()
            lockdown.enforce()
            // If the power went out right after locking, the old launcher has started instead of this one.
            val isFree = getSystemService(ActivityManager::class.java).lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
            if (lockdown.isLocked && isFree) startActivity(SystemParts.homeIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            // Android keeps the policies it has. A crash would only take the home screen down.
            Log.e("Litephone", "Could not enforce the lock again", e)
        }
    }

    /** What Android does on its own when a phone gets a device owner, because it takes it for a company phone. */
    private fun undoSideEffects() {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        val admin = ComponentName(this, Admin::class.java)
        if (!dpm.isDeviceOwnerApp(packageName)) return
        // It turns its backup off,
        if (!dpm.isBackupServiceEnabled(admin)) dpm.setBackupServiceEnabled(admin, true)
        // and says "This device belongs to your organization" on the lock screen.
        dpm.setOrganizationName(admin, getString(R.string.app_name))
    }
}
