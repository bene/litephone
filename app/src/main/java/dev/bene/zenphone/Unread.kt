package dev.bene.zenphone

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Knows which apps have something new, for the dot behind their name. */
class Unread : NotificationListenerService() {
    override fun onListenerConnected() = look()
    override fun onNotificationPosted(notification: StatusBarNotification) = look()
    override fun onNotificationRemoved(notification: StatusBarNotification) = look()

    override fun onListenerDisconnected() {
        found.value = emptySet()
    }

    /** Somebody may have ended do not disturb during a focus, for instance on a watch. */
    override fun onInterruptionFilterChanged(filter: Int) {
        val lockdown = Lockdown(this)
        if (filter == INTERRUPTION_FILTER_ALL && lockdown.focus.isOn) thread { lockdown.settle() }
    }

    /** Whatever can be swiped away is news. The rest is a running call or a backup. */
    private fun look() {
        found.value = try {
            activeNotifications.orEmpty().filter { it.isClearable }.map { it.packageName }.toSet()
        } catch (_: RuntimeException) {
            emptySet() // Android has just taken the access away.
        }
    }

    companion object {
        private val found = MutableStateFlow(emptySet<String>())

        /** The packages with something new. Empty without notification access, which install.sh grants. */
        val apps: StateFlow<Set<String>> = found
    }
}
