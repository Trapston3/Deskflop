package com.deskflop.app.data.notification

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.deskflop.app.data.repository.RemoteControlRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Background notification interceptor that extends the native Android [NotificationListenerService].
 *
 * Safe-unwraps active notification post events, applies a spam filter, and forwards app title
 * and message text payloads to the Go daemon over WebSocket.
 */
@AndroidEntryPoint
class NotificationMonitorService : NotificationListenerService() {

    private val tag = "NotificationMonitor"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Inject
    lateinit var repository: RemoteControlRepository

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val packageName = sbn.packageName ?: return

        // Ignore ongoing process channels (like downloads or music playing)
        if (sbn.isOngoing) return

        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getString(Notification.EXTRA_TITLE) ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        // Skip blank notifications
        if (title.isBlank() && text.isBlank()) return

        // Skip noisy core OS notification packages
        if (packageName == "android" || packageName == "com.android.systemui") return

        Log.i(tag, "Intercepted notification from $packageName: $title - $text")

        serviceScope.launch {
            try {
                repository.sendNotificationMirror(sbn.id.toString(), title, text)
            } catch (e: Exception) {
                Log.e(tag, "Failed to send notification mirror packet", e)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Optional handling, not strictly required for mirroring
    }
}
