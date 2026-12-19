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
class LocalModelAssistant(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var closed = false
    private val maxModelBytes = 512L * 1024L * 1024L

    fun loadExisting(onState: (String) -> Unit) {
        worker.execute {
            val modelFile = File(context.filesDir, "assistant-model.litertlm")
            if (!modelFile.isFile || modelFile.length() == 0L) {
                main.post { onState("برای فعال‌کردن هوش مصنوعی محلی، فایل مدل را انتخاب کنید.") }
            } else {
                initializeModel(modelFile, onState)
            }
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
                                    "حجم مدل بیش از حد مجاز است؛ حداکثر ۵۱۲ مگابایت."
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
                main.post { onState("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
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
                        "تو یک دستیار فارسی‌زبان و محلی هستی. پاسخ‌ها را روشن، طبیعی و متناسب با منظور جمله بده. " +
                            "فارسی محاوره‌ای، غلط‌های رایج گفتار به متن، جمله‌های ناقص و ارجاع‌های روشن به گفتگوی اخیر را در نظر بگیر. " +
                            "اگر مرجع ضمیر یا منظور جمله از گفتگو مشخص نیست، حدس نزن و یک سؤال کوتاه بپرس. " +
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

    private fun initializeModel(modelFile: File, onState: (String) -> Unit) {
        try {
            val candidate = createCandidate(modelFile)
            val oldConversation = conversation
            val oldEngine = engine
            engine = candidate.engine
            conversation = candidate.conversation
            runCatching { oldConversation?.close() }
            runCatching { oldEngine?.close() }
            main.post { onState("مدل هوش مصنوعی آفلاین آماده است.") }
        } catch (error: Exception) {
            main.post { onState("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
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
            val parsed = runCatching {
                val activeEngine = engine ?: return@runCatching null
                val classifier = activeEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "You are a Persian intent classifier, not an agent. " +
                                "Never execute, suggest, or invent device actions. " +
                                "Return one JSON object only. Allowed kind values: ACTION, QUESTION, AMBIGUOUS, NEGATED, UNKNOWN. " +
                                "Allowed target values: WIFI, BLUETOOTH, AIRPLANE, LOCATION, BATTERY, HOTSPOT, LANGUAGE, DATE_TIME, ACCESSIBILITY, APPS, PRIVACY, VOLUME, BRIGHTNESS, CAMERA, MUSIC, MAPS, ALARM, PHONE, MESSAGES, CALENDAR, CONTACTS, FILES, TIMER, SETTINGS. " +
                                "Allowed operation values: ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, ASK, UNSPECIFIED. " +
                                "For ACTION, choose only one allowed target and operation. If multiple targets, use AMBIGUOUS. " +
                            "APPS means opening installed-app management only; never use APPS to launch a named app. " +
                            "Do not infer a phone action from a general question or a vague statement. " +
                                "If the sentence denies or forbids an action, use NEGATED. If uncertain or unsupported, use UNKNOWN. " +
                                "Never output an arbitrary command, app package, URL, or code. " +
                                "Interpret meaning, not keyword presence. Examples: 'دیگه صدای گوشی رو نمی‌شنوم' is not automatically a volume command; " +
                                "'می‌شه اینترنت رو برام قطع کنی؟' means DISABLE WIFI only when the user clearly requests that action; " +
                                "'نمی‌خوام بلوتوث روشن بشه' is NEGATED, not ENABLE. " +
                                "If the user says 'همونو انجام بده' or 'مثل قبلی', use context only when exactly one clear referent exists; otherwise AMBIGUOUS. " +
                                "A question about how to change a setting is QUESTION, not ACTION. " +
                                "JSON schema: {\"kind\":\"UNKNOWN\",\"target\":\"\",\"operation\":\"UNSPECIFIED\",\"confidence\":0.0}"
                        )
                    )
                )
                try {
                    val prompt = "متن فارسی کاربر را فقط از نظر منظور دسته‌بندی کن. هیچ فرمانی اجرا نکن. " +
                        "اگر کاربر به چیزی در گفتگوی اخیر اشاره کرد، فقط وقتی مرجع روشن است از آن استفاده کن؛ " +
                        "در غیر این صورت UNKNOWN یا AMBIGUOUS برگردان.\n" +
                        "گفتگوی اخیر:\n" + recentContext.take(1800) +
                        "\nدرخواست فعلی:\n" + userText.take(600) +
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

    fun close() {
        if (closed) return
        closed = true
        worker.execute { releaseLoadedModel() }
        worker.shutdown()
    }
}
