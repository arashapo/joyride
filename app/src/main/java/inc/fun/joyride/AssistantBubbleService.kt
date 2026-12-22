package inc.`fun`.joyride

import android.Manifest
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.content.ContentUris
import android.app.Notification
import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.AudioAttributes
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.telephony.SmsManager
import android.telecom.TelecomManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.provider.CalendarContract
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
import java.net.URLEncoder
import java.util.Date
import java.util.Locale

/**
 * Owns the floating assistant interaction. Bubble taps are handled here:
 * no Activity is launched for listening, recognition, or supported commands.
 */
class AssistantBubbleService : Service(), TextToSpeech.OnInitListener {
    companion object {
        const val ACTION_LISTEN = "inc.fun.joyride.action.LISTEN"
        const val ACTION_STOP_LISTENING = "inc.fun.joyride.action.STOP_LISTENING"
        const val STATE_IDLE = "idle"
        const val STATE_LISTENING = "listening"
        const val STATE_WORKING = "working"
        private const val NOTIFICATION_ID = 71
        private const val CHANNEL_ID = "persian_assistant_bubble"

        fun requestListening(context: android.content.Context) {
            val intent = Intent(context, AssistantBubbleService::class.java).apply { action = ACTION_LISTEN }
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
        }
    }

    private var windowManager: WindowManager? = null
    private var bubble: TextView? = null
    private var statusView: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var offlineAsr: OfflinePersianAsr? = null
    private var tts: TextToSpeech? = null
    private var localMusicPlayer: MediaPlayer? = null
    private lateinit var memory: ConversationMemory
    private lateinit var localModel: LocalModelAssistant
    private var bubbleState = STATE_IDLE
    private var listening = false
    private var recognitionGeneration = 0
    private var commandGeneration = 0
    private var serviceDestroyed = false
    private var speechReady = false
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val continuousListenHandler = mainHandler
    private val continuousListenRunnable = Runnable {
        if (!serviceDestroyed && !listening && isContinuousListeningEnabled()) beginListening()
    }
    private val pendingConfirmationTimeout = Runnable {
        val hadPendingInteraction = pendingConfirmation != null ||
            pendingSmsDestination != null || pendingExternalMessagePackage != null || pendingPlan.isNotEmpty()
        pendingConfirmation = null
        pendingConfirmationText = ""
        pendingCallConfirmation = false
        pendingDtmfDigits = null
        pendingSmsDestination = null
        pendingSmsBody = ""
        pendingExternalMessagePackage = null
        pendingExternalMessageBody = ""
        pendingExternalMessageLabel = ""
        pendingPlan = emptyList()
        pendingPlanIndex = 0
        planAwaitingStart = false
        planExecutionActive = false
        if (hadPendingInteraction) {
            reply("مهلت تأیید یا ادامهٔ عملیات تمام شد؛ برای امنیت، درخواست قبلی لغو شد. اگر هنوز لازم است، دوباره فرمان بدهید.")
        }
    }
    private var pendingConfirmation: PersianCommandUnderstanding.Result? = null
    private var pendingConfirmationText: String = ""
    private var pendingCallConfirmation = false
    private var pendingSmsDestination: String? = null
    private var pendingSmsBody: String = ""
    private var pendingExternalMessagePackage: String? = null
    private var pendingExternalMessageBody: String = ""
    private var pendingExternalMessageLabel: String = ""
    private var pendingDtmfDigits: String? = null
    private var pendingPlan: List<String> = emptyList()
    private var pendingPlanIndex = 0
    private var planAwaitingStart = false
    private var planExecutionActive = false
    private var lastReplyMessage: String = ""
    private lateinit var lastNotification: Notification

