package inc.`fun`.joyride

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import java.io.File
import java.util.concurrent.Executors

/**
 * Optional local text model. The model is selected by the user and stored only
 * in app-private storage. All engine/conversation operations share one worker.
 */
class LocalModelAssistant private constructor(private val context: Context) {
    companion object {
        private val instanceLock = Any()
        private var sharedInstance: LocalModelAssistant? = null
        private var leaseCount = 0

        fun acquire(context: Context): LocalModelAssistant = synchronized(instanceLock) {
            val instance = sharedInstance ?: LocalModelAssistant(context.applicationContext).also {
                sharedInstance = it
            }
            leaseCount++
            instance
        }
    }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private val maxModelBytes = 500_000_000L

    fun loadExisting(onState: (String) -> Unit) {
        worker.execute { loadExistingOnWorker(onState) }
    }

    /** Must be called on the single model worker. Allows the bubble to load lazily. */
    private fun loadExistingOnWorker(onState: ((String) -> Unit)? = null) {
        if (engine != null) {
            onState?.let { callback -> main.post { callback("مدل هوش مصنوعی آفلاین آماده است.") } }
            return
        }
        val modelFile = File(context.filesDir, "assistant-model.litertlm")
        val temporaryFile = File(context.filesDir, "assistant-model.litertlm.tmp")
        val backupFile = File(context.filesDir, "assistant-model.litertlm.bak")
        if (!LocalModelFileRecovery.recover(modelFile, temporaryFile, backupFile)) {
            onState?.let { callback ->
                main.post { callback("بازیابی مدل قبلی از فایل پشتیبان ممکن نشد؛ فایل پشتیبان حذف نشده است.") }
            }
            return
        }
        if (!modelFile.isFile || modelFile.length() == 0L) {
            onState?.let { callback ->
                main.post { callback("برای فعال‌کردن هوش مصنوعی محلی، فایل مدل را انتخاب کنید.") }
            }
        } else if (modelFile.length() > maxModelBytes) {
            onState?.let { callback ->
                main.post {
                    callback("مدل ذخیره‌شده بیش از سقف ۵۰۰ مگابایت است؛ برای استفاده، یک مدل سازگار کوچک‌تر وارد کنید. فایل قبلی حذف نشده است.")
                }
            }
        } else {
            initializeModel(modelFile, onState)
        }
    }

