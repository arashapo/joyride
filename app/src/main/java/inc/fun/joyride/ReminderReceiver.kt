package inc.`fun`.joyride

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores reminders locally and uses inexact allow-while-idle alarms.
 * No exact-alarm privilege, network access, or remote service is required.
 */
data class ScheduledReminder(val id: Int, val title: String, val triggerAtMillis: Long)

sealed class ReminderCancelResult {
    data class Cancelled(val reminder: ScheduledReminder) : ReminderCancelResult()
    object NotFound : ReminderCancelResult()
    object Ambiguous : ReminderCancelResult()
}

object ReminderScheduler {
    const val ACTION_FIRE = "inc.fun.joyride.action.FIRE_REMINDER"
    private const val PREFS = "assistant_reminders"
    private const val KEY = "scheduled"
    private const val CHANNEL = "joyride_reminders"

    @Synchronized
    fun schedule(context: Context, title: String, triggerAtMillis: Long): Int {
        require(title.isNotBlank() && triggerAtMillis > System.currentTimeMillis())
        val items = read(context)
        val usedIds = (0 until items.length()).mapNotNull { items.optJSONObject(it)?.optInt("id") }.toSet()
        var id = (System.currentTimeMillis() and 0x7fffffff).toInt().coerceAtLeast(1)
        while (id in usedIds) id = if (id == Int.MAX_VALUE) 1 else id + 1
        val item = JSONObject().put("id", id).put("title", title).put("at", triggerAtMillis)
        items.put(item)
        // Persist before registering: an alarm that fires immediately must be
        // able to find and remove its own record in the receiver.
        write(context, items)
        try {
            schedulePending(context, id, title, triggerAtMillis)
        } catch (error: Exception) {
            val rollback = JSONArray()
            for (index in 0 until items.length()) {
                val saved = items.optJSONObject(index) ?: continue
                if (saved.optInt("id") != id) rollback.put(saved)
            }
            write(context, rollback)
            throw error
        }
        return id
    }

    /**
     * Restores future alarms and retries due reminders that could not be shown
     * earlier because notification permission or notifications were disabled.
     */
    @Synchronized
    fun rescheduleAll(context: Context) {
        val items = read(context)
        val remaining = JSONArray()
        val now = System.currentTimeMillis()
        for (index in 0 until items.length()) {
            val item = items.optJSONObject(index) ?: continue
            val id = item.optInt("id")
            val title = item.optString("title")
            val at = item.optLong("at")
            if (id <= 0 || title.isBlank()) continue
            if (at > now) {
                // Keep the record even if AlarmManager temporarily rejects the
                // registration; the next app launch/resume can retry it.
                runCatching { schedulePending(context, id, title, at) }
                remaining.put(item)
            } else if (!postNotification(context, id, title)) {
                // Keep due reminders until Android permits notification delivery.
                remaining.put(item)
            }
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, remaining.toString()).apply()
    }

    @Synchronized
    fun list(context: Context): List<ScheduledReminder> {
        val items = read(context)
        return (0 until items.length()).mapNotNull { index ->
            val item = items.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optInt("id")
            val title = item.optString("title").trim()
            val at = item.optLong("at")
            if (id <= 0 || title.isBlank() || at <= 0L) null
            else ScheduledReminder(id, title, at)
        }.sortedBy { it.triggerAtMillis }
    }

    @Synchronized
    fun cancelByTitle(context: Context, query: String): ReminderCancelResult {
        val normalizedQuery = PersianIntentEngine.canonicalize(query).trim()
        if (normalizedQuery.isBlank()) return ReminderCancelResult.NotFound
        val matches = list(context).filter {
            PersianIntentEngine.canonicalize(it.title).contains(normalizedQuery)
        }
        if (matches.isEmpty()) return ReminderCancelResult.NotFound
        if (matches.size > 1) return ReminderCancelResult.Ambiguous
        val reminder = matches.single()
        cancelAlarm(context, reminder)
        complete(context, reminder.id)
        return ReminderCancelResult.Cancelled(reminder)
    }

    @Synchronized
    fun cancelAll(context: Context): Int {
        val reminders = list(context)
        reminders.forEach { cancelAlarm(context, it) }
        write(context, JSONArray())
        return reminders.size
    }

    private fun cancelAlarm(context: Context, reminder: ScheduledReminder) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra("reminder_id", reminder.id)
            putExtra("reminder_title", reminder.title)
        }
        val pending = PendingIntent.getBroadcast(
            context, reminder.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        context.getSystemService(AlarmManager::class.java).cancel(pending)
        pending.cancel()
    }

    @Synchronized
    fun complete(context: Context, id: Int) {
        val current = read(context)
        val remaining = JSONArray()
        for (index in 0 until current.length()) {
            val item = current.optJSONObject(index) ?: continue
            if (item.optInt("id") != id) remaining.put(item)
        }
        write(context, remaining)
    }

    /** Retries pending alarms and overdue notifications without dropping failures. */
    @Synchronized
    fun retryDueReminders(context: Context) {
        val current = read(context)
        val remaining = JSONArray()
        val now = System.currentTimeMillis()
        for (index in 0 until current.length()) {
            val item = current.optJSONObject(index) ?: continue
            val id = item.optInt("id")
            val title = item.optString("title")
            val at = item.optLong("at")
            if (id <= 0 || title.isBlank()) continue
            if (at > now) {
                // Re-register future alarms in case a previous AlarmManager call failed.
                runCatching { schedulePending(context, id, title, at) }
                remaining.put(item)
            } else if (!postNotification(context, id, title)) {
                remaining.put(item)
            }
        }
        write(context, remaining)
    }

    private fun schedulePending(context: Context, id: Int, title: String, at: Long) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra("reminder_id", id)
            putExtra("reminder_title", title)
        }
        val pending = PendingIntent.getBroadcast(
            context, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarm = context.getSystemService(AlarmManager::class.java)
        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    private fun read(context: Context): JSONArray = runCatching {
        JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]")
    }.getOrDefault(JSONArray())

    private fun write(context: Context, items: JSONArray) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, items.toString()).apply()
    }

    /** Returns true only when Android accepted the notification for delivery. */
    internal fun postNotification(context: Context, id: Int, title: String): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "یادآوری‌های Joyride", NotificationManager.IMPORTANCE_HIGH)
            )
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val openIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val contentIntent = openIntent?.let {
            PendingIntent.getActivity(
                context, id, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("یادآوری")
            .setContentText(title.take(180))
            .setStyle(Notification.BigTextStyle().bigText(title.take(500)))
            .setAutoCancel(true)
            .apply { if (contentIntent != null) setContentIntent(contentIntent) }
            .build()
        return runCatching {
            manager.notify(id, notification)
            true
        }.getOrDefault(false)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ReminderScheduler.ACTION_FIRE) return
        val id = intent.getIntExtra("reminder_id", 0)
        val title = intent.getStringExtra("reminder_title").orEmpty()
        if (id <= 0 || title.isBlank()) return
        if (ReminderScheduler.postNotification(context, id, title)) {
            ReminderScheduler.complete(context, id)
        }
    }
}
