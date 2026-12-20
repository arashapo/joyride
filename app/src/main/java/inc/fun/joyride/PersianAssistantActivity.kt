package inc.`fun`.joyride

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.net.Uri
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService

/**
 * Offline intent router. Speech recognition is supplied by Android's installed
 * recognition service; intent matching and command execution remain on-device.
 */
class PersianAssistantActivity : Activity(), TextToSpeech.OnInitListener {
    private var voskModel: Model? = null
    private var voskRecognizer: Recognizer? = null
    private var voskSpeechService: SpeechService? = null
    @Volatile private var voskLoading = false
    private var voskListening = false
    private var tts: TextToSpeech? = null
    private lateinit var status: TextView
    private lateinit var transcript: TextView
    private lateinit var listen: Button
    private lateinit var modelButton: Button
    private lateinit var planButton: Button
    private lateinit var cancelPlanButton: Button
    private lateinit var bubbleButton: Button
    private lateinit var preferenceMemoryButton: Button
    private lateinit var conversationModeButton: Button
    private var continuousConversationEnabled = false
    private var ttsReadyForPersian = false
    private var activityVisible = false
    private var bubbleCaptureMode = false
    private var plannedSteps: List<String> = emptyList()
    private var plannedStepIndex = 0
    private var lastCommandTarget: PersianCommandUnderstanding.Target? = null
    private var lastAppLaunchName: String? = null
    private lateinit var localModel: LocalModelAssistant
    private val audio by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private var pendingAutoListen = false
    private var pendingContactAction: String? = null
    private var pendingSmsBody: String = ""
    private var lastReadScreenText: String? = null
    private var pendingPreparedSmsRecipientName: String? = null
    private var pendingSmsRecipientName: String? = null
    private var awaitingSmsChannel = false
    private var pendingSmsContactChoices: List<SmsContactChoice> = emptyList()
    private data class SmsContactChoice(val displayName: String, val number: String)
    private lateinit var conversationMemory: ConversationMemory

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bubbleCaptureMode = intent.getBooleanExtra("BUBBLE_CAPTURE_MODE", false)
        if (bubbleCaptureMode) applyBubbleCaptureWindow()
        tts = TextToSpeech(this, this)
        conversationMemory = ConversationMemory(this)
        localModel = LocalModelAssistant(this)
        pendingAutoListen = intent.getBooleanExtra("AUTO_LISTEN", false)
        continuousConversationEnabled = pendingAutoListen
        buildUi()
        applyBubbleCaptureWindow()
        maybeOfferQwenOnFirstLaunch()
        localModel.loadExisting { message ->
            if (!isFinishing && !isDestroyed) status.text = message
        }
        startOrRequestFloatingBubble()
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            prepareRecognizer()
        } else if (pendingAutoListen) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        } else {
            status.text = "برای شروع گفتار، دکمه میکروفون را بزنید؛ مجوز فقط هنگام نیاز درخواست می‌شود."
        }
        if (pendingAutoListen && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            window.decorView.post { startListening() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bubbleCaptureMode = intent.getBooleanExtra("BUBBLE_CAPTURE_MODE", false)
        applyBubbleCaptureWindow()
        if (intent.getBooleanExtra("AUTO_LISTEN", false)) {
            pendingAutoListen = true
            continuousConversationEnabled = true
            if (::conversationModeButton.isInitialized) conversationModeButton.text = "توقف گفتگوی صوتی پیوسته"
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                window.decorView.post { startListening() }
            } else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
        }
    }

    /**
     * A bubble tap must capture speech without replacing the app currently on screen.
     * Keep this Activity resumed (Android requires a foreground UI for microphone access
     * on newer versions), but make its window a transparent 1x1 surface.
     */
    private fun applyBubbleCaptureWindow() {
        if (!::status.isInitialized && !bubbleCaptureMode) return
        if (bubbleCaptureMode) {
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val params = window.attributes
            params.width = 1
            params.height = 1
            params.alpha = 0f
            params.dimAmount = 0f
            params.gravity = Gravity.TOP or Gravity.START
            window.attributes = params
            window.decorView.alpha = 0f
        } else {
            val params = window.attributes
            params.width = android.view.WindowManager.LayoutParams.MATCH_PARENT
            params.height = android.view.WindowManager.LayoutParams.MATCH_PARENT
            params.alpha = 1f
            params.gravity = Gravity.CENTER
            window.attributes = params
            window.decorView.alpha = 1f
            window.setBackgroundDrawableResource(android.R.color.background_dark)
        }
    }

    private fun isBubbleEnabled(): Boolean =
        getSharedPreferences("assistant_bubble_settings", MODE_PRIVATE).getBoolean("enabled", true)

    private fun startFloatingBubbleService(): Boolean {
        if (!isBubbleEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) return false
        val serviceIntent = Intent(this, AssistantBubbleService::class.java)
        return runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            true
        }.getOrElse {
            if (::status.isInitialized) {
                status.text = "شروع سرویس گوی شناور ممکن نشد؛ محدودیت اجرای پس‌زمینه یا تنظیمات باتری را بررسی کنید."
            }
            false
        }
    }

    private fun startOrRequestFloatingBubble(): Boolean {
        if (!isBubbleEnabled()) return false
        if (android.os.Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            status.text = "برای نمایش گوی شناور، اجازه نمایش روی برنامه‌ها را فعال کنید."
            runCatching {
                startActivityForResult(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + packageName)), 43
                )
            }.onFailure {
                status.text = "صفحه اجازه نمایش روی برنامه‌ها باز نشد؛ از بخش دسترسی‌های برنامه آن را فعال کنید."
            }
            return false
        }
        return startFloatingBubbleService()
    }

    override fun onResume() {
        super.onResume()
        activityVisible = true
        AssistantAccessibilityService.onScreenText = { screenText ->
            if (!isFinishing && !isDestroyed) {
                lastReadScreenText = AssistantAccessibilityService.lastReadText()
                speakScreenText(screenText)
            }
        }
        if (continuousConversationEnabled && voskModel != null && !voskListening) {
            window.decorView.post { if (continuousConversationEnabled) startListening() }
        }
        if (isBubbleEnabled()) startFloatingBubbleService()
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
            text = if (continuousConversationEnabled) "توقف گفتگوی صوتی پیوسته" else "گفتگوی صوتی پیوسته (تا وقتی برنامه باز است)"
            setOnClickListener {
                continuousConversationEnabled = !continuousConversationEnabled
                text = if (continuousConversationEnabled) {
                    "توقف گفتگوی صوتی پیوسته"
                } else {
                    "گفتگوی صوتی پیوسته (تا وقتی برنامه باز است)"
                }
                if (continuousConversationEnabled) {
                    status.text = "گفتگوی پیوسته فعال است؛ برای توقف، همین دکمه را بزنید."
                    startListening()
                } else {
                    stopVoskListening()
                    status.text = "گفتگوی پیوسته متوقف شد."
                }
            }
        }
        root.addView(conversationModeButton)
        val installVoiceButton = Button(this).apply {
            text = "تنظیم یا نصب صدای فارسی آفلاین"
            setOnClickListener {
                runCatching {
                    startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                }.onFailure {
                    say("صفحه نصب صدای آفلاین در این دستگاه در دسترس نیست.")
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
                    val started = startOrRequestFloatingBubble()
                    if (started) status.text = "درخواست فعال‌سازی گوی شناور به سرویس ارسال شد."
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
            text = "🧠 انتخاب مدل زبانی فارسی آفلاین"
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
        val downloadModelButton = Button(this)
        downloadModelButton.text = "⬇️ دریافت مدل فارسی آفلاین (حدود ۵۳۳ مگابایت)"
        downloadModelButton.setOnClickListener {
            showQwenInstallPrompt(downloadModelButton)
        }
        root.addView(downloadModelButton)
        val modelGuide = TextView(this).apply {
            text = "مدل پیشنهادی فارسی‌محور: Qwen3.5-0.8B Persian Agent در قالب GGUF و نسخه Q4_K_M (حدود ۵۳۳ مگابایت). این مدل روی داده‌های فارسی آموزش تکمیلی دیده و با موتور llama.cpp روی CPU اجرا می‌شود. فایل مدل جدا از APK است و سقف واردکردن آن ۶۰۰ مگابایت است. مدل جایگزین LiteRT-LM نیز برای سازگاری قبلی پشتیبانی می‌شود؛ اما مدل فارسی GGUF اولویت دارد."
            textSize = 13f
            setTextColor(0xFFB8C4D8.toInt())
            setPadding(8, 8, 8, 8)
        }
        root.addView(modelGuide)
        val modelSourceButton = Button(this).apply {
            text = "مشاهده مدل پیشنهادی"
            setOnClickListener {
                runCatching {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/MohammadBeigi/Qwen3.5-0.8B-Persian-Agent")))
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
                        plannedSteps = emptyList()
                        plannedStepIndex = 0
                        planButton.visibility = View.GONE
                        cancelPlanButton.visibility = View.GONE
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
                        "حافظه ترجیحات خاموش شد؛ اطلاعات قبلی باقی می‌مانند اما تا فعال‌سازی دوباره در پاسخ‌ها استفاده نمی‌شوند. برای حذفشان از دکمه پاک‌کردن ترجیحات استفاده کنید."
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
        planButton = Button(this).apply {
            text = "تأیید اجرای مرحله بعد"
            visibility = View.GONE
            setOnClickListener { runNextPlannedStep() }
        }
        root.addView(planButton)
        cancelPlanButton = Button(this).apply {
            text = "لغو برنامه چندمرحله‌ای"
            visibility = View.GONE
            setOnClickListener {
                plannedSteps = emptyList()
                plannedStepIndex = 0
                planButton.visibility = View.GONE
                cancelPlanButton.visibility = View.GONE
                status.text = "برنامه چندمرحله‌ای لغو شد؛ هیچ مرحله دیگری اجرا نمی‌شود."
            }
        }
        root.addView(cancelPlanButton)
        root.addView(transcript)
        root.addView(help)
        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onInit(result: Int) {
        if (isFinishing || isDestroyed || !::status.isInitialized) return
        if (result != TextToSpeech.SUCCESS) {
            ttsReadyForPersian = false
            status.text = "موتور گفتار آماده نشد؛ پاسخ‌ها در متن نمایش داده می‌شوند."
            return
        }
        val persianVoice = tts?.voices?.filter { it.locale.language == "fa" }
            ?.sortedBy { it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS) }
            ?.firstOrNull()
        if (persianVoice != null) {
            tts?.voice = persianVoice
            ttsReadyForPersian = true
        } else {
            val languageStatus = tts?.setLanguage(Locale("fa", "IR"))
            ttsReadyForPersian = languageStatus != null &&
                languageStatus >= TextToSpeech.LANG_AVAILABLE
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onError(utteranceId: String?) {
                if (continuousConversationEnabled && activityVisible) {
                    window.decorView.postDelayed({
                        if (continuousConversationEnabled && activityVisible) startListening()
                    }, 500)
                }
            }
            override fun onDone(utteranceId: String?) {
                if (continuousConversationEnabled && activityVisible) {
                    window.decorView.post {
                        if (continuousConversationEnabled && activityVisible) startListening()
                    }
                }
            }
        })
        if (!ttsReadyForPersian) {
            status.text = "صدای فارسی روی موتور گفتار نصب نیست؛ پاسخ‌ها فعلاً به‌صورت متن نمایش داده می‌شوند."
        }
    }

    /**
     * Loads a dedicated Persian acoustic model. This does not use Android's
     * installed speech packs or the phone's speech recognition provider.
     */
    private fun prepareRecognizer() {
        if (voskModel != null || voskLoading) return
        voskLoading = true
        status.text = "در حال دریافت و آماده‌سازی موتور تشخیص گفتار فارسی آفلاین (بار اول حدود ۵۳ مگابایت)…"
        Thread {
            try {
                val modelDirectory = ensurePersianVoskModel()
                val loadedModel = Model(modelDirectory.absolutePath)
                runOnUiThread {
                    if (isFinishing || isDestroyed) {
                        loadedModel.close()
                        voskLoading = false
                        return@runOnUiThread
                    }
                    voskModel = loadedModel
                    voskLoading = false
                    status.text = "موتور مستقل تشخیص گفتار فارسی آماده است؛ بدون نیاز به زبان گفتاری گوشی."
                    if (pendingAutoListen || continuousConversationEnabled) startListening()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    voskLoading = false
                    status.text = "آماده‌سازی موتور فارسی ناموفق بود: ${error.message ?: "خطای ناشناخته"}"
                    pendingAutoListen = false
                }
            }
        }.start()
    }

    private fun ensurePersianVoskModel(): File {
        val modelDirectory = File(filesDir, "vosk-model-fa")
        val requiredModelFile = File(modelDirectory, "am/final.mdl")
        if (requiredModelFile.isFile && File(modelDirectory, "conf/model.conf").isFile) {
            return modelDirectory
        }

        modelDirectory.deleteRecursively()
        if (!modelDirectory.mkdirs() && !modelDirectory.isDirectory) {
            throw IOException("ساخت پوشه مدل ممکن نشد")
        }

        val archive = File(cacheDir, "vosk-model-small-fa-0.42.zip")
        val connection = (URL(PERSIAN_VOSK_MODEL_URL).openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IOException("دریافت مدل با کد HTTP ${connection.responseCode} شکست خورد")
            }
            connection.inputStream.use { input ->
                FileOutputStream(archive).use { output -> input.copyTo(output) }
            }
        } finally {
            connection.disconnect()
        }

        var extractedBytes = 0L
        ZipInputStream(BufferedInputStream(FileInputStream(archive))).use { zip ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val entry = zip.nextEntry ?: break
                val relativePath = entry.name.split('/').drop(1).joinToString("/")
                if (relativePath.isBlank()) {
                    zip.closeEntry()
                    continue
                }
                val outputFile = File(modelDirectory, relativePath)
                val rootPath = modelDirectory.canonicalPath + File.separator
                if (!outputFile.canonicalPath.startsWith(rootPath)) {
                    throw IOException("مسیر نامعتبر داخل بسته مدل")
                }
                if (entry.isDirectory) {
                    outputFile.mkdirs()
                } else {
                    outputFile.parentFile?.mkdirs()
                    FileOutputStream(outputFile).use { output ->
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            extractedBytes += count
                            if (extractedBytes > 160L * 1024L * 1024L) {
                                throw IOException("حجم بازشده مدل بیش از حد مجاز است")
                            }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        archive.delete()
        if (!requiredModelFile.isFile || !File(modelDirectory, "conf/model.conf").isFile) {
            modelDirectory.deleteRecursively()
            throw IOException("فایل‌های مدل فارسی کامل دریافت نشدند")
        }
        return modelDirectory
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingAutoListen = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        val model = voskModel
        if (model == null) {
            pendingAutoListen = true
            prepareRecognizer()
            return
        }
        if (voskListening) return

        try {
            val activeRecognizer = Recognizer(model, 16_000.0f)
            val service = SpeechService(activeRecognizer, 16_000.0f)
            voskRecognizer = activeRecognizer
            voskSpeechService = service
            voskListening = true
            pendingAutoListen = false
            status.text = "گوش می‌دهم… تشخیص گفتار فارسی کاملاً روی خود برنامه انجام می‌شود."
            service.startListening(object : RecognitionListener {
                override fun onPartialResult(hypothesis: String) {
                    val partial = parseVoskText(hypothesis, "partial")
                    if (partial.isNotBlank() && activityVisible) {
                        transcript.text = "در حال شنیدن: $partial"
                    }
                }

                override fun onResult(hypothesis: String) {
                    val phrase = parseVoskText(hypothesis, "text")
                    if (phrase.isBlank() || isFinishing || isDestroyed) return
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        transcript.text = "فرمان: $phrase"
                        stopVoskListening()
                        execute(phrase)
                    }
                }

                override fun onFinalResult(hypothesis: String) {
                    // A final result is emitted when listening is explicitly stopped.
                    // onResult already handles completed utterances after silence.
                }

                override fun onError(exception: Exception) {
                    runOnUiThread {
                        stopVoskListening()
                        if (!isFinishing && !isDestroyed) {
                            status.text = "خطای میکروفون یا موتور فارسی: ${exception.message ?: "نامشخص"}"
                        }
                    }
                }

                override fun onTimeout() {
                    runOnUiThread {
                        stopVoskListening()
                        if (continuousConversationEnabled && activityVisible) {
                            window.decorView.post { startListening() }
                        } else if (!isFinishing && !isDestroyed) {
                            status.text = "زمان شنیدن تمام شد؛ برای فرمان بعدی میکروفون را بزنید."
                        }
                    }
                }
            })
        } catch (error: Exception) {
            stopVoskListening()
            status.text = "شروع میکروفون فارسی ممکن نشد: ${error.message ?: "خطای ناشناخته"}"
        }
    }

    private fun parseVoskText(json: String, key: String): String =
        runCatching { JSONObject(json).optString(key).trim() }.getOrDefault("")

    private fun stopVoskListening() {
        val service = voskSpeechService
        voskSpeechService = null
        voskListening = false
        if (service != null) {
            runCatching { service.stop() }
            runCatching { service.shutdown() }
        }
        val activeRecognizer = voskRecognizer
        voskRecognizer = null
        runCatching { activeRecognizer?.close() }
    }

    private fun recentCommandTarget(): PersianCommandUnderstanding.Target? {
        lastCommandTarget?.let { return it }
        if (!::conversationMemory.isInitialized) return null
        for ((role, message) in conversationMemory.recent().asReversed()) {
            if (role != "user") continue
            val previous = PersianCommandUnderstanding.understand(message)
            if (previous.kind == PersianCommandUnderstanding.Kind.ACTION && previous.target != null) {
                return previous.target
            }
            if (PersianCommandParameters.extractAppName(message) != null) return null
        }
        return null
    }

    private fun recentAppLaunchName(): String? {
        lastAppLaunchName?.let { return it }
        if (!::conversationMemory.isInitialized) return null
        for ((role, message) in conversationMemory.recent().asReversed()) {
            if (role != "user") continue
            PersianCommandParameters.extractAppName(message)?.let { return it }
            val previous = PersianCommandUnderstanding.understand(message)
            if (previous.kind == PersianCommandUnderstanding.Kind.ACTION && previous.target != null) return null
        }
        return null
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
        if (tts != null && ttsReadyForPersian) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
        } else if (continuousConversationEnabled && activityVisible) {
            // Keep turn-taking usable when this device has no offline Persian TTS voice.
            window.decorView.post { if (continuousConversationEnabled && activityVisible) startListening() }
        }
    }

    private fun execute(
        raw: String,
        interpreted: PersianCommandUnderstanding.Result? = null,
        recordUser: Boolean = true,
        fromPlan: Boolean = false
    ) {
        val q = PersianIntentEngine.canonicalize(raw)
        if (q.isBlank()) { say("صدایی دریافت نکردم؛ دوباره بگویید."); return }
        if (!fromPlan && PersianCommandUnderstanding.isCancelFollowUp(raw)) {
            clearPendingNamedSms()
            if (recordUser) conversationMemory.add("user", raw)
            if (plannedSteps.isNotEmpty()) {
                plannedSteps = emptyList()
                plannedStepIndex = 0
                planButton.visibility = View.GONE
                cancelPlanButton.visibility = View.GONE
                say("برنامه قبلی لغو شد؛ مرحله دیگری اجرا نخواهد شد.")
            } else say("برنامه یا فرمان در انتظار اجرا وجود ندارد؛ هیچ اقدامی انجام نشد.")
            return
        }
        if (!fromPlan && PersianCommandUnderstanding.isNextFollowUp(raw)) {
            if (recordUser) conversationMemory.add("user", raw)
            if (plannedSteps.isNotEmpty()) runNextPlannedStep()
            else say("مرحله بعدیِ فعالی وجود ندارد.")
            return
        }
        // A fresh independent command invalidates an unfinished plan.
        if (!fromPlan && plannedSteps.isNotEmpty()) {
            plannedSteps = emptyList()
            plannedStepIndex = 0
            planButton.visibility = View.GONE
            cancelPlanButton.visibility = View.GONE
        }
        if (PersianCommandLibrary.greetingResponse(raw) != null) {
            say("سلام")
            return
        }
        if (PersianCommandLibrary.isHelpRequest(raw)) {
            say(PersianCommandLibrary.helpText())
            return
        }
        if (recordUser) conversationMemory.add("user", raw)
        if (!fromPlan && PersianCommandUnderstanding.isReadScreenRequest(raw)) {
            if (!AssistantAccessibilityService.requestReadScreen()) {
                say("برای خواندن صفحه، ابتدا دسترسی دسترس‌پذیری همراه فارسی را از تنظیمات اندروید فعال کنید؛ سپس فرمان را از حباب شناور بگویید.")
            }
            return
        }
        if (!fromPlan && awaitingSmsChannel) {
            if (isSmsChannelReply(raw)) {
                awaitingSmsChannel = false
                findPendingSmsContacts()
            } else {
                say("به کجا ارسال کنم؟ فعلاً می‌توانم پیامک بفرستم؛ بگویید «اس‌ام‌اس کن».")
            }
            return
        }
        if (!fromPlan && pendingSmsContactChoices.isNotEmpty()) {
            val choice = resolvePendingSmsContactChoice(raw)
            if (choice == null) {
                say("چند مخاطب با این نام پیدا کردم. لطفاً بگویید اولی، دومی، سومی یا نام کامل یکی از آن‌ها را انتخاب کنید.")
            } else {
                selectPendingSmsContact(choice)
            }
            return
        }
        if (!fromPlan && PersianCommandUnderstanding.isSendLastReadTextRequest(raw)) {
            val body = lastReadScreenText
            if (body.isNullOrBlank()) {
                say("متن خوانده‌شده‌ای در حافظه موقت ندارم؛ ابتدا صفحه موردنظر را بخوانید.")
                return
            }
            pendingSmsBody = body
            pendingPreparedSmsRecipientName = PersianCommandParameters.extract(raw).recipient
                ?.removePrefix("مخاطب ")?.takeIf { it.isNotBlank() }
            if (!pendingPreparedSmsRecipientName.isNullOrBlank()) {
                pendingSmsRecipientName = pendingPreparedSmsRecipientName
                pendingPreparedSmsRecipientName = null
                findPendingSmsContacts()
            } else {
                say("متن آماده است؛ مخاطب را از فهرست مخاطبین انتخاب کنید.")
                pickContactFor("prepared_sms")
            }
            return
        }
        if (!fromPlan) {
            val quotedBody = PersianCommandParameters.extractMessageBody(raw)
            val extractedRecipient = PersianCommandParameters.extract(raw).recipient
                ?.removePrefix("مخاطب ")?.trim()?.takeIf { it.isNotBlank() }
            val normalizedRequest = PersianIntentEngine.canonicalize(raw)
            val hasSendVerb = listOf("ارسال", "بفرست").any {
                PersianIntentEngine.containsPhrase(normalizedRequest, it)
            }
            val hasExplicitChannel = listOf("پیامک", "اس ام اس", "واتساپ", "تلگرام", "ایمیل").any {
                PersianIntentEngine.containsPhrase(normalizedRequest, it)
            }
            if (!quotedBody.isNullOrBlank() && !extractedRecipient.isNullOrBlank() &&
                hasSendVerb && !hasExplicitChannel
            ) {
                pendingSmsBody = quotedBody
                pendingSmsRecipientName = extractedRecipient
                awaitingSmsChannel = true
                pendingSmsContactChoices = emptyList()
                say("به کجا ارسال کنم؟ فعلاً امکان ارسال پیامک را دارم؛ اگر پیامک می‌خواهید بگویید «اس‌ام‌اس کن».")
                return
            }
        }
        if (!fromPlan && PersianCommandUnderstanding.isDateTimeQuestion(raw)) {
            say(DeviceDateTime.answerForQuestion(raw))
            return
        }
        val rememberPrefixes = listOf(
            "یادت باشه", "یادت بمونه", "این رو به خاطر بسپار", "این را به خاطر بسپار",
            "به خاطر بسپار که", "یادداشت کن که"
        )
        val rememberPrefix = rememberPrefixes.firstOrNull {
            PersianIntentEngine.containsPhrase(raw, it)
        }
        if (rememberPrefix != null) {
            val preference = PersianIntentEngine.canonicalize(raw)
                .replaceFirst(rememberPrefix, "")
                .trim()
                .removePrefix("که ")
            if (!conversationMemory.isPreferenceMemoryEnabled()) {
                say("برای ذخیره ترجیحات، ابتدا حافظه ترجیحات را از داخل برنامه فعال کنید.")
            } else if (preference.isBlank()) {
                say("چه چیزی را می‌خواهید به خاطر بسپارم؟")
            } else {
                conversationMemory.savePreference(preference)
                say("این ترجیح فقط در حافظه محلی برنامه ذخیره شد.")
            }
            return
        }
        val understanding = interpreted ?: PersianCommandUnderstanding.understand(raw, recentCommandTarget(), recentAppLaunchName())
        if (understanding.kind == PersianCommandUnderstanding.Kind.ACTION &&
            understanding.target != null &&
            PersianCommandUnderstanding.isCompatibleAction(understanding)
        ) {
            lastCommandTarget = understanding.target
            lastAppLaunchName = null
        }
        // Split an explicitly sequenced request before treating its multiple
        // targets as an ambiguous single command. Each step is still validated
        // against the fixed allowlist and requires its own confirmation tap.
        val plan = AssistantCommandPlanner.createPlan(raw)
        if (plan != null) {
            plannedSteps = plan
            plannedStepIndex = 0
            planButton.visibility = View.VISIBLE
            cancelPlanButton.visibility = View.VISIBLE
            planButton.text = "تأیید اجرای مرحله اول"
            status.text = "برنامه چندمرحله‌ای آماده است؛ هر مرحله جداگانه با تأیید شما اجرا می‌شود."
            transcript.text = plan.mapIndexed { index, step -> "${index + 1}. $step" }.joinToString("\n")
            return
        }
        if (understanding.kind == PersianCommandUnderstanding.Kind.NEGATED) {
            say("متوجه شدم که نمی‌خواهید این کار انجام شود؛ هیچ تغییری اعمال نکردم.")
            return
        }
        // The deterministic phrase engine cannot cover every natural Persian sentence.
        // Give the local Persian model a chance on UNKNOWN as well as AMBIGUOUS input;
        // model-inferred actions still pass the strict allowlist and explicit confirmation.
        if (PersianCommandUnderstanding.shouldConsultLocalModel(understanding.kind)) {
            val conditional = PersianCommandUnderstanding.parseConditional(raw)
            if (conditional != null) {
                val alternative = conditional.whenFalse?.let { "؛ در غیر این صورت: ${it}" }.orEmpty()
                say("شرط را تشخیص دادم: ${conditional.condition}؛ در صورت برقرار بودن: ${conditional.whenTrue}${alternative}. اجرای شاخه‌های شرطی هنوز فعال نیست؛ لطفاً شاخه موردنظر را به‌صورت یک فرمان مستقل بگویید.")
            } else {
                status.text = "جمله مبهم است؛ موتور فارسی در حال بررسی معنی کامل آن است…"
                val recentContext = conversationMemory.recent().takeLast(6).joinToString("\\n") { (role, message) ->
                    (if (role == "user") "کاربر: " else "دستیار: ") + message
                }
                localModel.interpretCommand(raw, recentContext) { modelResult ->
                    if (isFinishing || isDestroyed) return@interpretCommand
                    when (modelResult?.kind) {
                        PersianCommandUnderstanding.Kind.ACTION -> {
                            val label = modelResult.target?.canonical ?: "فرمان"
                            AlertDialog.Builder(this)
                                .setTitle("تأیید برداشت فارسی")
                                .setMessage("برداشت مدل فارسی: $label، ${modelResult.operation.name}. آیا همین منظور شماست؟")
                                .setNegativeButton("لغو", null)
                                .setPositiveButton("تأیید") { _, _ ->
                                    execute(raw, modelResult, recordUser = false)
                                }
                                .show()
                        }
                        PersianCommandUnderstanding.Kind.QUESTION -> askLocalModel(raw)
                        PersianCommandUnderstanding.Kind.AMBIGUOUS ->
                            say(modelResult.clarification ?: "هنوز دو برداشت ممکن وجود دارد؛ لطفاً منظورتان را دقیق‌تر بگویید.")
                        PersianCommandUnderstanding.Kind.NEGATED ->
                            say("متوجه شدم که انجام این کار را نمی‌خواهید؛ هیچ تغییری اعمال نکردم.")
                        else -> say(understanding.clarification ?: "منظور جمله روشن نشد؛ لطفاً دقیق‌تر بگویید.")
                    }
                }
            }
            return
        }
        if (understanding.kind == PersianCommandUnderstanding.Kind.ACTION &&
            !PersianCommandUnderstanding.isCompatibleAction(understanding)
        ) {
            if (understanding.target == PersianCommandUnderstanding.Target.SPEAKERPHONE) {
                say("تغییر مسیر صدای تماس از این برنامه پشتیبانی نمی‌شود؛ لطفاً دکمه بلندگو را در صفحه تماس بزنید.")
            } else {
                say("این نوع عملیات برای هدف انتخاب‌شده پشتیبانی نمی‌شود؛ لطفاً فرمان دیگری بگویید.")
            }
            return
        }
        // Direct device-state changes require confirmation. A planned step's
        // button tap and a model-inferred action's confirmation already count.
        if (!fromPlan && interpreted == null &&
            understanding.kind == PersianCommandUnderstanding.Kind.ACTION &&
            (understanding.target == PersianCommandUnderstanding.Target.VOLUME ||
                understanding.target == PersianCommandUnderstanding.Target.BRIGHTNESS) &&
            understanding.operation in setOf(
                PersianCommandUnderstanding.Operation.INCREASE,
                PersianCommandUnderstanding.Operation.DECREASE,
                PersianCommandUnderstanding.Operation.SET
            )
        ) {
            val targetLabel = understanding.target?.canonical ?: "تنظیم"
            val operationLabel = when (understanding.operation) {
                PersianCommandUnderstanding.Operation.INCREASE -> "افزایش"
                PersianCommandUnderstanding.Operation.DECREASE -> "کاهش"
                else -> "تنظیم"
            }
            val detail = if (
                understanding.operation == PersianCommandUnderstanding.Operation.SET &&
                (understanding.target == PersianCommandUnderstanding.Target.VOLUME ||
                    understanding.target == PersianCommandUnderstanding.Target.BRIGHTNESS)
            ) {
                PersianCommandParameters.parseVolumePercent(understanding.normalizedCommand)
                    ?.let { " روی $it درصد" }.orEmpty()
            } else ""
            AlertDialog.Builder(this)
                .setTitle("تأیید تغییر تنظیم")
                .setMessage("آیا می‌خواهید $operationLabel $targetLabel$detail انجام شود؟")
                .setNegativeButton("لغو", null)
                .setPositiveButton("تأیید") { _, _ ->
                    execute(raw, understanding, recordUser = false, fromPlan = fromPlan)
                }
                .show()
            return
        }
        if (understanding.kind == PersianCommandUnderstanding.Kind.QUESTION) {
            askLocalModel(raw)
            return
        }
        val command = if (understanding.kind == PersianCommandUnderstanding.Kind.ACTION ||
            understanding.kind == PersianCommandUnderstanding.Kind.APP_LAUNCH
        ) understanding.normalizedCommand else q
        val extracted = PersianCommandParameters.extract(command)
        if (understanding.kind == PersianCommandUnderstanding.Kind.SEARCH) {
            val term = PersianIntentEngine.extractSearchQuery(command).ifBlank { raw }
            val url = "https://www.google.com/search?q=" + java.net.URLEncoder.encode(term, "UTF-8")
            launch(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)), "جستجوی اینترنت باز شد")
            return
        }
        try {
            when {

                understanding.target == PersianCommandUnderstanding.Target.MOBILE_DATA ||
                    PersianIntentEngine.matchesAny(command, "دیتای سیم کارت", "دیتا سیم کارت", "داده سیم کارت", "اینترنت سیم کارت", "داده همراه", "دیتای همراه", "دیتای موبایل", "دیتا موبایل", "اینترنت موبایل", "اینترنت همراه", "داده موبایل") ->
                    openSettings(Settings.ACTION_DATA_USAGE_SETTINGS, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.MOBILE_DATA, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.WIFI ||
                    PersianIntentEngine.matchesAny(command, "وای فای") || PersianIntentEngine.matchesAny(command, "وایفای") || PersianIntentEngine.matchesAny(command, "wifi") ->
                    openSettings(Settings.Panel.ACTION_INTERNET_CONNECTIVITY, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.WIFI, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.AIRPLANE ||
                    PersianIntentEngine.matchesAny(command, "حالت پرواز") ->
                    openSettings(Settings.ACTION_AIRPLANE_MODE_SETTINGS, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.AIRPLANE, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.LOCATION ||
                    PersianIntentEngine.matchesAny(command, "موقعیت مکانی") || PersianIntentEngine.matchesAny(command, "مکان گوشی") || PersianIntentEngine.matchesAny(command, "لوکیشن") ->
                    openSettings(Settings.ACTION_LOCATION_SOURCE_SETTINGS, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.LOCATION, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.BATTERY ||
                    PersianIntentEngine.matchesAny(command, "باتری") || PersianIntentEngine.matchesAny(command, "ذخیره انرژی") ->
                    openSettings(Settings.ACTION_BATTERY_SAVER_SETTINGS, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.BATTERY, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.HOTSPOT ||
                    PersianIntentEngine.matchesAny(command, "هات اسپات") || PersianIntentEngine.matchesAny(command, "نقطه اتصال") ->
                    openSettings(Settings.ACTION_WIRELESS_SETTINGS, PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.HOTSPOT, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.LANGUAGE ||
                    PersianIntentEngine.matchesAny(command, "زبان گوشی") || PersianIntentEngine.matchesAny(command, "زبان دستگاه") ->
                    openSettings(Settings.ACTION_LOCALE_SETTINGS, "تنظیمات زبان باز شد")
                understanding.target == PersianCommandUnderstanding.Target.DATE_TIME ||
                    PersianIntentEngine.matchesAny(command, "تاریخ") || PersianIntentEngine.matchesAny(command, "ساعت گوشی") ->
                    openSettings(Settings.ACTION_DATE_SETTINGS, "تنظیمات تاریخ و ساعت باز شد")
                understanding.target == PersianCommandUnderstanding.Target.ACCESSIBILITY ||
                    PersianIntentEngine.matchesAny(command, "دسترسی پذیری") || PersianIntentEngine.matchesAny(command, "دسترسی‌پذیری") ->
                    openSettings(Settings.ACTION_ACCESSIBILITY_SETTINGS, "تنظیمات دسترسی‌پذیری باز شد")
                understanding.target == PersianCommandUnderstanding.Target.APPS ||
                    PersianIntentEngine.matchesAny(command, "برنامه های نصب") || PersianIntentEngine.matchesAny(command, "مدیریت برنامه") ->
                    openSettings(Settings.ACTION_APPLICATION_SETTINGS, "فهرست برنامه‌ها باز شد")
                understanding.target == PersianCommandUnderstanding.Target.PRIVACY ||
                    PersianIntentEngine.matchesAny(command, "حریم خصوصی") || PersianIntentEngine.matchesAny(command, "پرایوسی") ->
                    openSettings(Settings.ACTION_PRIVACY_SETTINGS, "تنظیمات حریم خصوصی باز شد")
                understanding.target == PersianCommandUnderstanding.Target.BLUETOOTH ||
                    PersianIntentEngine.matchesAny(command, "بلوتوث") ->
                    launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), PersianCommandUnderstanding.settingsActionMessage(PersianCommandUnderstanding.Target.BLUETOOTH, understanding.operation))
                understanding.target == PersianCommandUnderstanding.Target.SPEAKERPHONE -> {
                    say("تماس از برنامه تلفن مدیریت می‌شود و اندروید اجازه تغییر مطمئن مسیر صدای آن را از این برنامه نمی‌دهد. لطفاً دکمه بلندگو را در صفحه تماس بزنید.")
                }
                understanding.target == PersianCommandUnderstanding.Target.VOLUME &&
                    understanding.operation in setOf(PersianCommandUnderstanding.Operation.OPEN, PersianCommandUnderstanding.Operation.UNSPECIFIED) ||
                    PersianIntentEngine.matchesAny(command, "تنظیمات صدا") || PersianIntentEngine.matchesAny(command, "صدا") && PersianIntentEngine.matchesAny(command, "تنظیم") ->
                    openSettings(Settings.Panel.ACTION_VOLUME, "تنظیمات صدا باز شد")
                understanding.target == PersianCommandUnderstanding.Target.BRIGHTNESS ||
                    PersianIntentEngine.matchesAny(command, "روشنایی") ||
                    PersianIntentEngine.matchesAny(command, "نور صفحه") ->
                    when (understanding.operation) {
                        PersianCommandUnderstanding.Operation.SET -> {
                            val percent = extracted.percent ?: PersianCommandParameters.parseVolumePercent(command)
                            if (percent == null) {
                                say("درصد روشنایی موردنظر را بگویید؛ مثلاً روشنایی را روی پنجاه درصد تنظیم کن.")
                            } else setBrightnessPercent(percent)
                        }
                        PersianCommandUnderstanding.Operation.INCREASE -> adjustBrightness(32)
                        PersianCommandUnderstanding.Operation.DECREASE -> adjustBrightness(-32)
                        else -> when {
                            PersianIntentEngine.matchesAny(command, "زیاد") ||
                                PersianIntentEngine.matchesAny(command, "بیشتر") ||
                                PersianIntentEngine.matchesAny(command, "بالا") -> adjustBrightness(32)
                            PersianIntentEngine.matchesAny(command, "کم") ||
                                PersianIntentEngine.matchesAny(command, "پایین") -> adjustBrightness(-32)
                            else -> openSettings(Settings.ACTION_DISPLAY_SETTINGS, "تنظیمات نمایشگر باز شد")
                        }
                    }
                understanding.target == PersianCommandUnderstanding.Target.PHONE ||
                    PersianIntentEngine.matchesAny(command, "تماس") ||
                    PersianIntentEngine.matchesAny(command, "شماره گیر") -> {
                    val number = extracted.number ?: PersianIntentEngine.extractPhoneNumber(command)
                    if (number.isNullOrBlank()) {
                        extracted.recipient?.let { status.text = "نام مخاطب تشخیص داده شد: $it؛ مخاطب را از فهرست انتخاب کنید." }
                        pickContactFor("call")
                    } else {
                        confirmCall(number)
                    }
                }
                understanding.target == PersianCommandUnderstanding.Target.MESSAGES ||
                    PersianIntentEngine.matchesAny(command, "پیامک") ||
                    PersianIntentEngine.matchesAny(command, "اس ام اس") ||
                    PersianIntentEngine.matchesAny(command, "پیام بده") -> {
                    val recipient = extracted.number ?: PersianIntentEngine.extractPhoneNumber(command)
                    pendingSmsBody = PersianIntentEngine.extractExplicitMessageBody(raw)
                    if (recipient.isNullOrBlank()) {
                        extracted.recipient?.let { status.text = "گیرنده تشخیص داده شد: $it؛ مخاطب را از فهرست انتخاب کنید." }
                        pickContactFor("sms")
                    } else {
                        openSmsComposer(recipient, pendingSmsBody)
                    }
                }
                understanding.target == PersianCommandUnderstanding.Target.CALENDAR ||
                    PersianIntentEngine.matchesAny(command, "تقویم") ->
                    launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR), "تقویم باز شد.")
                understanding.target == PersianCommandUnderstanding.Target.CONTACTS ||
                    PersianIntentEngine.matchesAny(command, "مخاطبین") ->
                    launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS), "مخاطبین باز شد.")
                understanding.target == PersianCommandUnderstanding.Target.FILES ||
                    PersianIntentEngine.matchesAny(command, "مدیریت فایل") -> {
                    val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                    }
                    launch(picker, "انتخاب‌گر فایل باز شد.")
                }
                understanding.target == PersianCommandUnderstanding.Target.TIMER ||
                    PersianIntentEngine.matchesAny(command, "تایمر") -> {
                    val seconds = extracted.timerSeconds ?: PersianCommandParameters.parseTimerSeconds(command)
                    if (seconds == null) {
                        say("مدت تایمر را واضح بگویید؛ مثلاً ۵ دقیقه، یک ساعت و نیم، یا ۳۰ ثانیه. حداکثر ۲۴ ساعت است.")
                    } else {
                        val timerIntent = Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        launch(timerIntent, "صفحه تنظیم تایمر باز شد؛ زمان را تأیید کنید.")
                    }
                }
                understanding.target == PersianCommandUnderstanding.Target.SETTINGS ||
                    PersianIntentEngine.matchesAny(command, "تنظیمات") -> { startActivity(Intent(Settings.ACTION_SETTINGS)); say("تنظیمات باز شد") }
                understanding.target == PersianCommandUnderstanding.Target.CAMERA ||
                    PersianIntentEngine.matchesAny(command, "دوربین") || PersianIntentEngine.matchesAny(command, "عکس بگیر") -> launch(Intent("android.media.action.IMAGE_CAPTURE"), "دوربین باز شد")
                understanding.target == PersianCommandUnderstanding.Target.ALARM ||
                    PersianIntentEngine.matchesAny(command, "آلارم") ||
                    PersianIntentEngine.matchesAny(command, "زنگ بیدارباش") -> {
                    if (understanding.operation == PersianCommandUnderstanding.Operation.SET) {
                        val time = PersianCommandParameters.parseAlarmTime(command)
                        val hour = time?.first
                        val minute = time?.second ?: 0
                        val finalHour = hour?.let {
                            PersianCommandParameters.resolveAlarmHour(it, command)
                        }
                        if (hour == null || finalHour == null || minute !in 0..59) {
                            if (hour != null && hour in 1..12 && finalHour == null) {
                                say("منظورتان ساعت $hour صبح است، ظهر است یا شب؟")
                            } else {
                                say("زمان آلارم را واضح بگویید؛ مثلاً آلارم ساعت ۷:۳۰ صبح.")
                            }
                        } else {
                            val alarmIntent = Intent(AlarmClock.ACTION_SET_ALARM)
                                .putExtra(AlarmClock.EXTRA_HOUR, finalHour)
                                .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                                .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                            launch(alarmIntent, "صفحه تنظیم آلارم باز شد؛ زمان را تأیید کنید.")
                        }
                    } else {
                        launch(Intent(AlarmClock.ACTION_SHOW_ALARMS), "فهرست آلارم‌ها باز شد.")
                    }
                }
                understanding.target == PersianCommandUnderstanding.Target.MUSIC &&
                    PersianIntentEngine.matchesAny(command, "پخش") ||
                    PersianIntentEngine.matchesAny(command, "پخش آهنگ") || PersianIntentEngine.matchesAny(command, "آهنگ پخش کن") || PersianIntentEngine.matchesAny(command, "یک آهنگ بگذار") ->
                    chooseAudio()
                understanding.target == PersianCommandUnderstanding.Target.MUSIC ||
                    PersianIntentEngine.matchesAny(command, "آهنگ") || PersianIntentEngine.matchesAny(command, "موسیقی") || PersianIntentEngine.matchesAny(command, "موزیک") ->
                    launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), "برنامه موسیقی باز شد")
                understanding.target == PersianCommandUnderstanding.Target.MAPS ||
                    PersianIntentEngine.matchesAny(command, "نقشه") || PersianIntentEngine.matchesAny(command, "مسیر") -> {
                    val mapUri = extracted.destination?.let {
                        android.net.Uri.parse("geo:0,0?q=" + java.net.URLEncoder.encode(it, "UTF-8"))
                    } ?: android.net.Uri.parse("geo:0,0?q=")
                    launch(Intent(Intent.ACTION_VIEW, mapUri), if (extracted.destination == null) "نقشه باز شد" else "مقصد در نقشه جستجو شد")
                }
                PersianIntentEngine.matchesAny(command, "جستجو") || PersianIntentEngine.matchesAny(command, "سرچ") || PersianIntentEngine.matchesAny(command, "گوگل") -> {
                    val term = PersianIntentEngine.extractSearchQuery(command).ifBlank { raw }
                    val url = "https://www.google.com/search?q=" + java.net.URLEncoder.encode(term, "UTF-8")
                    launch(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)), "جستجوی اینترنت باز شد")
                }
                understanding.target == PersianCommandUnderstanding.Target.VOLUME &&
                    understanding.operation == PersianCommandUnderstanding.Operation.SET -> {
                    val percent = extracted.percent ?: PersianCommandParameters.parseVolumePercent(command)
                    if (percent == null) {
                        say("درصد صدای موردنظر را بگویید؛ مثلاً صدا را روی پنجاه درصد تنظیم کن.")
                    } else {
                        val maxVolume = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val targetVolume = ((percent * maxVolume) + 50) / 100
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, targetVolume, AudioManager.FLAG_SHOW_UI)
                        say("صدای رسانه روی $percent درصد تنظیم شد.")
                    }
                }
                understanding.target == PersianCommandUnderstanding.Target.VOLUME &&
                    understanding.operation == PersianCommandUnderstanding.Operation.INCREASE ->
                    { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); say("صدای رسانه افزایش یافت") }
                understanding.target == PersianCommandUnderstanding.Target.VOLUME &&
                    understanding.operation == PersianCommandUnderstanding.Operation.DECREASE ->
                    { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); say("صدای رسانه کاهش یافت") }
                PersianIntentEngine.matchesAny(command, "صدای بیشتر") || PersianIntentEngine.matchesAny(command, "صدا رو زیاد") ->
                    { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); say("صدای رسانه افزایش یافت") }
                PersianIntentEngine.matchesAny(command, "صدای کمتر") || PersianIntentEngine.matchesAny(command, "صدا رو کم") ->
                    { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); say("صدای رسانه کاهش یافت") }
                PersianIntentEngine.isAppLaunchRequest(command) -> {
                    var name = extracted.appName ?: command
                    val politePrefixes = listOf(
                        "لطفاً ", "لطفا ", "می شود ", "میشه ", "می توانی ", "میتوانی ",
                        "برو تو ", "برو داخل "
                    )
                    while (true) {
                        val prefix = politePrefixes.firstOrNull { name.startsWith(it) } ?: break
                        name = name.removePrefix(prefix).trimStart()
                    }
                    val launchSuffixes = listOf(
                        "اجراش کنی لطفاً", "اجراش کنی لطفا", "اجرا کنی لطفاً", "اجرا کنی لطفا",
                        "بازش کنی لطفاً", "بازش کنی لطفا", "باز کنی لطفاً", "باز کنی لطفا",
                        "اجراش کنی", "اجرا کنی", "بازش کنی", "باز کنی",
                        "اجرا کن", "بازش کن", "باز کن", "بیار بالا",
                        "راهش بنداز", "راه بنداز"
                    )
                    while (true) {
                        val suffix = launchSuffixes.firstOrNull { name.endsWith(" $it") } ?: break
                        name = name.removeSuffix(" $suffix").trimEnd()
                    }
                    if (name.startsWith("وارد ") && name.endsWith(" شو")) {
                        name = name.removePrefix("وارد ").removeSuffix(" شو").trim()
                    }
                    name = name.replace(Regex("(^|\\s)(?:لطفاً|لطفا)(?=\\s|$)"), " ")
                        .replace(Regex("\\s+(?:را|رو)\\s+"), " ")
                        .replace(Regex("\\s+(?:برام|برای من)(?=\\s|$)"), "")
                        .removePrefix("برنامه ")
                        .trim()
                        .removeSuffix(" را")
                        .removeSuffix(" رو")
                        .trim()
                    if (name.isBlank()) {
                        say("نام برنامه را هم بگویید.")
                        return
                    }
                    val pm = packageManager
                    val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA).map {
                        it.packageName to pm.getApplicationLabel(it).toString()
                    }
                    when (val match = InstalledAppMatcher.resolve(name, installedApps)) {
                        is InstalledAppMatcher.Result.Found -> {
                            val appIntent = pm.getLaunchIntentForPackage(match.packageName)
                            if (appIntent != null) {
                                lastAppLaunchName = name
                                lastCommandTarget = null
                                launch(appIntent, "برنامه اجرا شد")
                            } else say("این برنامه امکان اجرا از فهرست برنامه‌ها را ندارد.")
                        }
                        InstalledAppMatcher.Result.Ambiguous ->
                            say("چند برنامه با این نام پیدا شد؛ لطفاً نام دقیق‌تری بگویید.")
                        InstalledAppMatcher.Result.NotFound ->
                            say("برنامه موردنظر پیدا نشد؛ نام آن را دقیق‌تر بگویید.")
                    }
                }
                else -> {
                    if (understanding.kind == PersianCommandUnderstanding.Kind.UNKNOWN) {
                        status.text = "در حال تحلیل معنای جمله با مدل محلی…"
                        val recentContext = conversationMemory.recent().takeLast(6).joinToString("\n") { (role, message) ->
                            (if (role == "user") "کاربر: " else "دستیار: ") + message
                        }
                        localModel.interpretCommand(raw, recentContext) { modelResult ->
                            if (isFinishing || isDestroyed) return@interpretCommand
                            when (modelResult?.kind) {
                                PersianCommandUnderstanding.Kind.ACTION -> {
                                    val detail = if (
                                        modelResult.operation == PersianCommandUnderstanding.Operation.SET &&
                                        (modelResult.target == PersianCommandUnderstanding.Target.VOLUME ||
                                            modelResult.target == PersianCommandUnderstanding.Target.BRIGHTNESS)
                                    ) {
                                        PersianCommandParameters.parseVolumePercent(raw)
                                            ?.let { "، روی $it درصد" }.orEmpty()
                                    } else ""
                                    AlertDialog.Builder(this)
                                        .setTitle("تأیید برداشت دستیار")
                                        .setMessage(
                                            "برداشت من این است: ${modelResult.target?.canonical ?: "فرمان"}، " +
                                                "${modelResult.operation.name}$detail. آیا همین منظور شماست؟"
                                        )
                                        .setNegativeButton("لغو", null)
                                        .setPositiveButton("تأیید") { _, _ ->
                                            execute(raw, modelResult, recordUser = false)
                                        }
                                        .show()
                                }
                                PersianCommandUnderstanding.Kind.QUESTION -> askLocalModel(raw)
                                PersianCommandUnderstanding.Kind.AMBIGUOUS ->
                                    say("مدل هم چند برداشت ممکن تشخیص داد؛ لطفاً منظورتان را دقیق‌تر بگویید.")
                                PersianCommandUnderstanding.Kind.NEGATED ->
                                    say("متوجه شدم که نمی‌خواهید این کار انجام شود؛ هیچ تغییری اعمال نکردم.")
                                else ->
                                    say("منظور جمله روشن نشد. برای فهم جمله‌های آزاد، باید مدل فارسی محلی سازگار را نصب و بارگذاری کنید؛ یا جمله را دقیق‌تر بگویید.")
                            }
                        }
                    } else askLocalModel(raw)
                }
            }
        } catch (_: Exception) {
            say("اجرای فرمان ممکن نشد؛ ممکن است اندروید برای آن اجازه بخواهد.")
        }
    }

    private fun runNextPlannedStep() {
        if (plannedStepIndex >= plannedSteps.size) {
            planButton.visibility = View.GONE
            cancelPlanButton.visibility = View.GONE
            plannedSteps = emptyList()
            plannedStepIndex = 0
            status.text = "برنامه چندمرحله‌ای پایان یافت."
            return
        }
        val step = plannedSteps[plannedStepIndex++]
        planButton.text = if (plannedStepIndex < plannedSteps.size) {
            "تأیید اجرای مرحله بعد"
        } else {
            "در حال اجرای مرحله پایانی…"
        }
        execute(step, fromPlan = true)
        if (plannedStepIndex >= plannedSteps.size) {
            plannedSteps = emptyList()
            plannedStepIndex = 0
            planButton.visibility = View.GONE
            cancelPlanButton.visibility = View.GONE
        }
    }

    private fun maybeOfferQwenOnFirstLaunch() {
        val preferences = getSharedPreferences("assistant_model_settings", MODE_PRIVATE)
        val modelFile = java.io.File(filesDir, "assistant-model.gguf")
        if (modelFile.isFile && modelFile.length() > 0L) return
        if (preferences.getBoolean("qwen_first_offer_shown", false)) return
        preferences.edit().putBoolean("qwen_first_offer_shown", true).apply()
        window.decorView.post {
            if (!isFinishing && !isDestroyed) showQwenInstallPrompt(null)
        }
    }

    private fun showQwenInstallPrompt(sourceButton: Button?) {
        AlertDialog.Builder(this)
            .setTitle("موتور هوشمند فارسی Qwen")
            .setMessage(
                "آیا می‌خواهید موتور Qwen را نصب کنید؟ این نصب کاملاً اختیاری است. " +
                    "حجم دانلود حدود ۵۳۳ مگابایت است. اگر فعلاً نخواهید، دستیار با موتور داخلی خودش کار می‌کند " +
                    "و هر زمان از همین بخش می‌توانید Qwen را دریافت کنید."
            )
            .setNegativeButton("فعلاً نه", null)
            .setPositiveButton("بله، انتخاب منبع دانلود") { _, _ ->
                showQwenSourceChooser(sourceButton)
            }
            .show()
    }

    private fun showQwenSourceChooser(sourceButton: Button?) {
        val options = arrayOf(
            "لینک اصلی — Hugging Face",
            "لینک کمکی — آینهٔ جایگزین",
            "انتخاب فایل مدل از گوشی"
        )
        AlertDialog.Builder(this)
            .setTitle("روش دریافت Qwen")
            .setItems(options) { _, selected ->
                when (selected) {
                    0 -> startQwenDownload(LocalModelAssistant.QWEN_PRIMARY_URL, sourceButton)
                    1 -> startQwenDownload(LocalModelAssistant.QWEN_MIRROR_URL, sourceButton)
                    2 -> {
                        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        runCatching { startActivityForResult(picker, 44) }
                            .onFailure { say("بازکردن انتخاب‌گر فایل ممکن نشد.") }
                    }
                }
            }
            .setNegativeButton("انصراف", null)
            .show()
    }

    private fun startQwenDownload(sourceUrl: String, sourceButton: Button?) {
        sourceButton?.isEnabled = false
        status.text = "در حال اتصال به منبع دریافت مدل…"
        localModel.downloadPersianModel(
            sourceUrl = sourceUrl,
            onProgress = { percent ->
                if (!isFinishing && !isDestroyed) {
                    status.text = "دریافت Qwen: $percent٪"
                }
            },
            onState = { message ->
                if (!isFinishing && !isDestroyed) {
                    sourceButton?.isEnabled = true
                    say(message)
                }
            }
        )
    }

    private fun askLocalModel(userText: String) {
        status.text = "در حال آماده‌سازی پاسخ محلی…"
        val context = conversationMemory.recent().takeLast(8).joinToString("\n") { (role, message) ->
            (if (role == "user") "کاربر: " else "دستیار: ") + message
        }
        // Disabled preference memory must not be injected into model context.
        val preferences = if (conversationMemory.isPreferenceMemoryEnabled()) {
            conversationMemory.savedPreferences()
        } else emptyList()
        val preferenceContext = if (preferences.isEmpty()) "" else
            "\nترجیحات صریحاً ذخیره‌شده کاربر (فقط برای شخصی‌سازی پاسخ):\n" +
                preferences.joinToString("\n") { "- $it" }
        localModel.ask("پیشینه گفتگو:\n$context$preferenceContext\n\nدرخواست فعلی کاربر: $userText") { answer ->
            if (isFinishing || isDestroyed) return@ask
            if (answer.isNullOrBlank()) say("مدل محلی هنوز بارگذاری نشده است. برای فهم طبیعی فارسی، فایل مدل فارسی با قالب GGUF را وارد کنید.")
            else say(answer)
        }
    }

    private fun isSmsChannelReply(raw: String): Boolean {
        val text = PersianIntentEngine.canonicalize(raw)
        return listOf("اس ام اس", "پیامک").any { PersianIntentEngine.containsPhrase(text, it) }
    }

    private fun findPendingSmsContacts() {
        val name = pendingSmsRecipientName?.trim().orEmpty()
        if (name.isBlank() || pendingSmsBody.isBlank()) {
            clearPendingNamedSms()
            say("نام مخاطب یا متن پیام موجود نیست؛ فرمان را دوباره بگویید.")
            return
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 46)
            say("برای جست‌وجوی نام مخاطب، اجازه دسترسی به مخاطبین لازم است.")
            return
        }
        val matches = try {
            contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?",
                arrayOf("%$name%"),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
            )?.use { cursor ->
                val found = LinkedHashMap<String, SmsContactChoice>()
                val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val displayName = cursor.getString(nameIndex)?.trim().orEmpty()
                    val number = cursor.getString(numberIndex)
                        ?.let { PersianIntentEngine.normalizePhoneNumber(it) }.orEmpty()
                    if (displayName.contains(name, ignoreCase = true) && number.isNotBlank() &&
                        !found.containsKey(number)
                    ) {
                        found[number] = SmsContactChoice(displayName, number)
                    }
                }
                found.values.toList()
            }.orEmpty()
        } catch (_: Exception) {
            clearPendingNamedSms()
            say("خواندن فهرست مخاطبین ممکن نشد؛ دسترسی مخاطبین را بررسی کنید. هیچ پیامی ارسال نشد.")
            return
        }
        when (matches.size) {
            0 -> {
                clearPendingNamedSms()
                say("مخاطبی با نام $name و شماره تلفن پیدا نکردم؛ هیچ پیامی ارسال نشد.")
            }
            1 -> {
                val only = matches.single()
                val body = pendingSmsBody
                clearPendingNamedSms()
                confirmPreparedSms(only.displayName, only.number, body)
            }
            else -> {
                pendingSmsContactChoices = matches
                val list = matches.take(10).mapIndexed { index, item ->
                    "${index + 1}. ${item.displayName} — ${item.number}"
                }.joinToString("\n")
                say("${matches.size} مخاطب با نام $name پیدا کردم:\n$list\nبرای کدام‌یک ارسال کنم؟ شماره یا نام کامل را بگویید؛ مثلاً «دومی».")
            }
        }
    }

    private fun resolvePendingSmsContactChoice(raw: String): SmsContactChoice? {
        val choices = pendingSmsContactChoices
        if (choices.isEmpty()) return null
        val text = PersianIntentEngine.canonicalize(raw)
        val ordinal = PersianCommandParameters.parseContactChoiceIndex(text)
        if (ordinal != null) return choices.getOrNull(ordinal)
        val byName = choices.filter { PersianIntentEngine.canonicalize(it.displayName) == text }
        if (byName.size == 1) return byName.single()
        val spokenDigits = PersianIntentEngine.normalizePhoneNumber(raw)
        val byNumber = choices.filter { it.number.endsWith(spokenDigits.takeLast(7)) && spokenDigits.length >= 7 }
        return byNumber.singleOrNull()
    }

    private fun selectPendingSmsContact(choice: SmsContactChoice) {
        val body = pendingSmsBody
        clearPendingNamedSms()
        confirmPreparedSms(choice.displayName, choice.number, body)
    }

    private fun clearPendingNamedSms() {
        pendingSmsBody = ""
        pendingSmsRecipientName = null
        pendingPreparedSmsRecipientName = null
        awaitingSmsChannel = false
        pendingSmsContactChoices = emptyList()
    }

    private fun pickContactFor(action: String) {
        pendingContactAction = action
        val picker = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        if (picker.resolveActivity(packageManager) != null) {
            runCatching { startActivityForResult(picker, 45) }
                .onFailure {
                    pendingContactAction = null
                    say("باز کردن فهرست مخاطبین ممکن نشد.")
                }
        } else {
            pendingContactAction = null
            launch(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
                "مخاطب را در برنامه مخاطبین پیدا کنید؛ سپس دوباره فرمان بدهید.")
        }
    }

    private fun confirmCall(number: String) {
        AlertDialog.Builder(this)
            .setTitle("تأیید شماره تماس")
            .setMessage("شماره $number در شماره‌گیر باز شود؟ تماس بدون تأیید شما برقرار نمی‌شود.")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("باز کردن شماره‌گیر") { _, _ ->
                launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")),
                    "شماره‌گیر باز شد؛ برای برقراری تماس خودتان دکمه تماس را بزنید.")
            }
            .show()
    }

    private fun confirmPreparedSms(recipientName: String?, number: String, body: String) {
        if (body.isBlank()) {
            say("متنی برای ارسال وجود ندارد.")
            return
        }
        val destination = recipientName?.let { "$it ($number)" } ?: number
        val preview = body.take(3000) + if (body.length > 3000) "\n… ادامه متن نیز ارسال می‌شود." else ""
        AlertDialog.Builder(this)
            .setTitle("تأیید نهایی ارسال پیامک")
            .setMessage("گیرنده: $destination\n\nمتن پیام:\n$preview\n\nفقط اگر گیرنده و متن درست است، ارسال را تأیید کنید.")
            .setNegativeButton("لغو") { _, _ ->
                pendingSmsBody = ""
                say("ارسال پیامک لغو شد.")
            }
            .setPositiveButton("تأیید و ارسال") { _, _ ->
                val queued = AssistantAccessibilityService.queueConfirmedSmsSend(number, body)
                openSmsComposer(number, body)
                if (queued) {
                    say("درخواست ارسال تأیید شد؛ پس از تطبیق دقیق متن و شماره در برنامه پیامک، دکمه ارسال زده می‌شود. اگر برنامه اجازه ندهد، خودتان ارسال کنید.")
                } else {
                    say("پیام آماده شد؛ امکان ارسال خودکار فراهم نیست. برای ارسال، دکمه ارسال را در برنامه پیامک بزنید.")
                }
            }
            .show()
    }

    private fun openSmsComposer(number: String, body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number"))
        if (body.isNotBlank()) intent.putExtra("sms_body", body)
        launch(intent, if (body.isBlank()) {
            "صفحه پیامک باز شد؛ گیرنده و متن را بررسی کنید و فقط در صورت تمایل خودتان ارسال کنید."
        } else {
            "متن در صفحه پیامک آماده شد؛ قبل از ارسال، گیرنده و متن را بررسی کنید."
        })
    }

    private fun setBrightnessPercent(percent: Int) {
        if (percent !in 0..100) {
            say("درصد روشنایی باید بین صفر تا صد باشد.")
            return
        }
        if (!Settings.System.canWrite(this)) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                android.net.Uri.parse("package:$packageName")
            )
            launch(permissionIntent, "برای تغییر مستقیم روشنایی، اجازه تنظیمات سیستم را فعال کنید.")
            return
        }
        val value = ((percent * 255) + 50) / 100
        if (Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, value)) {
            say("روشنایی صفحه روی $percent درصد تنظیم شد.")
        } else {
            say("تغییر روشنایی انجام نشد.")
        }
    }

    private fun adjustBrightness(delta: Int) {
        if (!Settings.System.canWrite(this)) {
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                android.net.Uri.parse("package:$packageName")
            )
            launch(permissionIntent, "برای تغییر مستقیم روشنایی، اجازه تنظیمات سیستم را فعال کنید.")
            return
        }
        val current = Settings.System.getInt(
            contentResolver,
            Settings.System.SCREEN_BRIGHTNESS,
            128
        )
        val next = (current + delta).coerceIn(10, 255)
        if (Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, next)) {
            say(if (delta > 0) "روشنایی صفحه افزایش یافت." else "روشنایی صفحه کاهش یافت.")
        } else {
            say("تغییر روشنایی انجام نشد.")
        }
    }

    private fun chooseAudio() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        runCatching { startActivityForResult(picker, 42) }
            .onFailure { say("انتخاب فایل صوتی ممکن نشد.") }
    }

    @Deprecated("Handled for compatibility with the document picker result")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 43) {
            if (android.os.Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
                if (startFloatingBubbleService()) {
                    say("درخواست اجرای گوی شناور به سرویس ارسال شد؛ نمایش آن به محدودیت‌های اندروید بستگی دارد.")
                } else {
                    say("سرویس گوی شناور شروع نشد؛ وضعیت دسترسی و محدودیت باتری را بررسی کنید.")
                }
            } else say("بدون اجازه نمایش روی برنامه‌ها، گوی شناور فعال نمی‌شود.")
            return
        }
        if (requestCode == 44) {
            val modelUri = if (resultCode == RESULT_OK) data?.data else null
            if (modelUri == null) {
                say("فایل مدل انتخاب نشد.")
            } else {
                status.text = "در حال واردکردن و آماده‌سازی مدل آفلاین…"
                localModel.loadFromUri(modelUri) { message ->
                    if (!isFinishing && !isDestroyed) say(message)
                }
            }
            return
        }
        if (requestCode == 45) {
            val action = pendingContactAction
            pendingContactAction = null
            val uri = if (resultCode == RESULT_OK) data?.data else null
            if (uri == null || action == null) {
                pendingSmsBody = ""
                pendingPreparedSmsRecipientName = null
                say("انتخاب مخاطب لغو شد.")
                return
            }
            val number = runCatching {
                contentResolver.query(
                    uri,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()?.let { PersianIntentEngine.normalizePhoneNumber(it) }
            if (number.isNullOrBlank()) {
                pendingSmsBody = ""
                pendingPreparedSmsRecipientName = null
                say("شماره تلفن مخاطب خوانده نشد.")
            } else if (action == "call") {
                confirmCall(number)
            } else if (action == "prepared_sms") {
                val body = pendingSmsBody
                pendingSmsBody = ""
                val recipientName = pendingPreparedSmsRecipientName
                pendingPreparedSmsRecipientName = null
                confirmPreparedSms(recipientName, number, body)
            } else {
                val body = pendingSmsBody
                pendingSmsBody = ""
                openSmsComposer(number, body)
            }
            return
        }
        if (requestCode != 42) return
        val uri = if (resultCode == RESULT_OK) data?.data else null
        if (uri == null) {
            say("فایلی انتخاب نشد.")
            return
        }
        launch(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "در حال بازکردن آهنگ"
        )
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
                prepareRecognizer()
                if (pendingAutoListen) window.decorView.post { startListening() }
            } else {
                pendingAutoListen = false
                say("برای فرمان صوتی باید اجازه میکروفون بدهید.")
            }
        } else if (requestCode == 46) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                findPendingSmsContacts()
            } else {
                clearPendingNamedSms()
                say("بدون اجازه مخاطبین نمی‌توانم علی‌ها را از فهرست پیدا کنم؛ هیچ پیامی ارسال نشد.")
            }
        }
    }

    override fun onPause() {
        activityVisible = false
        AssistantAccessibilityService.onScreenText = null
        stopVoskListening()
        super.onPause()
    }

    private fun speakScreenText(screenText: String) {
        if (screenText.isBlank()) {
            say("متن قابل خواندن پیدا نشد.")
            return
        }
        val clipped = screenText.take(8000)
        status.text = "متن صفحه دریافت شد؛ در حال خواندن…"
        transcript.text = "متن صفحه فعلی:\n$clipped"
        val engine = tts
        if (engine == null) {
            say("متن صفحه دریافت شد، اما صدای فارسی آماده نیست.")
            return
        }
        clipped.chunked(2500).forEachIndexed { index, part ->
            engine.speak(
                part,
                if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
                null,
                "screen_read_$index"
            )
        }
        if (screenText.length > clipped.length) {
            engine.speak("بخش بیشتری از متن وجود دارد که برای جلوگیری از خواندن بیش از حد، در این نوبت حذف شد.", TextToSpeech.QUEUE_ADD, null, "screen_read_limit")
        }
    }

    override fun onDestroy() {
        continuousConversationEnabled = false
        stopVoskListening()
        runCatching { voskModel?.close() }
        voskModel = null
        localModel.close()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    companion object {
        private const val PERSIAN_VOSK_MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-fa-0.42.zip"
    }

}