    fun loadFromUri(uri: Uri, onState: (String) -> Unit) {
        worker.execute {
            try {
                val modelFile = File(context.filesDir, "assistant-model.litertlm")
                val temporaryFile = File(context.filesDir, "assistant-model.litertlm.tmp")
                temporaryFile.delete()
                try {
                    val source = requireNotNull(context.contentResolver.openInputStream(uri)) {
                        "خواندن فایل مدل ممکن نشد."
                    }
                    source.use { input ->
                        temporaryFile.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= maxModelBytes) {
                                    "حجم مدل بیش از حد مجاز است؛ حداکثر ۵۰۰ مگابایت."
                                }
                                output.write(buffer, 0, count)
                            }
                        }
                    }
                    require(temporaryFile.length() > 0L) { "فایل مدل خالی است." }
                } catch (error: Exception) {
                    temporaryFile.delete()
                    throw error
                }
                installCandidateModel(temporaryFile, modelFile, onState)
            } catch (error: Exception) {
                onState?.let { callback -> main.post { callback("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") } }
            }
        }
    }

    private data class LoadedModel(val engine: Engine, val conversation: Conversation)

    private fun createCandidate(modelFile: File): LoadedModel {
        val candidateEngine = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                cacheDir = context.cacheDir.absolutePath
            )
        )
        try {
            candidateEngine.initialize()
            val candidateConversation = candidateEngine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(
                        "تو یک دستیار فارسی‌زبان و محلی هستی و فقط به فارسی پاسخ می‌دهی. " +
                            "فارسی معیار و محاوره‌ای ایران، گفتار روزمره، کوتاه‌نویسی، نیم‌فاصله، شکل‌های چسبیده واژه‌ها و خطاهای رایج تبدیل گفتار به متن را بفهم. " +
                            "منظور جمله را از کل عبارت بفهم، نه از یک کلمه تنها. " +
                            "به تفاوت درخواست، سؤال، پیشنهاد، نقل‌قول، شوخی، نفی و منع توجه کن. " +
                            "اگر مرجع ضمیر یا منظور جمله از گفتگوی اخیر روشن نیست، حدس نزن و فقط یک سؤال کوتاه بپرس. " +
                            "اطلاعاتی را که کاربر نگفته به او نسبت نده و پاسخ ساختگی نساز. " +
                            "تو اجازه اجرای مستقیم فرمان‌های گوشی را نداری؛ فقط راهنمایی متنی ارائه کن. " +
                            "اگر مطمئن نیستی، صادقانه بگو."
                    )
                )
            )
            return LoadedModel(candidateEngine, candidateConversation)
        } catch (error: Exception) {
            runCatching { candidateEngine.close() }
            throw error
        }
    }

    private fun initializeModel(modelFile: File, onState: ((String) -> Unit)?) {
        try {
            val candidate = createCandidate(modelFile)
            val oldConversation = conversation
            val oldEngine = engine
            engine = candidate.engine
            conversation = candidate.conversation
            runCatching { oldConversation?.close() }
            runCatching { oldEngine?.close() }
            onState?.let { callback -> main.post { callback("مدل هوش مصنوعی آفلاین آماده است.") } }
        } catch (error: Exception) {
            onState?.let { callback ->
                main.post { callback("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
            }
        }
    }

    /**
     * Validate and initialize the new model before replacing the saved model.
     * A failed import keeps both the previous model file and loaded engine intact.
     */
    private fun installCandidateModel(temporaryFile: File, modelFile: File, onState: (String) -> Unit) {
        var candidate: LoadedModel? = null
        val backupFile = File(context.filesDir, "assistant-model.litertlm.bak")
        try {
            candidate = createCandidate(temporaryFile)
            backupFile.delete()
            val hadPreviousModel = modelFile.exists()
            if (hadPreviousModel) {
                check(modelFile.renameTo(backupFile)) { "پشتیبان‌گیری از مدل قبلی ممکن نشد." }
            }
            if (!temporaryFile.renameTo(modelFile)) {
                if (hadPreviousModel) backupFile.renameTo(modelFile)
                error("ذخیره مدل جدید انجام نشد.")
            }

            val oldConversation = conversation
            val oldEngine = engine
            engine = candidate.engine
            conversation = candidate.conversation
            candidate = null
            runCatching { oldConversation?.close() }
            runCatching { oldEngine?.close() }
            backupFile.delete()
            main.post { onState("مدل هوش مصنوعی آفلاین آماده است.") }
        } catch (error: Exception) {
            candidate?.let {
                runCatching { it.conversation.close() }
                runCatching { it.engine.close() }
            }
            if (backupFile.exists() && !modelFile.exists()) backupFile.renameTo(modelFile)
            temporaryFile.delete()
            main.post { onState("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
        }
    }

    /**
     * Uses the optional on-device model only as a semantic classifier.
     * Its output is parsed into a strict allowlisted intent; it never supplies
     * executable code, Android intents, package names, or arbitrary actions.
     */
    fun interpretCommand(
        userText: String,
        recentContext: String = "",
        onResult: (PersianCommandUnderstanding.Result?) -> Unit
    ) {
        worker.execute {
            if (engine == null) loadExistingOnWorker()
            val parsed = runCatching {
                val activeEngine = engine ?: return@runCatching null
                val classifier = activeEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "تو فقط یک دسته‌بند معنای فرمان فارسی هستی، نه عامل اجرایی. " +
                                "همیشه دستورها و تحلیل داخلی را فارسی در نظر بگیر، اما خروجی را فقط به شکل یک شیء JSON بده. " +
                                "هیچ فرمانی را اجرا نکن و هیچ کار تازه‌ای پیشنهاد یا اختراع نکن. " +
                                "مقادیر مجاز kind: ACTION, QUESTION, AMBIGUOUS, NEGATED, UNKNOWN. " +
                                "مقادیر مجاز target: WIFI, BLUETOOTH, AIRPLANE, LOCATION, BATTERY, HOTSPOT, LANGUAGE, DATE_TIME, ACCESSIBILITY, APPS, PRIVACY, VOLUME, SPEAKERPHONE, BRIGHTNESS, CAMERA, MUSIC, READ_TEXT, MAPS, ALARM, PHONE, MESSAGES, CALENDAR, CONTACTS, FILES, TIMER, SETTINGS. " +
                                "مقادیر مجاز operation: ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, PLAY, ASK, UNSPECIFIED. " +
                                "برای ACTION فقط یک هدف و یک عملیات مجاز انتخاب کن؛ اگر چند هدف وجود دارد AMBIGUOUS بده. " +
                                "APPS فقط به معنی بازکردن مدیریت برنامه‌های نصب‌شده است؛ برای اجرای برنامه‌ای با نام مشخص از APPS استفاده نکن. " +
                                "از سؤال عمومی یا جمله مبهم، فرمان گوشی نتیجه نگیر. " +
                                "اگر جمله انجام کاری را منع یا نفی می‌کند NEGATED بده. اگر مطمئن نیستی یا هدف پشتیبانی نمی‌شود UNKNOWN بده. " +
                                "هیچ فرمان دلخواه، نام بسته برنامه، نشانی اینترنتی یا کد تولید نکن. " +
                                "معنای کل جمله را بفهم، نه صرفاً وجود یک واژه را. " +
                                "نمونه‌ها: «به علی زنگ بزن» یعنی ACTION/PHONE/UNSPECIFIED؛ «به علی پیام بده» یعنی ACTION/MESSAGES/UNSPECIFIED؛ " +
                                "«آهنگ بذار» یعنی ACTION/MUSIC/PLAY؛ «متن صفحه رو بخون» یعنی ACTION/READ_TEXT/OPEN؛ " +
                                "«بلندگو رو روشن کن» یعنی ACTION/SPEAKERPHONE/ENABLE و «بلندگو رو خاموش کن» یعنی ACTION/SPEAKERPHONE/DISABLE؛ " +
                                "«وای فای رو خاموش نکن» یعنی NEGATED. این نمونه‌ها فقط الگو هستند و باید کل جمله بررسی شود. " +
                                "«صدای گوشی را نمی‌شنوم» فرمان افزایش صدا نیست. " +
                                "«میشه اینترنت رو برام قطع کنی؟» فقط وقتی ACTION و DISABLE است که درخواست روشن باشد. " +
                                "«نمی‌خوام بلوتوث روشن بشه» حتماً NEGATED است. " +
                                "«همونو انجام بده» یا «مثل قبلی» فقط وقتی قابل تفسیر است که در متن گفتگو دقیقاً یک مرجع روشن وجود داشته باشد؛ وگرنه AMBIGUOUS بده. " +
                                "سؤال درباره روش تغییر تنظیمات QUESTION است، نه ACTION. " +
                                "JSON schema: {\"kind\":\"UNKNOWN\",\"target\":\"\",\"operation\":\"UNSPECIFIED\",\"confidence\":0.0}"
                        )
                    )
                )
                try {
                    val prompt = "متن فارسی کاربر را فقط از نظر منظور دسته‌بندی کن. هیچ فرمانی اجرا نکن. " +
                        "شکل‌های محاوره‌ای مثل «رو»، «واسه»، «می‌خوام»، «میشه»، «خاموشش کن»، «وصلش کن» و غلط‌های شنیداری را با توجه به جمله تفسیر کن. " +
                        "اگر کاربر به چیزی در گفتگوی اخیر اشاره کرد، فقط وقتی مرجع روشن است از آن استفاده کن؛ " +
                        "در غیر این صورت UNKNOWN یا AMBIGUOUS برگردان.\n" +
                        "گفتگوی اخیر (فقط برای ارجاع‌های روشن):\n" + recentContext.takeLast(900) +
                        "\nدرخواست فعلی:\n" + userText.take(400) +
                        "\nفقط JSON مطابق schema برگردان."
                    val output = classifier.sendMessage(prompt)?.toString().orEmpty()
                    val json = Regex("\\{[\\s\\S]*?\\}").find(output)?.value ?: return@runCatching null
                    val obj = org.json.JSONObject(json)
                    val kind = runCatching {
                        PersianCommandUnderstanding.Kind.valueOf(obj.optString("kind").uppercase())
                    }.getOrNull() ?: return@runCatching null
                    val confidence = obj.optDouble("confidence", 0.0).toFloat().coerceIn(0f, 1f)
                    if (kind == PersianCommandUnderstanding.Kind.UNKNOWN) return@runCatching null
                    val target = obj.optString("target").takeIf { it.isNotBlank() }?.let { value ->
                        runCatching { PersianCommandUnderstanding.Target.valueOf(value.uppercase()) }.getOrNull()
                    }
                    val operation = runCatching {
                        PersianCommandUnderstanding.Operation.valueOf(
                            obj.optString("operation", "UNSPECIFIED").uppercase()
                        )
                    }.getOrDefault(PersianCommandUnderstanding.Operation.UNSPECIFIED)
                    val candidate = PersianCommandUnderstanding.Result(
                        kind = kind,
                        target = target,
                        operation = operation,
                        normalizedCommand = PersianIntentEngine.canonicalize(userText),
                        confidence = confidence
                    )
                    when (kind) {
                        PersianCommandUnderstanding.Kind.ACTION -> {
                            if (confidence < 0.82f ||
                                !PersianCommandUnderstanding.isCompatibleAction(candidate)
                            ) return@runCatching null
                        }
                        PersianCommandUnderstanding.Kind.QUESTION,
                        PersianCommandUnderstanding.Kind.AMBIGUOUS,
                        PersianCommandUnderstanding.Kind.NEGATED -> {
                            if (confidence < 0.72f) return@runCatching null
                        }
                        else -> return@runCatching null
                    }
                    candidate
                } finally {
                    runCatching { classifier.close() }
                }
            }.getOrNull()
            main.post { onResult(parsed) }
        }
    }

    fun ask(prompt: String, onReply: (String?) -> Unit) {
        worker.execute {
            if (engine == null) loadExistingOnWorker()
            val answer = runCatching {
                conversation?.sendMessage(prompt)?.toString()
            }.getOrNull()
            main.post { onReply(answer) }
        }
    }

    private fun releaseLoadedModel() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
    }

    /** Release this Activity/Service lease; keep one shared engine while another owner is alive. */
    fun close() {
        val shouldUnload = synchronized(instanceLock) {
            if (sharedInstance !== this || leaseCount <= 0) false
            else {
                leaseCount--
                leaseCount == 0
            }
        }
        if (shouldUnload) worker.execute { releaseLoadedModel() }
    }
}
