package inc.`fun`.joyride

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

class AssistantBubbleService : Service() {
    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private val channelId = "persian_assistant_bubble"

    override fun onCreate() {
        super.onCreate()
        if (!getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE).getBoolean("enabled", true)) {
            stopSelf()
            return
        }
        createNotificationChannel()
        val pending = createOpenAssistantPendingIntent()
        val notification = Notification.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("همراه فارسی فعال است")
            .setContentText("برای صحبت، گوی شناور را لمس کنید.")
            .setContentIntent(pending)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(71, notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(71, notification)
        }
        showBubble(pending)
    }

    private fun createOpenAssistantPendingIntent(): PendingIntent {
        val openIntent = Intent(this, PersianAssistantActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra("AUTO_LISTEN", true)
            putExtra("BUBBLE_CAPTURE_MODE", true)
        }
        return PendingIntent.getActivity(
            this, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId, "گوی دستیار فارسی", NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun showBubble(pending: PendingIntent) {
        if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val size = (60 * resources.displayMetrics.density).toInt()
        val view = TextView(this).apply {
            text = "✦"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(35, 105, 220), Color.rgb(125, 70, 220), Color.rgb(25, 190, 200))
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke((1.5f * resources.displayMetrics.density).toInt(), 0x99FFFFFF.toInt())
            }
            elevation = 12f * resources.displayMetrics.density
            setOnClickListener { openAssistant(pending) }
            contentDescription = "شروع دستیار صوتی"
        }
        val prefs = getSharedPreferences("assistant_bubble", MODE_PRIVATE)
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            val metrics = resources.displayMetrics
            x = prefs.getInt("x", (18 * resources.displayMetrics.density).toInt()).coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
            y = prefs.getInt("y", (34 * resources.displayMetrics.density).toInt())
                .coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var dragged = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y; dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > 8f * resources.displayMetrics.density || kotlin.math.abs(dy) > 8f * resources.displayMetrics.density) dragged = true
                    if (dragged) {
                        val metrics = resources.displayMetrics
                        params.x = (startX - dx.toInt()).coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
                        params.y = (startY - dy.toInt()).coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
                        runCatching { windowManager?.updateViewLayout(view, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                    else openAssistant(pending)
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
        try {
            windowManager?.addView(view, params)
            bubble = view
        } catch (_: Exception) {
            bubble = null
        }
    }

    private fun openAssistant(pending: PendingIntent) {
        try {
            pending.send()
        } catch (_: PendingIntent.CanceledException) {
            val launch = Intent(this, PersianAssistantActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                .putExtra("AUTO_LISTEN", true)
                .putExtra("BUBBLE_CAPTURE_MODE", true)
            runCatching { startActivity(launch) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val enabled = getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
            .getBoolean("enabled", true)
        if (!enabled) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        // The service may have started before overlay permission was granted.
        // Re-check on every start so returning from Settings can create the bubble.
        if (bubble == null &&
            (Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this))
        ) {
            showBubble(createOpenAssistantPendingIntent())
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val view = bubble ?: return
        val manager = windowManager ?: return
        val params = view.layoutParams as? WindowManager.LayoutParams ?: return
        val size = view.width.takeIf { it > 0 }
            ?: (60 * resources.displayMetrics.density).toInt()
        val metrics = resources.displayMetrics
        params.x = params.x.coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
        params.y = params.y.coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        runCatching { manager.updateViewLayout(view, params) }
        getSharedPreferences("assistant_bubble", MODE_PRIVATE).edit()
            .putInt("x", params.x)
            .putInt("y", params.y)
            .apply()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground bubble service independent from the launcher task.
        // Android may still stop it on force-stop, battery policy, or explicit user action.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        bubble?.let { view -> runCatching { windowManager?.removeView(view) } }
        bubble = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
