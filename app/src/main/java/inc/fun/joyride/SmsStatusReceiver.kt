package inc.`fun`.joyride

import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SmsStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val message = when (intent.action) {
            ACTION_DELIVERED -> if (resultCode == Activity.RESULT_OK) {
                "پیامک به گیرنده تحویل داده شد."
            } else {
                "گزارش تحویل پیامک دریافت نشد."
            }
            ACTION_SENT -> if (resultCode == Activity.RESULT_OK) {
                "پیامک به شبکه مخابراتی ارسال شد؛ تحویل گیرنده هنوز تأیید نشده است."
            } else {
                "ارسال پیامک ناموفق بود؛ مجوز، آنتن‌دهی یا اعتبار پیامک را بررسی کنید."
            }
            else -> return
        }
        val notification = Notification.Builder(context, "persian_assistant_bubble")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("همراه فارسی")
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        val id = if (intent.action == ACTION_DELIVERED) 73 else 72
        notificationManager.notify(id, notification)
    }

    companion object {
        const val ACTION_SENT = "inc.fun.joyride.SMS_SENT"
        const val ACTION_DELIVERED = "inc.fun.joyride.SMS_DELIVERED"
    }
}
