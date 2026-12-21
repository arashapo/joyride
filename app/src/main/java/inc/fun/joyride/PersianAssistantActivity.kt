package inc.`fun`.joyride

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/**
 * Offline intent router. Speech recognition is supplied by Android's installed
 * recognition service; intent matching and command execution remain on-device.
 */
class PersianAssistantActivity : Activity(), TextToSpeech.OnInitListener {
    companion object {
        private const val TINY_AVA_ENGINE_PACKAGE = "com.oncillaai.tinyava"
        private const val TINY_AVA_RELEASES_URL = "https://github.com/mallahyari/tiny-ava/releases/latest"
    }
    private var tts: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var listen: Button
    private lateinit var modelButton: Button
    private lateinit var bubbleButton: Button
    private lateinit var preferenceMemoryButton: Button
    private lateinit var conversationModeButton: Button
    private var continuousConversationEnabled = false
    private var activityVisible = false
    private lateinit var localModel: LocalModelAssistant
    private var overlayPermissionPrompted = false
    private var pendingAutoListen = false
    private var bubbleMode = false
    private lateinit var conversationMemory: ConversationMemory

    override fun onCreate(savedInstanceState: Bundle?) {
        bubbleMode = intent.getBooleanExtra("BUBBLE_MODE", false)
        if (bubbleMode) setTheme(R.style.BubbleAssistant)
        super.onCreate(savedInstanceState)
        ReminderScheduler.rescheduleAll(this)
        tts = if (isPackageInstalled(TINY_AVA_ENGINE_PACKAGE)) {
            runCatching { TextToSpeech(this, this, TINY_AVA_ENGINE_PACKAGE) }
                .getOrElse { TextToSpeech(this, this) }
        } else {
            TextToSpeech(this, this)
        }
        conversationMemory = ConversationMemory(this)
        localModel = LocalModelAssistant.acquire(this)
        pendingAutoListen = intent.getBooleanExtra("AUTO_LISTEN", false)
        continuousConversationEnabled = getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
            .getBoolean("continuous_listening", false)
        if (bubbleMode) buildBubbleUi() else buildUi()
        if (bubbleMode) {
            window.setBackgroundDrawableResource(android.R.color.transparent)
            window.setDimAmount(0f)
            window.setLayout((300 * resources.displayMetrics.density).toInt(), android.view.WindowManager.LayoutParams.WRAP_CONTENT)
            window.attributes = window.attributes.apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; y = (90 * resources.displayMetrics.density).toInt() }
        }
        localModel.loadExisting { message -> if (!isFinishing && !isDestroyed) status.text = message }
        startOrRequestFloatingBubble()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (pendingAutoListen) requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            else status.text = "برای شروع گفتار، دکمه میکروفون را بزنید؛ مجوز فقط هنگام نیاز درخواست می‌شود."
        }
        if (pendingAutoListen && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            window.decorView.post { startListening() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bubbleMode = intent.getBooleanExtra("BUBBLE_MODE", bubbleMode)
        if (intent.getBooleanExtra("AUTO_LISTEN", false)) {
            pendingAutoListen = true
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                window.decorView.post { startListening() }
            } else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean =
        runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess

    private fun isBubbleEnabled(): Boolean =
        getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE).getBoolean("enabled", true)

    private fun startOrRequestFloatingBubble() {
        if (!isBubbleEnabled()) return
        if (android.os.Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            if (!overlayPermissionPrompted) {
                overlayPermissionPrompted = true
                status.text = "برای نمایش گوی شناور، اجازه نمایش روی برنامه‌ها را فعال کنید."
                runCatching {
                    startActivityForResult(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName)), 43
                    )
                }
            }
            return
        }
        val serviceIntent = Intent(this, AssistantBubbleService::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
    }

    override fun onResume() {
        super.onResume()
        activityVisible = true
        // Retry overdue reminders that previously could not notify because
        // notifications were disabled or AlarmManager registration failed.
        ReminderScheduler.retryDueReminders(this)
        if (continuousConversationEnabled && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            window.decorView.post { if (continuousConversationEnabled) startListening() }
        }
        if (isBubbleEnabled() && (android.os.Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this))) {
            val serviceIntent = Intent(this, AssistantBubbleService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
        }
    }

    private fun buildBubbleUi() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(22, 18, 22, 18)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xF21A2638.toInt())
                cornerRadius = 24f * resources.displayMetrics.density
                setStroke((1 * resources.displayMetrics.density).toInt(), 0x887FAAFF.toInt())
            }
        }
        status = TextView(this).apply {
            text = "در حال آماده‌سازی دستیار…"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.WHITE)
        }
        transcript = TextView(this).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(0xFFD4DCE8.toInt())
        }
        val close = Button(this).apply {
            text = "بستن"
            setOnClickListener { finish() }
        }
        panel.addView(status)
        panel.addView(transcript)
        panel.addView(close)
        setContentView(panel)
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 28)
            setBackgroundColor(0xFF101827.toInt())
        }
        val title = TextView(this).apply {
            text = "همراه فارسی"
            textSize = 30f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "دستیار محلی آماده است"
            textSize = 16f
            setTextColor(0xFF9CC7FF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 24)
        }
        listen = Button(this).apply {
            text = "🎙 شروع فرمان صوتی"
            textSize = 18f
            setOnClickListener { startListening() }
        }
        transcript = TextView(this).apply {
            text = conversationMemory.recent().takeLast(8).joinToString("\n") { (role, message) ->
                (if (role == "user") "شما: " else "دستیار: ") + message
            }.ifBlank { "فرمان‌های فارسی را بگویید یا از دکمه استفاده کنید." }
            textSize = 17f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(8, 24, 8, 24)
        }
        val help = TextView(this).apply {
            text = "نمونه: وای‌فای، بلوتوث، تنظیمات، دوربین، ساعت، آهنگ، جستجوی اینترنت، صدای بیشتر، باز کردن نقشه"
            textSize = 14f
            setTextColor(0xFFB8C4D8.toInt())
            setPadding(8, 16, 8, 16)
        }
        root.addView(title)
        root.addView(status)
        root.addView(listen)
        conversationModeButton = Button(this).apply {
            text = if (continuousConversationEnabled) "توقف گفتگوی صوتی پیوسته"
                else "گفتگوی صوتی پیوسته (تا وقتی برنامه باز است)"
            setOnClickListener {
                continuousConversationEnabled = !continuousConversationEnabled
                text = if (continuousConversationEnabled) {
                    "توقف گفتگوی صوتی پیوسته"
                } else {
                    "گفتگوی صوتی پیوسته (تا وقتی برنامه باز است)"
                }
                getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
                    .edit().putBoolean("continuous_listening", continuousConversationEnabled).apply()
                if (continuousConversationEnabled) {
                    status.text = "گفتگوی پیوسته فعال است؛ برای توقف، همین دکمه را بزنید."
                    startListening()
                } else {
                    startService(Intent(this@PersianAssistantActivity, AssistantBubbleService::class.java)
                        .setAction(AssistantBubbleService.ACTION_STOP_LISTENING))
                    status.text = "گفتگوی پیوسته متوقف شد."
                }
            }
        }
        root.addView(conversationModeButton)
        val installVoiceButton = Button(this).apply {
            text = "نصب یا انتخاب صدای زنانه فارسی آفلاین"
            setOnClickListener {
                val engineApp = packageManager.getLaunchIntentForPackage(TINY_AVA_ENGINE_PACKAGE)
                if (engineApp != null) {
                    startActivity(engineApp)
                    status.text = "آوا باز شد؛ صدای پریسا یا مانا را انتخاب کنید. Joyride موتور آوا را مستقیماً به‌کار می‌گیرد."
                } else {
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(TINY_AVA_RELEASES_URL)))
                        status.text = "برای صدای زنانه فارسی آفلاین، موتور tiny-ava را نصب کنید؛ پس از نصب، Joyride آن را خودکار شناسایی می‌کند."
                    }.onFailure {
                        say("صفحه دریافت موتور صدای آفلاین باز نشد.")
                    }
                }
            }
        }
        root.addView(installVoiceButton)
        bubbleButton = Button(this).apply {
            text = if (isBubbleEnabled()) "خاموش کردن گوی شناور" else "فعال کردن گوی شناور"
            setOnClickListener {
                val enabled = !isBubbleEnabled()
                getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE)
                    .edit().putBoolean("enabled", enabled).apply()
                if (enabled) {
                    bubbleButton.text = "خاموش کردن گوی شناور"
                    startOrRequestFloatingBubble()
                    status.text = "درخواست فعال‌سازی گوی شناور ثبت شد."
                } else {
                    stopService(Intent(this@PersianAssistantActivity, AssistantBubbleService::class.java))
                    bubbleButton.text = "فعال کردن گوی شناور"
                    status.text = "گوی شناور خاموش شد؛ دستیار از داخل برنامه در دسترس است."
                }
            }
        }
        root.addView(bubbleButton)
        val permissionsButton = Button(this).apply {
            text = "🔐 مدیریت دسترسی‌های دستیار"
            setOnClickListener {
                startActivity(Intent(this@PersianAssistantActivity, AssistantPermissionActivity::class.java))
            }
        }
        root.addView(permissionsButton)
        modelButton = Button(this).apply {
            text = "🧠 انتخاب مدل هوش مصنوعی آفلاین"
            setOnClickListener {
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                runCatching { startActivityForResult(picker, 44) }
                    .onFailure { say("انتخاب فایل مدل ممکن نشد.") }
            }
        }
        root.addView(modelButton)
        val modelGuide = TextView(this).apply {
            text = "مدل پیشنهادی کم‌حجم: Gemma 3 270M IT با قالب LiteRT-LM؛ برای دسته‌بندی فرمان‌های فارسی از مدل محلی استفاده می‌شود. فایل مدل جدا از APK است و حداکثر ۵۰۰ مگابایت (۵۰۰٬۰۰۰٬۰۰۰ بایت) است. این مدل کوچک است و فهم پیچیدهٔ فارسی آن باید روی دستگاه آزمایش شود."
            textSize = 13f
            setTextColor(0xFFB8C4D8.toInt())
            setPadding(8, 8, 8, 8)
        }
        root.addView(modelGuide)
        val modelSourceButton = Button(this).apply {
            text = "مشاهده مدل پیشنهادی"
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/litert-community/gemma-3-270m-it")))
                }.onFailure { say("صفحه مدل باز نشد.") }
            }
        }
        root.addView(modelSourceButton)
        val clearMemoryButton = Button(this).apply {
            text = "پاک کردن حافظه گفتگو"
            setOnClickListener {
                AlertDialog.Builder(this@PersianAssistantActivity)
                    .setTitle("پاک کردن حافظه گفتگو")
                    .setMessage("فقط تاریخچه محلی گفتگو پاک می‌شود؛ فایل مدل و تنظیمات برنامه باقی می‌مانند.")
                    .setNegativeButton("انصراف", null)
                    .setPositiveButton("پاک کن") { _, _ ->
                        conversationMemory.clear()
                        transcript.text = "تاریخچه گفتگو پاک شد."
                        status.text = "حافظه گفتگو پاک شد."
                    }
                    .show()
            }
        }
        root.addView(clearMemoryButton)
        preferenceMemoryButton = Button(this).apply {
            text = if (conversationMemory.isPreferenceMemoryEnabled()) {
                "حافظه ترجیحات: روشن"
            } else {
                "فعال‌کردن حافظه ترجیحات"
            }
            setOnClickListener {
                val enabled = !conversationMemory.isPreferenceMemoryEnabled()
                conversationMemory.setPreferenceMemoryEnabled(enabled)
                text = if (enabled) "حافظه ترجیحات: روشن" else "فعال‌کردن حافظه ترجیحات"
                say(
                    if (enabled) {
                        "حافظه ترجیحات محلی فعال شد. فقط مواردی را که صریحاً می‌گویید به خاطر بسپارم ذخیره می‌کنم."
                    } else {
                        "حافظه ترجیحات خاموش شد. اطلاعات ذخیره‌شده قبلی باقی می‌مانند تا خودتان پاکشان کنید."
                    }
                )
            }
        }
        root.addView(preferenceMemoryButton)
        val clearPreferencesButton = Button(this).apply {
            text = "پاک کردن ترجیحات ذخیره‌شده"
            setOnClickListener {
                AlertDialog.Builder(this@PersianAssistantActivity)
                    .setTitle("پاک کردن ترجیحات")
                    .setMessage("فقط ترجیحات ذخیره‌شده محلی پاک می‌شوند.")
                    .setNegativeButton("انصراف", null)
                    .setPositiveButton("پاک کن") { _, _ ->
                        conversationMemory.clearSavedPreferences()
                        say("ترجیحات ذخیره‌شده پاک شدند.")
                    }
                    .show()
            }
        }
        root.addView(clearPreferencesButton)
        root.addView(transcript)
        root.addView(help)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onInit(result: Int) {
        if (result != TextToSpeech.SUCCESS) {
            status.text = "موتور گفتار آماده نشد."
            return
        }
        tts?.setLanguage(Locale("fa", "IR"))
        val availableVoices = tts?.voices.orEmpty()
        val offlinePersianVoice =
            availableVoices.firstOrNull { it.name == "fa-IR-parisa-local" }
                ?: availableVoices.firstOrNull { it.name == "fa-IR-mana-local" }
                ?: availableVoices.firstOrNull { voice ->
                    voice.locale.language == "fa" &&
                        !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS)
                }
        if (offlinePersianVoice != null) {
            tts?.voice = offlinePersianVoice
            status.text = when (offlinePersianVoice.name) {
                "fa-IR-parisa-local" -> "صدای زنانه فارسی آفلاین پریسا فعال شد."
                "fa-IR-mana-local" -> "صدای زنانه فارسی آفلاین مانا فعال شد."
                else -> "صدای فارسی آفلاین نصب‌شده فعال شد."
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onError(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    if (continuousConversationEnabled && activityVisible) {
                        window.decorView.post {
                            if (continuousConversationEnabled && activityVisible) startListening()
                        }
                    }
                }
            })
        } else {
            tts?.shutdown()
            tts = null
            status.text = "صدای فارسی آفلاین نصب نیست؛ برای حفظ حالت محلی، از صدای آنلاین استفاده نمی‌کنم."
        }
    }

    /**
     * The foreground bubble service is the single owner of microphone capture,
     * offline Persian ASR and command execution for both app entry points.
     */
    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAutoListen = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        pendingAutoListen = false
        AssistantBubbleService.requestListening(this)
        status.text = "گوی دستیار در حال آماده‌سازی تشخیص گفتار فارسی آفلاین است…"
    }

    private fun say(message: String) {
        status.text = message
        if (::conversationMemory.isInitialized) {
            conversationMemory.add("assistant", message)
            if (::transcript.isInitialized) {
                transcript.text = conversationMemory.recent().takeLast(8).joinToString("\n") { (role, text) ->
                    (if (role == "user") "شما: " else "دستیار: ") + text
                }
            }
        }
        if (tts != null) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
        } else if (continuousConversationEnabled && activityVisible) {
            // Keep turn-taking usable when this device has no offline Persian TTS voice.
            window.decorView.post { if (continuousConversationEnabled && activityVisible) startListening() }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 43) {
            if (android.os.Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                startOrRequestFloatingBubble()
                say("گوی شناور فعال شد. برای صحبت، روی آن بزنید.")
            } else say("بدون اجازه نمایش روی برنامه‌ها، گوی شناور فعال نمی‌شود.")
            return
        }
        if (requestCode == 44) {
            val modelUri = if (resultCode == RESULT_OK) data?.data else null
            if (modelUri == null) {
                say("فایل مدل انتخاب نشد.")
            } else {
                status.text = "در حال واردکردن و آماده‌سازی مدل آفلاین…"
                localModel.loadFromUri(modelUri) { message -> if (!isFinishing && !isDestroyed) say(message) }
            }
        }
    }

    private fun openSettings(action: String, message: String) {
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            startActivity(Intent(action))
            say(message)
        } else {
            startActivity(Intent(Settings.ACTION_SETTINGS))
            say("تنظیمات باز شد")
        }
    }

    private fun launch(intent: Intent, message: String) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
            say(message)
        } else say("برنامه مناسب روی گوشی پیدا نشد.")
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                if (pendingAutoListen) window.decorView.post { startListening() }
            } else {
                pendingAutoListen = false
                say("برای فرمان صوتی باید اجازه میکروفون بدهید.")
            }
        }
    }

    override fun onPause() {
        activityVisible = false
        super.onPause()
    }

    override fun onDestroy() {
        continuousConversationEnabled = false
        localModel.close()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}
