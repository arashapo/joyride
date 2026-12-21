package inc.`fun`.joyride

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Restores only the visible floating shortcut after boot or app replacement.
 * The microphone foreground-service type is deliberately NOT started here:
 * microphone capture begins only after an explicit bubble tap.
 */
class AssistantBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Unit
            else -> return
        }

        // Android clears AlarmManager registrations on reboot and package replacement.
        // Restore saved reminders independently of whether the floating bubble is enabled.
        ReminderScheduler.rescheduleAll(context)

        val enabled = context.getSharedPreferences("assistant_bubble_settings", Context.MODE_PRIVATE)
            .getBoolean("enabled", true)
        if (!enabled || (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(context))) return

        val serviceIntent = Intent(context, AssistantBubbleService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
        } catch (error: Exception) {
            Log.w(TAG, "Could not restore the floating assistant service", error)
        }
    }

    private companion object {
        const val TAG = "AssistantBootReceiver"
    }
}