    override fun onCreate() {
        super.onCreate()
        memory = ConversationMemory(this)
        localModel = LocalModelAssistant.acquire(this)
        createNotificationChannel()
        startBubbleForeground()
        if (isBubbleEnabled()) showBubble()
        tts = if (runCatching { packageManager.getPackageInfo("com.oncillaai.tinyava", 0) }.isSuccess) {
            runCatching { TextToSpeech(this, this, "com.oncillaai.tinyava") }
                .getOrElse { TextToSpeech(this, this) }
        } else {
            TextToSpeech(this, this)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "گوی دستیار فارسی", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun startBubbleForeground() {
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("همراه فارسی فعال است")
            .setContentText("برای شروع شنیدن، گوی شناور را لمس کنید.")
            .setOngoing(true)
            .build()
        lastNotification = notification
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    private fun promoteForMicrophone() {
        if (Build.VERSION.SDK_INT >= 34) {
            val types = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            startForeground(NOTIFICATION_ID, lastNotification, types)
        }
    }

    private fun demoteFromMicrophone() {
        if (Build.VERSION.SDK_INT >= 34) {
            runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    lastNotification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            }
        }
    }

    private fun bubbleBackground(state: String): GradientDrawable {
        val colors = when (state) {
            STATE_LISTENING -> intArrayOf(Color.rgb(20, 165, 75), Color.rgb(45, 210, 105))
            STATE_WORKING -> intArrayOf(Color.rgb(220, 125, 20), Color.rgb(255, 180, 45))
            else -> intArrayOf(Color.rgb(35, 105, 220), Color.rgb(80, 145, 245))
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply {
            shape = GradientDrawable.OVAL
            setStroke((1.5f * resources.displayMetrics.density).toInt(), 0x99FFFFFF.toInt())
        }
    }

    private fun setBubbleState(state: String, label: String? = null) {
        if (serviceDestroyed) return
        bubbleState = state
        bubble?.background = bubbleBackground(state)
        bubble?.text = when (state) {
            STATE_LISTENING -> "👂"
            STATE_WORKING -> "…"
            else -> "✦"
        }
        val status = label ?: when (state) {
            STATE_LISTENING -> "در حال گوش دادن…"
            STATE_WORKING -> "در حال پردازش…"
            else -> "آماده‌ام؛ برای صحبت لمس کنید."
        }
        bubble?.contentDescription = status
        statusView?.text = status
        updateStatusPosition()
    }

    private fun showStatus(message: String, state: String = STATE_WORKING) {
        if (serviceDestroyed) return
        setBubbleState(state, message)
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("همراه فارسی")
            .setContentText(message.take(100))
            .setOngoing(true)
            .build()
        lastNotification = notification
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, notification)
        if (state == STATE_IDLE) setBubbleState(STATE_IDLE, message)
    }

    private fun showBubble() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val density = resources.displayMetrics.density
        val size = (60 * density).toInt()
        val view = TextView(this).apply {
            text = "✦"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = bubbleBackground(STATE_IDLE)
            elevation = 12f * density
            contentDescription = "دستیار آماده؛ برای صحبت لمس کنید"
        }
        val prefs = getSharedPreferences("assistant_bubble", MODE_PRIVATE)
        val params = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            val metrics = resources.displayMetrics
            x = prefs.getInt("x", (18 * density).toInt()).coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
            y = prefs.getInt("y", (34 * density).toInt()).coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
        }
        bubbleParams = params
        val status = TextView(this).apply {
            text = "آماده‌ام؛ برای صحبت لمس کنید."
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
            maxLines = 2
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(0xE6222630.toInt())
                cornerRadius = 18 * density
                setStroke((1 * density).toInt(), 0x667FFFFF.toInt())
            }
            elevation = 10f * density
        }
        val statusParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.END; x = params.x; y = params.y + size + (8 * density).toInt() }
        runCatching { windowManager?.addView(status, statusParams); statusView = status }
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var dragged = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y; dragged = false; true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX; val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > 8f * density || kotlin.math.abs(dy) > 8f * density) dragged = true
                    if (dragged) {
                        val metrics = resources.displayMetrics
                        params.x = (startX - dx.toInt()).coerceIn(0, (metrics.widthPixels - size).coerceAtLeast(0))
                        params.y = (startY - dy.toInt()).coerceIn(0, (metrics.heightPixels - size).coerceAtLeast(0))
                        runCatching { windowManager?.updateViewLayout(view, params); updateStatusPosition() }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragged) prefs.edit().putInt("x", params.x).putInt("y", params.y).apply()
                    else if (listening) stopListening("شنیدن متوقف شد.") else beginListening()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
        runCatching { windowManager?.addView(view, params); bubble = view }
        setBubbleState(STATE_IDLE)
    }

    private fun updateStatusPosition() {
        val params = bubbleParams ?: return
        val status = statusView ?: return
        val density = resources.displayMetrics.density
        val statusParams = status.layoutParams as? WindowManager.LayoutParams ?: return
        statusParams.x = params.x
        statusParams.y = params.y + (60 * density).toInt() + (8 * density).toInt()
        runCatching { windowManager?.updateViewLayout(status, statusParams) }
    }

    private fun isBubbleEnabled(): Boolean =
        getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
            .getBoolean("enabled", true)

    private fun isContinuousListeningEnabled(): Boolean =
        getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
            .getBoolean("continuous_listening", false)

    /**
     * A mic tap from the main screen must still work when the floating bubble
     * is disabled. Once its one-shot reply is complete, detach a normal
     * notification and release the foreground service instead of lingering.
     */
    private fun finishStandaloneSession(): Boolean {
        val hasVisibleBubble = bubble != null && isBubbleEnabled() &&
            (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this))
        val hasPendingInteraction = pendingConfirmation != null ||
            pendingSmsDestination != null || pendingExternalMessagePackage != null ||
            pendingPlan.isNotEmpty()
        if (!AssistantSessionPolicy.shouldFinishStandaloneSession(
                hasVisibleBubble = hasVisibleBubble,
                continuousListening = isContinuousListeningEnabled(),
                serviceDestroyed = serviceDestroyed,
                hasPendingInteraction = hasPendingInteraction
            )
        ) return false
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("همراه فارسی")
            .setContentText(lastReplyMessage.take(100).ifBlank { "فرمان پردازش شد." })
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_DETACH)
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
        stopSelf()
        return true
    }

    private fun scheduleContinuousListening(delayMillis: Long = 450L) {
        continuousListenHandler.removeCallbacks(continuousListenRunnable)
        if (!isContinuousListeningEnabled() || serviceDestroyed || listening) return
        continuousListenHandler.postDelayed(continuousListenRunnable, delayMillis)
    }

    private fun stopListening(message: String = "شنیدن متوقف شد.") {
        continuousListenHandler.removeCallbacks(continuousListenRunnable)
        commandGeneration++
        val hadPendingInteraction = pendingConfirmation != null ||
            pendingSmsDestination != null || pendingExternalMessagePackage != null || pendingPlan.isNotEmpty()
        continuousListenHandler.removeCallbacks(pendingConfirmationTimeout)
        pendingConfirmation = null
        pendingConfirmationText = ""
        pendingCallConfirmation = false
        pendingDtmfDigits = null
        pendingSmsDestination = null
        pendingSmsBody = ""
        pendingExternalMessagePackage = null
        pendingExternalMessageBody = ""
        pendingExternalMessageLabel = ""
        pendingPlan = emptyList()
        pendingPlanIndex = 0
        planAwaitingStart = false
        planExecutionActive = false
        listening = false
        recognitionGeneration++
        runCatching { offlineAsr?.stop() }
        demoteFromMicrophone()
        val statusMessage = if (hadPendingInteraction) {
            "$message درخواست تأییدنشده یا مراحل نیمه‌تمام لغو شدند."
        } else message
        showStatus(statusMessage, STATE_IDLE)
    }

    private fun beginListening() {
        continuousListenHandler.removeCallbacks(continuousListenRunnable)
        if (serviceDestroyed || listening) return
        // A fresh user listening session supersedes any classifier request
        // still pending from an earlier utterance.
        commandGeneration++
        runCatching { tts?.stop() }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای شنیدن فرمان، مجوز میکروفون را در صفحه دسترسی‌ها فعال کنید؛ سپس دوباره گوی را لمس کنید."
            )
            return
        }
        try {
            promoteForMicrophone()
        } catch (error: Exception) {
            showStatus("اندروید اجازه فعال‌کردن میکروفون در پس‌زمینه را نداد؛ برنامه را یک‌بار باز و مجوزها را بررسی کنید.", STATE_IDLE)
            return
        }

        // Use the bundled Sherpa runtime instead of Android SpeechRecognizer.
        // This avoids platform service disconnects (error 11) and Android's
        // missing Persian offline-language-pack limitation.
        val sessionId = ++recognitionGeneration
        listening = true
        setBubbleState(STATE_WORKING, "موتور تشخیص فارسی آماده می‌شود…")
        val engine = offlineAsr ?: OfflinePersianAsr(this).also { offlineAsr = it }
        engine.start(
            onStatus = { message ->
                if (!serviceDestroyed && sessionId == recognitionGeneration && listening) {
                    val state = if (message.contains("دریافت") || message.contains("تبدیل")) STATE_WORKING else STATE_LISTENING
                    showStatus(message, state)
                }
            },
            onResult = { phrase, error ->
                if (serviceDestroyed || sessionId != recognitionGeneration || !listening) return@start
                listening = false
                recognitionGeneration++
                if (!isContinuousListeningEnabled()) demoteFromMicrophone()
                if (error != null) {
                    showStatus(error, STATE_IDLE)
                    if (!finishStandaloneSession()) scheduleContinuousListening(900)
                } else if (phrase.isNullOrBlank()) {
                    showStatus("فرمان واضح نبود؛ لطفاً دوباره بگویید.", STATE_IDLE)
                    if (!finishStandaloneSession()) scheduleContinuousListening(700)
                } else {
                    handleRecognizedPhrase(phrase)
                }
            }
        )
    }

    private fun handleRecognizedPhrase(phrase: String) {
        commandGeneration++
        val normalized = PersianIntentEngine.canonicalize(phrase)
        if (PersianIntentEngine.matchesAny(normalized,
                "شنیدن پیوسته رو خاموش کن",
                "شنیدن پیوسته را خاموش کن",
                "گوش دادن پیوسته رو متوقف کن",
                "دیگه گوش نده",
                "دستیار دیگه گوش نده"
            )
        ) {
            getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
                .edit().putBoolean("continuous_listening", false).apply()
            stopListening("شنیدن پیوسته خاموش شد.")
            reply("شنیدن پیوسته خاموش شد.")
            return
        }
        // A reply supplied while composing an SMS is message content, not
        // conversational context; never persist it, even when it has no marker.
        if (pendingSmsDestination == null) memory.add("user", phrase)
        showStatus(phrase, STATE_WORKING)
        if (pendingPlan.isNotEmpty()) {
            val answer = PersianIntentEngine.canonicalize(phrase)
            if (PersianIntentEngine.matchesAny(answer, "بله", "آره", "تأیید", "تایید", "ادامه بده", "مرحله بعد", "بعدی", "شروع کن")) {
                planAwaitingStart = false
                executePlannedStep()
            } else if (PersianIntentEngine.matchesAny(answer, "نه", "خیر", "لغو", "انصراف", "متوقف کن")) {
                clearPendingPlan()
                reply("ادامه مراحل لغو شد.")
            } else {
                reply("برای شروع یا ادامه مراحل، بگویید ادامه بده؛ برای لغو بگویید نه.")
            }
            return
        }
        if (pendingSmsDestination != null) {
            val answer = PersianIntentEngine.canonicalize(phrase)
            val destination = pendingSmsDestination!!
            if (pendingSmsBody.isBlank()) {
                if (PersianIntentEngine.matchesAny(answer, "نه", "خیر", "لغو", "انصراف")) {
                    clearPendingSms()
                    reply("آماده‌سازی پیامک لغو شد.")
                } else {
                    pendingSmsBody = phrase.trim()
                    reply("این پیامک ارسال شود؟ متن: $pendingSmsBody . برای ارسال بگویید بله؛ برای لغو بگویید نه.")
                }
            } else if (PersianIntentEngine.matchesAny(answer, "بله", "آره", "تأیید", "تایید", "ارسال کن", "انجام بده")) {
                val body = pendingSmsBody
                clearPendingSms()
                sendSms(destination, body)
            } else if (PersianIntentEngine.matchesAny(answer, "نه", "خیر", "لغو", "انصراف")) {
                clearPendingSms()
                reply("ارسال پیامک لغو شد.")
            } else {
                reply("برای ارسال پیامک بگویید بله؛ برای لغو بگویید نه.")
            }
            return
        }
        val pending = pendingConfirmation
        if (pending != null) {
            val answer = PersianIntentEngine.canonicalize(phrase)
            continuousListenHandler.removeCallbacks(pendingConfirmationTimeout)
            pendingConfirmation = null
            val original = pendingConfirmationText
            val callConfirmed = pendingCallConfirmation
            val externalPackage = pendingExternalMessagePackage
            val externalBody = pendingExternalMessageBody
            val externalLabel = pendingExternalMessageLabel
            pendingConfirmationText = ""
            pendingCallConfirmation = false
            pendingExternalMessagePackage = null
            pendingExternalMessageBody = ""
            pendingExternalMessageLabel = ""
            if (PersianIntentEngine.matchesAny(answer, "بله", "آره", "درسته", "تأیید", "تایید", "انجام بده")) {
                if (externalPackage != null) {
                    openExternalMessageDraft(externalPackage, externalBody, externalLabel)
                } else {
                    executeCommand(
                        original,
                        pending,
                        confirmedDirectCall = callConfirmed,
                        confirmedReminderCancellation =
                            pending.target == PersianCommandUnderstanding.Target.REMINDER &&
                                pending.operation == PersianCommandUnderstanding.Operation.CANCEL
                    )
                }
            } else if (PersianIntentEngine.matchesAny(answer, "نه", "خیر", "لغو", "انصراف")) {
                pendingDtmfDigits = null
                reply("عملیات لغو شد و هیچ تغییری اعمال نکردم.")
            } else {
                pendingDtmfDigits = null
                reply("پاسخ تأیید روشن نبود؛ عملیات لغو شد.")
            }
        } else {
            executeCommand(phrase)
        }
    }

    private fun reply(message: String) {
        if (serviceDestroyed) return
        refreshPendingInteractionTimeout()
        lastReplyMessage = message
        var spokenMessage = message
        if (planExecutionActive && !planAwaitingStart) {
            if (pendingPlanIndex < pendingPlan.size) {
                spokenMessage += if (isContinuousListeningEnabled()) {
                    " برای گام بعد بگویید ادامه بده؛ برای لغو بگویید نه."
                } else {
                    " برای گام بعد، گوی را لمس کنید و بگویید ادامه بده."
                }
            } else {
                spokenMessage += " اجرای مراحل برنامه‌ریزی‌شده به پایان رسید."
                clearPendingPlan()
            }
        }
        memory.add("assistant", spokenMessage)
        showStatus(spokenMessage, STATE_WORKING)
        if (speechReady) tts?.speak(spokenMessage, TextToSpeech.QUEUE_FLUSH, null, "bubble_reply")
        else {
            setBubbleState(STATE_IDLE, spokenMessage)
            if (!finishStandaloneSession()) scheduleContinuousListening()
        }
    }

    private fun refreshPendingInteractionTimeout() {
        continuousListenHandler.removeCallbacks(pendingConfirmationTimeout)
        if (pendingConfirmation != null || pendingSmsDestination != null ||
            pendingExternalMessagePackage != null || pendingPlan.isNotEmpty()
        ) {
            continuousListenHandler.postDelayed(pendingConfirmationTimeout, 60_000L)
        }
    }

    private fun clearPendingPlan() {
        pendingPlan = emptyList()
        pendingPlanIndex = 0
        planAwaitingStart = false
        planExecutionActive = false
        refreshPendingInteractionTimeout()
    }

    private fun executePlannedStep() {
        if (pendingPlanIndex >= pendingPlan.size) {
            clearPendingPlan()
            reply("مراحل برنامه‌ریزی‌شده تمام شدند.")
            return
        }
        val step = pendingPlan[pendingPlanIndex++]
        executeCommand(step)
    }

    override fun onInit(status: Int) {
        if (serviceDestroyed) return
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            speechReady = false
            showStatus("موتور صدای آفلاین آماده نشد؛ فرمان‌ها را همچنان به‌صورت نوشتاری نمایش می‌دهم.", STATE_IDLE)
            return
        }

        val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptyList())
        val voice = voices.firstOrNull { it.name == "fa-IR-parisa-local" }
            ?: voices.firstOrNull { it.name == "fa-IR-mana-local" }
            ?: voices.firstOrNull {
                it.locale.language == "fa" &&
                    !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS)
            }
        speechReady = voice != null && runCatching {
            engine.voice = voice
            engine.setSpeechRate(0.92f)
            true
        }.getOrDefault(false)

        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (!listening) setBubbleState(STATE_WORKING)
            }
            override fun onDone(utteranceId: String?) {
                if (!listening) {
                    setBubbleState(STATE_IDLE, lastReplyMessage.ifBlank { "آماده‌ام." })
                    if (!finishStandaloneSession()) scheduleContinuousListening()
                }
            }
            override fun onError(utteranceId: String?) {
                // stop() is also used to interrupt speech when the user taps the bubble.
                // Keep the selected offline voice usable after an interrupted utterance.
                if (!listening) {
                    showStatus("پخش این پاسخ صوتی ناموفق بود؛ متن پاسخ روی حباب نمایش داده می‌شود.", STATE_IDLE)
                    if (!finishStandaloneSession()) scheduleContinuousListening(900)
                }
            }
        })

        if (!listening) {
            if (!speechReady) {
                showStatus("صدای فارسی آفلاین پیدا نشد. برای شنیدن پاسخ‌ها، موتور tiny-ava و صدای فارسی آفلاین را نصب کنید.", STATE_IDLE)
            } else {
                val label = when (voice?.name) {
                    "fa-IR-parisa-local" -> "پریسا"
                    "fa-IR-mana-local" -> "مانا"
                    else -> "صدای فارسی آفلاین"
                }
                showStatus("$label فعال شد.", STATE_IDLE)
            }
        }
    }

    private fun executeCommand(
        raw: String,
        interpreted: PersianCommandUnderstanding.Result? = null,
        confirmedDirectCall: Boolean = false,
        confirmedReminderCancellation: Boolean = false
    ) {
        val commandGenerationForInterpretation = commandGeneration
        val explicitMessageCommand = PersianCommandUnderstanding.isExplicitMessageCommand(raw)
        val explicitPhoneCommand = PersianCommandUnderstanding.isExplicitPhoneCommand(raw)
        val explicitDirectCommand = explicitMessageCommand || explicitPhoneCommand
        if (!explicitDirectCommand && PersianCommandLibrary.isHelpRequest(raw)) {
            reply(PersianCommandLibrary.helpText())
            return
        }
        val rememberPrefixes = listOf("یادت باشه", "یادت بمونه", "این رو به خاطر بسپار", "این را به خاطر بسپار", "به خاطر بسپار که", "یادداشت کن که")
        val rememberPrefix = if (explicitDirectCommand) null else rememberPrefixes.firstOrNull { PersianIntentEngine.containsPhrase(raw, it) }
        if (rememberPrefix != null) {
            val preference = PersianIntentEngine.canonicalize(raw).replaceFirst(rememberPrefix, "").trim().removePrefix("که ")
            if (!memory.isPreferenceMemoryEnabled()) reply("برای ذخیره ترجیحات، ابتدا حافظه ترجیحات را از صفحه اصلی برنامه فعال کنید.")
            else if (preference.isBlank()) reply("چه چیزی را می‌خواهید به خاطر بسپارم؟")
            else if (memory.savePreference(preference)) {
                reply("این ترجیح فقط در حافظه محلی برنامه ذخیره شد.")
            } else {
                reply("این مورد ممکن است اطلاعات حساس یا خصوصی باشد؛ برای محافظت از حریم خصوصی آن را ذخیره نکردم.")
            }
            return
        }
        if (!explicitMessageCommand && answerDateTimeIfRequested(raw)) return
        val hasSequence = AssistantCommandPlanner.hasExplicitSequence(raw)
        val plan = if (explicitDirectCommand) null else AssistantCommandPlanner.createPlan(raw)
        if (hasSequence && plan == null) {
            reply("این درخواست چندمرحله‌ای است، اما یکی از مراحل نیاز به تأیید یا بررسی جداگانه دارد یا به‌درستی تشخیص داده نشد. لطفاً هر مرحله را جداگانه بگویید؛ هیچ مرحله‌ای اجرا نشد.")
            return
        }
        if (plan != null) {
            pendingPlan = plan
            pendingPlanIndex = 0
            planAwaitingStart = true
            planExecutionActive = true
            val startHint = if (isContinuousListeningEnabled()) "برای شروع بگویید بله؛ برای لغو بگویید نه." else "برای شروع گوی را لمس کنید و بگویید بله؛ برای لغو بگویید نه."
            reply("این درخواست شامل ${plan.size} مرحله است: " + plan.joinToString("؛ ") + ". " + startHint)
            return
        }
        val understood = interpreted ?: PersianCommandUnderstanding.understand(raw)
        if (understood.kind == PersianCommandUnderstanding.Kind.NEGATED) {
            reply("متوجه شدم که نمی‌خواهید این کار انجام شود؛ هیچ تغییری اعمال نکردم."); return
        }
        if (understood.kind == PersianCommandUnderstanding.Kind.AMBIGUOUS) {
            reply(understood.clarification ?: "منظورتان دقیقاً کدام کار است؟"); return
        }
        if (understood.kind == PersianCommandUnderstanding.Kind.QUESTION) {
            askLocalQuestion(raw)
            return
        }
        if (understood.kind == PersianCommandUnderstanding.Kind.UNKNOWN) {
            val context = memory.recent().takeLast(8).joinToString("\n") { "${it.first}: ${it.second}" }
            showStatus("در حال بررسی معنای جمله…", STATE_WORKING)
            localModel.interpretCommand(raw, context) { modelResult ->
                if (serviceDestroyed || commandGenerationForInterpretation != commandGeneration) return@interpretCommand
                when (modelResult?.kind) {
                    PersianCommandUnderstanding.Kind.ACTION -> {
                        pendingConfirmation = modelResult
                        pendingConfirmationText = raw
                        pendingCallConfirmation =
                            modelResult.target == PersianCommandUnderstanding.Target.PHONE
                        continuousListenHandler.removeCallbacks(pendingConfirmationTimeout)
                        continuousListenHandler.postDelayed(pendingConfirmationTimeout, 60_000L)
                        val target = modelResult.target?.canonical ?: "فرمان"
                        reply("برداشت من «$target» است. برای تأیید، گوی را دوباره لمس کنید و بگویید بله؛ برای لغو بگویید نه.")
                    }
                    PersianCommandUnderstanding.Kind.QUESTION -> askLocalQuestion(raw)
                    PersianCommandUnderstanding.Kind.AMBIGUOUS -> reply("چند برداشت ممکن وجود دارد؛ لطفاً منظورتان را دقیق‌تر بگویید.")
                    PersianCommandUnderstanding.Kind.NEGATED -> reply("متوجه شدم که نمی‌خواهید این کار انجام شود؛ هیچ تغییری اعمال نکردم.")
                    else -> reply("منظور جمله روشن نشد. اگر مدل فارسی محلی را نصب کنید، درک جمله‌های آزاد بهتر می‌شود.")
                }
            }
            return
        }
        val command = understood.normalizedCommand.ifBlank { PersianIntentEngine.canonicalize(raw) }
        if (understood.kind == PersianCommandUnderstanding.Kind.APP_LAUNCH ||
            PersianIntentEngine.isAppLaunchRequest(command)
        ) {
            val name = when {
                command.startsWith("باز کن ") -> command.removePrefix("باز کن ").trim()
                command.startsWith("اجرا کن ") -> command.removePrefix("اجرا کن ").trim()
                command.startsWith("برو تو ") -> command.removePrefix("برو تو ").trim()
                command.startsWith("برو داخل ") -> command.removePrefix("برو داخل ").trim()
                command.startsWith("برنامه ") -> command.removePrefix("برنامه ").trim()
                    .removeSuffix(" اجرا کن").removeSuffix(" باز کن")
                    .removeSuffix(" بازش کن").removeSuffix(" بیار بالا")
                    .removeSuffix(" راه بنداز").trim()
                else -> listOf("اجرا کن", "باز کن", "بازش کن", "بیار بالا", "راه بنداز")
                    .firstOrNull { command.endsWith(" $it") }
                    ?.let { command.removeSuffix(" $it").trim() } ?: command
            }.removeSuffix(" را").removeSuffix(" رو").trim()
            if (name.isBlank()) {
                reply("نام برنامه را هم بگویید.")
                return
            }
            val installedApps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
                .map { it.packageName to packageManager.getApplicationLabel(it).toString() }
            when (val match = InstalledAppMatcher.resolve(name, installedApps)) {
                is InstalledAppMatcher.Result.Found -> {
                    val appIntent = packageManager.getLaunchIntentForPackage(match.packageName)
                    if (appIntent != null) open(appIntent, "برنامه اجرا شد.")
                    else reply("این برنامه امکان اجرا از فهرست برنامه‌ها را ندارد.")
                }
                InstalledAppMatcher.Result.Ambiguous -> reply("چند برنامه با این نام پیدا شد؛ لطفاً نام دقیق‌تری بگویید.")
                InstalledAppMatcher.Result.NotFound -> reply("برنامه موردنظر پیدا نشد؛ نام آن را دقیق‌تر بگویید.")
            }
            return
        }
        if (understood.kind == PersianCommandUnderstanding.Kind.SEARCH) {
            val term = PersianIntentEngine.extractSearchQuery(raw).ifBlank { PersianIntentEngine.extractSearchQuery(command) }
            if (term.isBlank()) {
                reply("دنبال چه موضوعی در اینترنت بگردم؟")
            } else {
                searchInternet(term)
            }
            return
        }
        val target = understood.target
        val operation = understood.operation
        when {
            target == PersianCommandUnderstanding.Target.WIFI -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_WIFI_SETTINGS, listOf("wi-fi", "wifi", "وای فای"), operation == PersianCommandUnderstanding.Operation.ENABLE, "وای فای")
                } else openSettings(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, "تنظیمات اتصال باز شد.")
            }
            target == PersianCommandUnderstanding.Target.BLUETOOTH -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_BLUETOOTH_SETTINGS, listOf("bluetooth", "بلوتوث"), operation == PersianCommandUnderstanding.Operation.ENABLE, "بلوتوث")
                } else open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "تنظیمات بلوتوث باز شد.")
            }
            target == PersianCommandUnderstanding.Target.AIRPLANE -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_AIRPLANE_MODE_SETTINGS, listOf("airplane mode", "حالت پرواز"), operation == PersianCommandUnderstanding.Operation.ENABLE, "حالت پرواز")
                } else openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS, "تنظیمات حالت پرواز باز شد.")
            }
            target == PersianCommandUnderstanding.Target.LOCATION -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_LOCATION_SOURCE_SETTINGS, listOf("location", "موقعیت مکانی", "مکان"), operation == PersianCommandUnderstanding.Operation.ENABLE, "موقعیت مکانی")
                } else openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, "تنظیمات موقعیت مکانی باز شد.")
            }
            target == PersianCommandUnderstanding.Target.BATTERY -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_BATTERY_SAVER_SETTINGS, listOf("battery saver", "power saving", "صرفه جویی باتری", "ذخیره انرژی"), operation == PersianCommandUnderstanding.Operation.ENABLE, "ذخیره انرژی")
                } else openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS, "تنظیمات باتری باز شد.")
            }
            target == PersianCommandUnderstanding.Target.HOTSPOT -> {
                if (operation == PersianCommandUnderstanding.Operation.ENABLE || operation == PersianCommandUnderstanding.Operation.DISABLE) {
                    toggleSetting(Settings.ACTION_WIRELESS_SETTINGS, listOf("hotspot", "mobile hotspot", "نقطه اتصال", "هات اسپات"), operation == PersianCommandUnderstanding.Operation.ENABLE, "هات اسپات")
                } else openSettings(Settings.ACTION_WIRELESS_SETTINGS, "تنظیمات شبکه باز شد.")
            }
            target == PersianCommandUnderstanding.Target.LANGUAGE -> openSettings(Settings.ACTION_LOCALE_SETTINGS, "تنظیمات زبان باز شد.")
            target == PersianCommandUnderstanding.Target.DATE_TIME -> openSettings(Settings.ACTION_DATE_SETTINGS, "تنظیمات تاریخ و ساعت باز شد.")
            target == PersianCommandUnderstanding.Target.ACCESSIBILITY -> open(
                Intent(this, AssistantPermissionActivity::class.java),
                "راهنمای داخل برنامه برای فعال‌سازی Accessibility باز شد."
            )
            target == PersianCommandUnderstanding.Target.APPS -> openSettings(Settings.ACTION_APPLICATION_SETTINGS, "فهرست برنامه‌ها باز شد.")
            target == PersianCommandUnderstanding.Target.PRIVACY -> openSettings(Settings.ACTION_PRIVACY_SETTINGS, "تنظیمات حریم خصوصی باز شد.")
            target == PersianCommandUnderstanding.Target.SPEAKERPHONE -> {
                when (operation) {
                    PersianCommandUnderstanding.Operation.ENABLE -> toggleSpeakerphone(true)
                    PersianCommandUnderstanding.Operation.DISABLE -> toggleSpeakerphone(false)
                    else -> reply("برای تغییر بلندگوی تماس بگویید «بلندگو را روشن کن» یا «بلندگو را خاموش کن».")
                }
            }
            target == PersianCommandUnderstanding.Target.BRIGHTNESS &&
                operation == PersianCommandUnderstanding.Operation.INCREASE -> adjustBrightness(32)
            target == PersianCommandUnderstanding.Target.BRIGHTNESS &&
                operation == PersianCommandUnderstanding.Operation.DECREASE -> adjustBrightness(-32)
            target == PersianCommandUnderstanding.Target.BRIGHTNESS -> openSettings(
                Settings.ACTION_DISPLAY_SETTINGS, "تنظیمات روشنایی باز شد."
            )
            target == PersianCommandUnderstanding.Target.VOLUME && operation == PersianCommandUnderstanding.Operation.INCREASE -> {
                audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); reply("صدای رسانه افزایش یافت.")
            }
            target == PersianCommandUnderstanding.Target.VOLUME && operation == PersianCommandUnderstanding.Operation.DECREASE -> {
                audio().adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); reply("صدای رسانه کاهش یافت.")
            }
            target == PersianCommandUnderstanding.Target.VOLUME && operation == PersianCommandUnderstanding.Operation.SET -> {
                val percent = PersianCommandParameters.parsePercentage(command)
                if (percent == null) {
                    reply("درصد صدا را واضح بگویید؛ مثلاً «صدا را روی ۵۰ درصد بگذار».")
                } else {
                    runCatching {
                        val manager = audio()
                        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val level = (max * percent / 100f).toInt().coerceIn(0, max)
                        manager.setStreamVolume(AudioManager.STREAM_MUSIC, level, AudioManager.FLAG_SHOW_UI)
                    }.onSuccess {
                        reply("صدای رسانه روی $percent درصد تنظیم شد.")
                    }.onFailure {
                        openSettings(Settings.Panel.ACTION_VOLUME, "اندروید اجازه تنظیم مستقیم صدا را نداد؛ تنظیمات صدا باز شد.")
                    }
                }
            }
            target == PersianCommandUnderstanding.Target.VOLUME -> openSettings(Settings.Panel.ACTION_VOLUME, "تنظیمات صدا باز شد.")
            target == PersianCommandUnderstanding.Target.PHONE -> {
                val number = PersianIntentEngine.extractPhoneNumber(command)
                val contact = PersianIntentEngine.extractContactName(raw)
                pendingDtmfDigits = PersianIntentEngine.extractPostCallDtmf(raw)
                when {
                    number.isNullOrBlank() && contact.isNullOrBlank() -> {
                        pendingDtmfDigits = null
                        reply("نام مخاطب یا شماره تلفن را بگویید تا تماس برقرار کنم.")
                    }
                    PersianCommandUnderstanding.requiresExplicitConfirmation(understood) && !confirmedDirectCall -> {
                        pendingConfirmation = understood
                        pendingConfirmationText = raw
                        pendingCallConfirmation = true
                        refreshPendingInteractionTimeout()
                        val destination = number ?: contact.orEmpty()
                        reply("درخواست تماس با «$destination» ثبت شد. آیا تماس برقرار کنم؟ برای تأیید بگویید بله؛ برای لغو بگویید نه.")
                    }
                    !number.isNullOrBlank() -> placeCall(number)
                    else -> placeCallToContact(contact.orEmpty())
                }
            }
            target == PersianCommandUnderstanding.Target.MESSAGES -> {
                val externalTarget = externalMessageTarget(raw)
                if (externalTarget != null) {
                    prepareExternalMessage(raw, externalTarget.first, externalTarget.second)
                } else {
                    val body = PersianIntentEngine.extractExplicitMessageBody(raw)
                    val recipientText = if (body.isNotBlank()) raw.substringBeforeLast(body).trim() else raw
                    val number = PersianIntentEngine.extractPhoneNumber(recipientText)
                    val contact = PersianIntentEngine.extractContactName(recipientText)
                    when {
                        !number.isNullOrBlank() -> prepareSms(number, body)
                        !contact.isNullOrBlank() -> prepareSmsToContact(contact, body)
                        else -> reply("نام مخاطب یا شماره را برای پیامک مشخص کنید.")
                    }
                }
            }
            target == PersianCommandUnderstanding.Target.EMAIL -> {
                val hasRecipientAddress = Regex(
                    """[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""",
                    RegexOption.IGNORE_CASE
                ).containsMatchIn(raw)
                if (hasRecipientAddress) openEmailDraft(raw)
                else open(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_EMAIL),
                    "برنامه ایمیل باز شد."
                )
            }
            target == PersianCommandUnderstanding.Target.CALENDAR -> {
                if (operation == PersianCommandUnderstanding.Operation.SET) {
                    createCalendarEvent(command)
                } else {
                    open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), "تقویم باز شد.")
                }
            }
            target == PersianCommandUnderstanding.Target.REMINDER -> {
                val request = ReminderCommandParser.parse(command)
                when (request.action) {
                    ReminderCommandParser.Action.LIST -> listReminders()
                    ReminderCommandParser.Action.CANCEL_ALL -> {
                        if (!confirmedReminderCancellation) {
                            pendingConfirmation = understood
                            pendingConfirmationText = raw
                            pendingCallConfirmation = false
                            refreshPendingInteractionTimeout()
                            reply("آیا همه یادآوری‌های فعال لغو شوند؟ برای تأیید بگویید بله؛ برای لغو بگویید نه.")
                        } else {
                            val count = ReminderScheduler.cancelAll(this)
                            replyTransient(if (count == 0) "یادآوری فعالی وجود ندارد." else "$count یادآوری لغو شد.")
                        }
                    }
                    ReminderCommandParser.Action.CANCEL_MATCHING -> {
                        if (!confirmedReminderCancellation) {
                            pendingConfirmation = understood
                            pendingConfirmationText = raw
                            pendingCallConfirmation = false
                            refreshPendingInteractionTimeout()
                            reply("آیا یادآوری «${request.titleQuery}» لغو شود؟ برای تأیید بگویید بله؛ برای لغو بگویید نه.")
                        } else {
                            when (val result = ReminderScheduler.cancelByTitle(this, request.titleQuery)) {
                                is ReminderCancelResult.Cancelled ->
                                    replyTransient("یادآوری «${result.reminder.title}» لغو شد.")
                                ReminderCancelResult.NotFound ->
                                    replyTransient("یادآوری مطابق «${request.titleQuery}» پیدا نشد.")
                                ReminderCancelResult.Ambiguous ->
                                    replyTransient("چند یادآوری با این عنوان پیدا شد؛ عنوان دقیق‌تری بگویید.")
                            }
                        }
                    }
                    ReminderCommandParser.Action.CANCEL_NEEDS_TITLE ->
                        replyTransient("عنوان یادآوری را مشخص کنید؛ یا بگویید «همه یادآوری‌ها را لغو کن».")
                    ReminderCommandParser.Action.NONE -> when (operation) {
                        PersianCommandUnderstanding.Operation.LIST -> listReminders()
                        PersianCommandUnderstanding.Operation.CANCEL ->
                            reply("عنوان یادآوری را مشخص کنید؛ یا بگویید «همه یادآوری‌ها را لغو کن».")
                        else -> createReminder(command)
                    }
                }
            }
            target == PersianCommandUnderstanding.Target.CONTACTS -> {
                if (operation == PersianCommandUnderstanding.Operation.READ) readContactNumber(raw)
                else open(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS), "مخاطبین باز شد.")
            }
            target == PersianCommandUnderstanding.Target.FILES -> open(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "*/*" }, "انتخاب‌گر فایل باز شد.")
            target == PersianCommandUnderstanding.Target.TIMER -> {
                val seconds = PersianCommandParameters.parseTimerSeconds(command)
                if (seconds == null) reply("مدت تایمر را واضح بگویید؛ مثلاً ۵ دقیقه یا ۳۰ ثانیه.")
                else open(Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, seconds).putExtra(AlarmClock.EXTRA_SKIP_UI, false), "صفحه تایمر باز شد؛ زمان را تأیید کنید.")
            }
            target == PersianCommandUnderstanding.Target.ALARM -> {
                if (operation != PersianCommandUnderstanding.Operation.SET) {
                    open(Intent(AlarmClock.ACTION_SHOW_ALARMS), "فهرست آلارم‌ها باز شد.")
                } else {
                    val time = PersianCommandParameters.parseAlarmTime(command)
                    val hasDayPeriod = PersianIntentEngine.matchesAny(command, "صبح", "شب", "عصر", "ظهر")
                    if (time == null) {
                        reply("زمان آلارم را واضح بگویید؛ مثلاً ساعت ۷:۳۰ صبح.")
                    } else if (time.first in 1..12 && !hasDayPeriod) {
                        reply("منظورتان ساعت ${time.first} صبح است یا شب؟")
                    } else {
                        val hour = when {
                            time.first == 12 && (PersianIntentEngine.matchesAny(command, "شب") ||
                                PersianIntentEngine.matchesAny(command, "صبح")) -> 0
                            time.first in 1..11 && PersianIntentEngine.matchesAny(command, "شب", "عصر") -> time.first + 12
                            else -> time.first
                        }
                        open(
                            Intent(AlarmClock.ACTION_SET_ALARM)
                                .putExtra(AlarmClock.EXTRA_HOUR, hour)
                                .putExtra(AlarmClock.EXTRA_MINUTES, time.second)
                                .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
                            "صفحه تنظیم آلارم باز شد؛ زمان را تأیید کنید."
                        )
                    }
                }
            }
            target == PersianCommandUnderstanding.Target.READ_TEXT -> readVisibleScreenText()
            target == PersianCommandUnderstanding.Target.CAMERA -> open(Intent("android.media.action.IMAGE_CAPTURE"), "دوربین باز شد.")
            target == PersianCommandUnderstanding.Target.MUSIC -> controlMusic(operation)
            target == PersianCommandUnderstanding.Target.MAPS -> {
                val destination = PersianIntentEngine.extractMapDestination(raw)
                val query = URLEncoder.encode(destination, "UTF-8")
                val mapUri = if (destination.isBlank()) Uri.parse("geo:0,0?q=")
                    else Uri.parse("geo:0,0?q=$query")
                open(Intent(Intent.ACTION_VIEW, mapUri), if (destination.isBlank()) "نقشه باز شد." else "نقشه برای $destination باز شد.")
            }
            target == PersianCommandUnderstanding.Target.NOTIFICATIONS -> {
                if (operation == PersianCommandUnderstanding.Operation.READ) {
                    readActiveNotifications()
                } else {
                    open(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                        "تنظیمات اعلان‌های Joyride باز شد."
                    )
                }
            }
            target == PersianCommandUnderstanding.Target.DISPLAY ->
                openSettings(Settings.ACTION_DISPLAY_SETTINGS, "تنظیمات نمایشگر باز شد.")
            target == PersianCommandUnderstanding.Target.SOUND ->
                openSettings(Settings.ACTION_SOUND_SETTINGS, "تنظیمات صدا و زنگ باز شد.")
            target == PersianCommandUnderstanding.Target.STORAGE ->
                openSettings(Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "تنظیمات حافظه دستگاه باز شد.")
            target == PersianCommandUnderstanding.Target.SECURITY ->
                openSettings(Settings.ACTION_SECURITY_SETTINGS, "تنظیمات امنیت و قفل صفحه باز شد.")
            target == PersianCommandUnderstanding.Target.ACCOUNTS ->
                openSettings(Settings.ACTION_SYNC_SETTINGS, "تنظیمات حساب‌ها و همگام‌سازی باز شد.")
            target == PersianCommandUnderstanding.Target.DATA_USAGE ->
                openSettings(Settings.ACTION_DATA_USAGE_SETTINGS, "تنظیمات مصرف اینترنت باز شد.")
            target == PersianCommandUnderstanding.Target.SETTINGS ->
                openSettings(Settings.ACTION_SETTINGS, "تنظیمات باز شد.")
            else -> reply("این فرمان در فهرست دستورات قابل اجرای فعلی حباب پشتیبانی نمی‌شود؛ لطفاً درخواست را دقیق‌تر بیان کنید.")
        }
    }

    private fun searchInternet(term: String) {
        val query = URLEncoder.encode(term, "UTF-8")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
            showStatus("در حال جستجوی «$term»…", STATE_WORKING)
            if (!ScreenTextAccessibilityService.isConnected()) {
                reply("جستجو باز شد؛ برای خواندن خودکار نتایج، دسترسی خواندن صفحه را یک‌بار فعال کنید.")
            } else {
                waitForSearchResults()
            }
        } catch (_: Exception) {
            reply("بازکردن جستجوی اینترنتی ممکن نشد.")
        }
    }

    private fun toggleSpeakerphone(enable: Boolean) {
        if (!ScreenTextAccessibilityService.isConnected()) {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای کنترل بلندگوی تماس و واردکردن اعداد صفحه‌کلید، از بخش Accessibility سرویس Joyride را فعال کنید."
            )
            return
        }
        if (!ScreenTextAccessibilityService.requestSpeakerphoneToggle(enable)) {
            reply("کنترل بلندگوی تماس در دسترس نیست؛ هنگام تماس دوباره فرمان بدهید.")
            return
        }
        showStatus("در حال تغییر بلندگوی تماس…", STATE_WORKING)
        awaitToggleResult("بلندگوی تماس", enable)
    }

    private fun waitForSearchResults(attempt: Int = 0) {
        if (serviceDestroyed) return
        val results = ScreenTextAccessibilityService.readVisibleText().orEmpty()
        if (results.isNotBlank()) {
            reply("نتایج جستجو: " + results.take(2800))
            return
        }
        if (attempt >= 20) {
            reply("صفحه جستجو باز شد، اما متن نتایج از این صفحه قابل خواندن نبود.")
            return
        }
        mainHandler.postDelayed({
            waitForSearchResults(attempt + 1)
        }, 500)
    }

    private fun awaitToggleResult(label: String, enable: Boolean, attempt: Int = 0) {
        if (serviceDestroyed) return
        when (ScreenTextAccessibilityService.consumeToggleResult()) {
            true -> {
                reply(if (enable) "$label روشن شد." else "$label خاموش شد.")
                return
            }
            false -> {
                reply("وضعیت $label تغییر نکرد.")
                return
            }
            null -> Unit
        }
        if (attempt >= 20) {
            ScreenTextAccessibilityService.cancelToggle()
            reply("صفحه تنظیمات $label باز شد، اما تغییر آن تأیید نشد؛ وضعیت را در تنظیمات بررسی کنید.")
            return
        }
        mainHandler.postDelayed({
            awaitToggleResult(label, enable, attempt + 1)
        }, 400)
    }

    private fun toggleSetting(action: String, aliases: List<String>, enable: Boolean, label: String) {
        if (!ScreenTextAccessibilityService.requestToggle(aliases, enable)) {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای تغییر خودکار $label، سرویس Accessibility را از صفحه دسترسی‌های Joyride فعال کنید؛ سپس فرمان را تکرار کنید."
            )
            return
        }
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            showStatus("در حال تغییر $label…", STATE_WORKING)
            awaitToggleResult(label, enable)
        } catch (_: Exception) {
            ScreenTextAccessibilityService.cancelToggle()
            reply("بازکردن تنظیمات $label ممکن نشد.")
        }
    }

    private fun promoteForMediaPlayback() {
        if (Build.VERSION.SDK_INT >= 34) {
            val types = android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            startForeground(NOTIFICATION_ID, lastNotification, types)
        } else if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                lastNotification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        }
    }

    private fun demoteFromMediaPlayback() {
        if (Build.VERSION.SDK_INT >= 34) {
            runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    lastNotification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            }
        } else if (Build.VERSION.SDK_INT >= 29) {
            runCatching { startForeground(NOTIFICATION_ID, lastNotification) }
        }
    }

    private fun readActiveNotifications() {
        when (val summaries = MediaControlNotificationListener.activeSummaries()) {
            null -> openSettings(
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS,
                "برای خواندن اعلان‌ها، دسترسی اعلان‌های Joyride را فعال کنید و سپس دوباره فرمان بدهید."
            )
            else -> {
                if (summaries.isEmpty()) {
                    replyTransient("اعلان فعالی برای خواندن پیدا نشد.")
                } else {
                    replyTransient("اعلان‌های اخیر: " + summaries.joinToString("؛ "))
                }
            }
        }
    }

    /** Notification contents are spoken on demand but deliberately excluded from saved conversation memory. */
    private fun replyTransient(message: String) {
        if (serviceDestroyed) return
        refreshPendingInteractionTimeout()
        lastReplyMessage = message
        showStatus(message, STATE_WORKING)
        if (speechReady) tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "bubble_transient_reply")
        else {
            setBubbleState(STATE_IDLE, message)
            if (!finishStandaloneSession()) scheduleContinuousListening()
        }
    }

    private fun openEmailDraft(command: String) {
        val address = Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)
            .find(command)?.value
        if (address.isNullOrBlank()) {
            reply("برای نوشتن ایمیل، نشانی گیرنده را هم بگویید؛ مثلاً «به ali@example.com ایمیل بزن».")
            return
        }
        val subject = Regex("""موضوع\s+(.+?)(?=\s+متن\s+|$)""")
            .find(command)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val body = Regex("""متن\s+(.+)$""")
            .find(command)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null)).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        }
        open(intent, "پیش‌نویس ایمیل باز شد؛ گیرنده و متن را بررسی کنید و ارسال نهایی را خودتان انجام دهید.")
    }
    private fun createReminder(command: String) {
        val details = PersianCommandParameters.parseCalendarEvent(command)
        if (details == null || details.dayOffset == null || details.time == null) {
            reply("برای یادآوری، موضوع و روز و ساعت را مشخص کنید؛ مثلاً «فردا ساعت ۹ صبح یادم بنداز با علی تماس بگیر».")
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای نمایش یادآوری در زمان مقرر، مجوز اعلان‌ها را فعال کنید و سپس فرمان یادآوری را تکرار کنید."
            )
            return
        }
        val (spokenHour, minute) = details.time
        val hasDayPeriod = PersianIntentEngine.matchesAny(command, "صبح", "شب", "عصر", "ظهر")
        if (spokenHour in 1..12 && !hasDayPeriod) {
            reply("برای زمان یادآوری، صبح یا عصر بودن ساعت را هم مشخص کنید؛ مثلاً ساعت ۳ عصر.")
            return
        }
        val hour = when {
            spokenHour == 12 && PersianIntentEngine.matchesAny(command, "شب", "صبح") -> 0
            spokenHour in 1..11 && PersianIntentEngine.matchesAny(command, "شب", "عصر") -> spokenHour + 12
            else -> spokenHour
        }
        val trigger = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_YEAR, details.dayOffset)
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        if (trigger <= System.currentTimeMillis()) {
            reply("این زمان گذشته است؛ لطفاً یک روز و ساعت در آینده برای یادآوری بگویید.")
            return
        }
        runCatching {
            ReminderScheduler.schedule(this, details.title, trigger)
        }.onSuccess {
            val day = when (details.dayOffset) {
                0 -> "امروز"
                1 -> "فردا"
                2 -> "پس‌فردا"
                else -> "روز انتخاب‌شده"
            }
            reply("یادآوری «${details.title}» برای $day ساعت ${"%02d:%02d".format(hour, minute)} ثبت شد. اعلان در زمان مقرر نمایش داده می‌شود.")
        }.onFailure {
            reply("ثبت یادآوری ممکن نشد؛ تنظیمات اعلان‌ها و باتری گوشی را بررسی کنید.")
        }
    }

    private fun listReminders() {
        val reminders = ReminderScheduler.list(this)
        if (reminders.isEmpty()) {
            replyTransient("یادآوری فعالی ثبت نشده است.")
            return
        }
        val dateFormat = android.icu.text.DateFormat.getDateTimeInstance(
            android.icu.text.DateFormat.MEDIUM,
            android.icu.text.DateFormat.SHORT,
            Locale.forLanguageTag("fa-IR-u-ca-persian")
        )
        val summary = reminders.take(10).joinToString("؛ ") { reminder ->
            "«${reminder.title}» در ${dateFormat.format(Date(reminder.triggerAtMillis))}"
        }
        val suffix = if (reminders.size > 10) "؛ و ${reminders.size - 10} مورد دیگر" else ""
        replyTransient("یادآوری‌های ثبت‌شده: $summary$suffix")
    }

    private fun createCalendarEvent(command: String) {
        val details = PersianCommandParameters.parseCalendarEvent(command)
        if (details == null) {
            reply("عنوان رویداد را مشخص کنید؛ مثلاً «جلسه با علی فردا ساعت ۱۵ را در تقویم ثبت کن».")
            return
        }
        val now = java.util.Calendar.getInstance()
        details.dayOffset?.let { now.add(java.util.Calendar.DAY_OF_YEAR, it) }
        val eventIntent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, details.title)
        if (details.time != null) {
            val (spokenHour, minute) = details.time
            val hasDayPeriod = PersianIntentEngine.matchesAny(command, "صبح", "شب", "عصر", "ظهر")
            if (spokenHour in 1..12 && !hasDayPeriod) {
                reply("برای زمان جلسه، صبح یا عصر بودن ساعت را هم مشخص کنید؛ مثلاً ساعت ۳ عصر.")
                return
            }
            val hour = when {
                spokenHour == 12 && (PersianIntentEngine.matchesAny(command, "شب", "صبح")) -> 0
                spokenHour in 1..11 && PersianIntentEngine.matchesAny(command, "شب", "عصر") -> spokenHour + 12
                else -> spokenHour
            }
            now.set(java.util.Calendar.HOUR_OF_DAY, hour)
            now.set(java.util.Calendar.MINUTE, minute)
            now.set(java.util.Calendar.SECOND, 0)
            now.set(java.util.Calendar.MILLISECOND, 0)
            val begin = now.timeInMillis
            eventIntent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, begin + 60L * 60L * 1000L)
        } else if (details.dayOffset != null) {
            now.set(java.util.Calendar.HOUR_OF_DAY, 0)
            now.set(java.util.Calendar.MINUTE, 0)
            now.set(java.util.Calendar.SECOND, 0)
            now.set(java.util.Calendar.MILLISECOND, 0)
            val begin = now.timeInMillis
            now.add(java.util.Calendar.DAY_OF_YEAR, 1)
            eventIntent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, now.timeInMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        }
        open(eventIntent, "فرم رویداد «${details.title}» آماده شد؛ زمان و جزئیات را بررسی و خودتان ذخیره کنید.")
    }

    private fun controlMusic(operation: PersianCommandUnderstanding.Operation) {
        if (operation == PersianCommandUnderstanding.Operation.PLAY ||
            operation == PersianCommandUnderstanding.Operation.OPEN ||
            operation == PersianCommandUnderstanding.Operation.UNSPECIFIED
        ) {
            startMusicPlayback()
            return
        }
        val controller = runCatching {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager.getActiveSessions(ComponentName(this, MediaControlNotificationListener::class.java))
                .firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: manager.getActiveSessions(ComponentName(this, MediaControlNotificationListener::class.java)).firstOrNull()
        }.getOrNull()
        if (controller == null) {
            reply("برنامه‌ای در حال پخش موسیقی نیست یا دسترسی اعلان‌ها فعال نشده است.")
            return
        }
        val controls = controller.transportControls
        val action: () -> Unit = when (operation) {
            PersianCommandUnderstanding.Operation.PAUSE -> ({ controls.pause() })
            PersianCommandUnderstanding.Operation.NEXT -> ({ controls.skipToNext() })
            PersianCommandUnderstanding.Operation.PREVIOUS -> ({ controls.skipToPrevious() })
            else -> {
                reply("این فرمان کنترل موسیقی پشتیبانی نمی‌شود.")
                return
            }
        }
        runCatching { action() }
            .onSuccess {
                val message = when (operation) {
                    PersianCommandUnderstanding.Operation.PAUSE -> "درخواست توقف پخش به برنامه موسیقی ارسال شد."
                    PersianCommandUnderstanding.Operation.NEXT -> "درخواست رفتن به آهنگ بعدی ارسال شد."
                    else -> "درخواست رفتن به آهنگ قبلی ارسال شد."
                }
                reply(message)
            }
            .onFailure { reply("برنامه موسیقی این فرمان را نپذیرفت.") }
    }

    private fun startMusicPlayback() {
        val controller = runCatching {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            manager.getActiveSessions(ComponentName(this, MediaControlNotificationListener::class.java))
                .firstOrNull { it.playbackState?.state != PlaybackState.STATE_PLAYING }
                ?: manager.getActiveSessions(ComponentName(this, MediaControlNotificationListener::class.java)).firstOrNull()
        }.getOrNull()
        if (controller != null) {
            runCatching { controller.transportControls.play() }
                .onSuccess {
                    showStatus("درخواست پخش به برنامه موسیقی ارسال شد.", STATE_WORKING)
                    mainHandler.postDelayed({
                        if (serviceDestroyed) return@postDelayed
                        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) {
                            reply("موسیقی در حال پخش است.")
                        } else {
                            reply("درخواست پخش ارسال شد؛ برنامه موسیقی هنوز شروع پخش را تأیید نکرده است.")
                        }
                    }, 700)
                }
                .onFailure { reply("کنترل پخش در برنامه موسیقی در دسترس نیست.") }
            return
        }

        val selectedUri = getSharedPreferences("assistant_music", MODE_PRIVATE)
            .getString("selected_uri", null)?.let(Uri::parse)
        if (selectedUri != null && playMusicUri(selectedUri, "آهنگ انتخاب‌شده")) return

        if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            if (playNewestLocalTrack()) return
        } else {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای پخش بدون لمس گوشی، یک‌بار از بخش دسترسی‌ها یک آهنگ انتخاب کنید؛ بعداً با گفتن «آهنگ بزار» پخش می‌شود."
            )
            return
        }

        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
        if (launch.resolveActivity(packageManager) != null) {
            open(launch, "فایل موسیقی پیدا نشد؛ برنامه پخش موسیقی باز شد.")
        } else {
            reply("آهنگ ذخیره‌شده یا برنامه موسیقی سازگار پیدا نشد.")
        }
    }

    private fun playNewestLocalTrack(): Boolean {
        val track = runCatching {
            contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                if (!cursor.moveToFirst()) null
                else {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
                    val title = cursor.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)).orEmpty()
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id) to title
                }
            }
        }.getOrNull() ?: return false
        return playMusicUri(track.first, track.second)
    }

    private fun playMusicUri(uri: Uri, title: String): Boolean {
        return runCatching {
            runCatching { localMusicPlayer?.release() }
            val player = MediaPlayer()
            localMusicPlayer = player
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            player.setDataSource(this, uri)
            player.setOnPreparedListener { prepared ->
                if (serviceDestroyed) {
                    prepared.release()
                    return@setOnPreparedListener
                }
                prepared.start()
                reply("در حال پخش ${title.ifBlank { "آهنگ انتخاب‌شده" }}.")
            }
            player.setOnCompletionListener { completed ->
                if (serviceDestroyed || localMusicPlayer !== completed) {
                    runCatching { completed.release() }
                    return@setOnCompletionListener
                }
                runCatching { completed.release() }
                localMusicPlayer = null
                demoteFromMediaPlayback()
            }
            player.setOnErrorListener { failed, _, _ ->
                if (serviceDestroyed || localMusicPlayer !== failed) {
                    runCatching { failed.release() }
                    return@setOnErrorListener true
                }
                runCatching { failed.release() }
                localMusicPlayer = null
                demoteFromMediaPlayback()
                reply("پخش این فایل موسیقی ناموفق بود؛ یک آهنگ دیگر انتخاب کنید.")
                true
            }
            promoteForMediaPlayback()
            player.prepareAsync()
            showStatus("در حال آماده‌سازی آهنگ…", STATE_WORKING)
            true
        }.getOrElse {
            localMusicPlayer?.runCatching { release() }
            localMusicPlayer = null
            demoteFromMediaPlayback()
            false
        }
    }

    private fun readVisibleScreenText() {
        if (!ScreenTextAccessibilityService.isConnected()) {
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای خواندن متن صفحه، از بخش Accessibility در صفحه دسترسی‌های برنامه، سرویس Joyride را فعال کنید؛ سپس فرمان را تکرار کنید."
            )
            return
        }
        val text = ScreenTextAccessibilityService.readVisibleText()
        if (text.isNullOrBlank()) {
            reply("در این صفحه متن قابل خواندن پیدا نشد؛ ممکن است محتوای برنامه تصویری یا محافظت‌شده باشد.")
            return
        }
        val spoken = text.take(3500)
        lastReplyMessage = if (spoken.length < text.length) {
            "متن صفحه طولانی بود؛ بخش ابتدایی آن خوانده شد."
        } else {
            "خواندن متن صفحه تمام شد."
        }
        showStatus("در حال خواندن متن صفحه…", STATE_WORKING)
        if (speechReady) {
            tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "screen_text_read")
        } else {
            reply("صدای فارسی آماده نیست. متن صفحه: $spoken")
        }
    }

    private fun requireContactsPermission(): Boolean {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) return true
        open(
            Intent(this, AssistantPermissionActivity::class.java),
            "برای یافتن مخاطب، یک‌بار اجازه مخاطبین را فعال کنید و سپس فرمان را تکرار کنید."
        )
        return false
    }

    private fun findContactNumbers(name: String): List<String>? {
        if (!requireContactsPermission()) return null
        return runCatching {
            val filterUri = Uri.withAppendedPath(
                ContactsContract.CommonDataKinds.Phone.CONTENT_FILTER_URI,
                Uri.encode(name)
            )
            contentResolver.query(
                filterUri,
                arrayOf(ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                buildList {
                    while (cursor.moveToNext()) {
                        val displayName = cursor.getString(nameIndex).orEmpty()
                        val number = PersianIntentEngine.normalizePhoneNumber(cursor.getString(numberIndex).orEmpty())
                        if (number.isNotBlank() && PersianIntentEngine.contactNameMatches(displayName, name)) add(number)
                    }
                }.distinct()
            } ?: emptyList()
        }.getOrElse {
            reply("خواندن مخاطبین ممکن نشد؛ مجوز مخاطبین را بررسی کنید.")
            null
        }
    }

    /** Reads a phone number only for an explicitly named contact lookup request. */
    private fun readContactNumber(raw: String) {
        val name = PersianIntentEngine.extractContactLookupName(raw)
        if (name.isNullOrBlank()) {
            replyTransient("نام مخاطب را مشخص کنید؛ مثلاً «شماره علی چنده؟».")
            return
        }
        val numbers = findContactNumbers(name) ?: return
        when (numbers.size) {
            0 -> replyTransient("مخاطبی با نام «$name» پیدا نشد.")
            1 -> replyTransient("شماره ثبت‌شده برای «$name» این است: ${numbers.single()}")
            else -> replyTransient("برای «$name» چند شماره ثبت شده است؛ برای حفظ دقت، شماره اصلی را در مخاطبین مشخص کنید.")
        }
    }

    private fun placeCall(number: String) {
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingDtmfDigits = null
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای تماس مستقیم، یک‌بار اجازه برقراری تماس را فعال کنید؛ سپس فرمان تماس را تکرار کنید."
            )
            return
        }
        val callUri = Uri.parse("tel:$number")
        val placed = runCatching {
            getSystemService(TelecomManager::class.java).placeCall(callUri, android.os.Bundle())
        }.isSuccess
        if (placed) {
            reply("در حال برقراری تماس…")
            startPendingDtmf()
        } else {
            val fallbackStarted = runCatching {
                startActivity(Intent(Intent.ACTION_CALL, callUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (fallbackStarted) {
                reply("در حال برقراری تماس…")
                startPendingDtmf()
            } else {
                pendingDtmfDigits = null
                reply("برقراری تماس ممکن نشد.")
            }
        }
    }

    private fun startPendingDtmf() {
        val digits = pendingDtmfDigits ?: return
        pendingDtmfDigits = null
        if (!ScreenTextAccessibilityService.requestDtmf(digits)) {
            reply("تماس برقرار شد؛ برای وارد کردن اعداد $digits، صفحه‌کلید تماس را باز کنید و اعداد را دستی بزنید. برای کنترل خودکار، Accessibility باید فعال باشد.")
            return
        }
        showStatus("تماس برقرار شد؛ منتظر صفحه‌کلید تماس برای واردکردن اعداد هستم…", STATE_WORKING)
        awaitDtmfResult(digits)
    }

    private fun awaitDtmfResult(digits: String, attempt: Int = 0) {
        if (serviceDestroyed) return
        when (ScreenTextAccessibilityService.consumeDtmfResult()) {
            true -> {
                reply("اعداد در صفحه‌کلید تماس وارد شدند.")
                return
            }
            false -> {
                ScreenTextAccessibilityService.cancelDtmf()
                reply("واردکردن خودکار اعداد انجام نشد؛ لطفاً آن‌ها را دستی وارد کنید.")
                return
            }
            null -> Unit
        }
        if (attempt >= 40) {
            ScreenTextAccessibilityService.cancelDtmf()
            reply("صفحه‌کلید تماس قابل‌شناسایی نبود؛ لطفاً اعداد $digits را پس از اتصال تماس دستی وارد کنید.")
            return
        }
        mainHandler.postDelayed({
            awaitDtmfResult(digits, attempt + 1)
        }, 500)
    }

    private fun placeCallToContact(name: String) {
        val numbers = findContactNumbers(name) ?: run {
            pendingDtmfDigits = null
            return
        }
        when (numbers.size) {
            0 -> {
                pendingDtmfDigits = null
                reply("مخاطبی با نام «$name» پیدا نشد.")
            }
            1 -> placeCall(numbers.single())
            else -> {
                pendingDtmfDigits = null
                reply("برای «$name» چند شماره پیدا شد؛ ابتدا شماره اصلی را در مخاطبین مشخص کنید.")
            }
        }
    }

    private fun externalMessageTarget(raw: String): Pair<String, String>? {
        val text = PersianIntentEngine.canonicalize(raw)
        return when {
            PersianIntentEngine.matchesAny(text, "واتساپ", "واتس اپ", "whatsapp") ->
                "com.whatsapp" to "واتساپ"
            PersianIntentEngine.matchesAny(text, "تلگرام", "telegram") ->
                "org.telegram.messenger" to "تلگرام"
            else -> null
        }
    }

    private fun prepareExternalMessage(raw: String, packageName: String, label: String) {
        val body = PersianIntentEngine.extractExplicitMessageBody(raw).trim()
        if (body.isBlank()) {
            replyTransient("متن پیام را هم مشخص کنید؛ مثلاً «در $label پیام بده متن سلام».")
            return
        }
        pendingExternalMessagePackage = packageName
        pendingExternalMessageBody = body
        pendingExternalMessageLabel = label
        pendingConfirmation = PersianCommandUnderstanding.understand(raw)
        pendingConfirmationText = raw
        pendingCallConfirmation = false
        refreshPendingInteractionTimeout()
        replyTransient("متن پیام در $label آمادهٔ بازشدن است. آیا صفحهٔ نوشتن پیام را باز کنم؟ برای تأیید بگویید بله؛ برای لغو بگویید نه.")
    }

    private fun openExternalMessageDraft(packageName: String, body: String, label: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
            .onSuccess {
                replyTransient("صفحهٔ اشتراک‌گذاری $label باز شد؛ گیرنده را انتخاب کنید و ارسال نهایی را در خود برنامه انجام دهید.")
            }
            .onFailure {
                replyTransient("$label روی گوشی نصب نیست یا امکان بازکردن آن وجود ندارد.")
            }
    }

    private fun prepareSmsToContact(name: String, body: String) {
        val numbers = findContactNumbers(name) ?: return
        when (numbers.size) {
            0 -> reply("مخاطبی با نام «$name» پیدا نشد.")
            1 -> prepareSms(numbers.single(), body)
            else -> reply("برای «$name» چند شماره پیدا شد؛ ابتدا شماره موردنظر را در مخاطبین مشخص کنید.")
        }
    }

    private fun prepareSms(destination: String, body: String) {
        if (body.isBlank()) {
            pendingSmsDestination = destination
            pendingSmsBody = ""
            reply("متن پیامک را بگویید.")
            return
        }
        pendingSmsDestination = destination
        pendingSmsBody = body.trim()
        reply("این پیامک ارسال شود؟ متن: ${pendingSmsBody}. برای ارسال بگویید بله؛ برای لغو بگویید نه.")
    }

    private fun clearPendingSms() {
        pendingSmsDestination = null
        pendingSmsBody = ""
        refreshPendingInteractionTimeout()
    }

    @Suppress("DEPRECATION")
    private fun sendSms(destination: String, body: String) {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            pendingSmsDestination = destination
            pendingSmsBody = body
            open(
                Intent(this, AssistantPermissionActivity::class.java),
                "برای ارسال پیامک، یک‌بار اجازه پیامک را فعال کنید؛ سپس به حباب برگردید و بگویید بله."
            )
            return
        }
        try {
            val manager = SmsManager.getDefault()
            val parts = manager.divideMessage(body)
            val requestBase = System.currentTimeMillis().toInt()
            fun statusIntent(action: String, requestCode: Int): PendingIntent =
                PendingIntent.getBroadcast(
                    this,
                    requestCode,
                    Intent(this, SmsStatusReceiver::class.java).setAction(action),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            if (parts.size <= 1) {
                manager.sendTextMessage(
                    destination,
                    null,
                    body,
                    statusIntent(SmsStatusReceiver.ACTION_SENT, requestBase),
                    statusIntent(SmsStatusReceiver.ACTION_DELIVERED, requestBase + 1)
                )
            } else {
                val sentIntents = ArrayList<PendingIntent>().apply {
                    parts.indices.forEach { add(statusIntent(SmsStatusReceiver.ACTION_SENT, requestBase + it)) }
                }
                val deliveredIntents = ArrayList<PendingIntent>().apply {
                    parts.indices.forEach { add(statusIntent(SmsStatusReceiver.ACTION_DELIVERED, requestBase + 100 + it)) }
                }
                manager.sendMultipartTextMessage(destination, null, parts, sentIntents, deliveredIntents)
            }
            reply("درخواست ارسال پیامک ثبت شد؛ نتیجه ارسال و در صورت پشتیبانی اپراتور، تحویل آن در اعلان‌ها مشخص می‌شود.")
        } catch (_: SecurityException) {
            pendingSmsDestination = destination
            pendingSmsBody = body
            reply("اندروید اجازه ارسال پیامک نداد؛ مجوز پیامک را در دسترسی‌های دستیار فعال کنید.")
        } catch (_: Exception) {
            reply("ارسال پیامک از طریق سرویس گوشی ناموفق بود.")
        }
    }

    private fun answerDateTimeIfRequested(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        val asksDate = PersianDateTimeIntent.isDateQuestion(text)
        val asksTime = PersianDateTimeIntent.isTimeQuestion(text)
        if (!asksDate && !asksTime) return false

        val now = System.currentTimeMillis()
        val date = android.icu.text.DateFormat.getDateInstance(
            android.icu.text.DateFormat.FULL,
            Locale.forLanguageTag("fa-IR-u-ca-persian")
        ).format(Date(now))
        val time = android.icu.text.DateFormat.getTimeInstance(
            android.icu.text.DateFormat.SHORT,
            Locale.forLanguageTag("fa-IR")
        ).format(Date(now))
        val answer = when {
            asksDate && asksTime -> "امروز $date است و ساعت $time است."
            asksDate -> "امروز $date است."
            else -> "الان ساعت $time است."
        }
        reply(answer)
        return true
    }

    private fun askLocalQuestion(raw: String) {
        if (serviceDestroyed) return
        val context = memory.recent().takeLast(8).joinToString("\n") { "${it.first}: ${it.second}" }
        val preferences = memory.savedPreferences()
        val preferenceContext = if (preferences.isEmpty()) "" else
            "\nترجیحات صریحاً ذخیره‌شده کاربر:\n" + preferences.joinToString("\n") { "- $it" }
        localModel.ask("به فارسی کوتاه پاسخ بده. گفتگو:\n$context$preferenceContext\nپرسش: $raw") { answer ->
            reply(answer ?: "برای پاسخ هوشمند، ابتدا مدل آفلاین را از صفحه اصلی برنامه وارد کنید.")
        }
    }

    private fun adjustBrightness(delta: Int) {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.System.canWrite(this)) {
            open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName")),
                "برای تغییر مستقیم روشنایی، مجوز «تغییر تنظیمات سیستم» را فعال کنید.")
            return
        }
        runCatching {
            val current = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val updated = (current + delta).coerceIn(10, 255)
            check(Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, updated)) {
                "Android rejected the brightness setting"
            }
        }.onSuccess {
            reply(if (delta > 0) "روشنایی صفحه افزایش یافت." else "روشنایی صفحه کاهش یافت.")
        }.onFailure {
            openSettings(Settings.ACTION_DISPLAY_SETTINGS, "تغییر مستقیم روشنایی ممکن نشد؛ تنظیمات نمایشگر باز شد.")
        }
    }

    private fun audio() = getSystemService(AUDIO_SERVICE) as AudioManager

    private fun openSettings(action: String, message: String) = open(Intent(action), message)

    private fun open(intent: Intent, message: String) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            reply(message)
        } catch (_: Exception) {
            reply("اجرای این عملیات در اندروید ممکن نشد.")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val bubbleEnabled = isBubbleEnabled()
        if (!bubbleEnabled && intent?.action != ACTION_LISTEN &&
            intent?.action != ACTION_STOP_LISTENING
        ) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (bubbleEnabled && bubble == null &&
            (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this))
        ) showBubble()
        when (intent?.action) {
            ACTION_LISTEN -> beginListening()
            ACTION_STOP_LISTENING -> {
                stopListening()
                if (!bubbleEnabled) finishStandaloneSession()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        // Ignore asynchronous recognizer/model/TTS callbacks after service teardown begins.
        serviceDestroyed = true
        // Cancel every delayed poll/retry (search, settings, DTMF, media and listening)
        // so callbacks cannot outlive this service instance.
        mainHandler.removeCallbacksAndMessages(null)
        commandGeneration++
        continuousListenHandler.removeCallbacks(pendingConfirmationTimeout)
        pendingConfirmation = null
        pendingConfirmationText = ""
        pendingExternalMessagePackage = null
        pendingExternalMessageBody = ""
        pendingExternalMessageLabel = ""
        continuousListenHandler.removeCallbacks(continuousListenRunnable)
        listening = false
        ScreenTextAccessibilityService.cancelToggle()
        ScreenTextAccessibilityService.cancelDtmf()
        pendingDtmfDigits = null
        runCatching { offlineAsr?.close() }
        offlineAsr = null
        runCatching { localMusicPlayer?.release() }
        localMusicPlayer = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        runCatching { localModel.close() }
        bubble?.let { view -> runCatching { windowManager?.removeView(view) } }
        statusView?.let { view -> runCatching { windowManager?.removeView(view) } }
        bubble = null
        statusView = null
        bubbleParams = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
