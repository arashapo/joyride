package inc.`fun`.joyride

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Opt-in listener for media controls and user-requested reading of active notifications.
 * Notification text is read on demand and is never persisted by this service.
 */
class MediaControlNotificationListener : NotificationListenerService() {
    companion object {
        @Volatile private var connected: MediaControlNotificationListener? = null

        fun activeSummaries(limit: Int = 8): List<String>? {
            val listener = connected ?: return null
            return runCatching {
                listener.activeNotifications.orEmpty()
                    .asSequence()
                    .filter { it.packageName != listener.packageName }
                    .sortedByDescending(StatusBarNotification::getPostTime)
                    .mapNotNull { notification ->
                        val extras = notification.notification.extras
                        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                        val body = (
                            extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
                                ?: extras?.getCharSequence(Notification.EXTRA_TEXT)
                            )?.toString()?.trim().orEmpty()
                        val content = listOf(title, body).filter { it.isNotBlank() }.distinct().joinToString(": ")
                        content.takeIf { it.isNotBlank() }?.take(420)
                    }
                    .take(limit.coerceIn(1, 20))
                    .toList()
            }.getOrNull()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = this
    }

    override fun onListenerDisconnected() {
        if (connected === this) connected = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        if (connected === this) connected = null
        super.onDestroy()
    }
}
