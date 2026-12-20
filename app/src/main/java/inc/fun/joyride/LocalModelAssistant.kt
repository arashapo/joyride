package inc.`fun`.joyride

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import dev.ffmpegkit.llama.Llama
import dev.ffmpegkit.llama.LlamaConfig
import dev.ffmpegkit.llama.LlamaModel
import kotlinx.coroutines.runBlocking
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
    private var ggufModel: LlamaModel? = null
    private var closed = false
    private val maxModelBytes = 600_000_000L

    companion object {
        // Activity recreation can create a second assistant instance while an
        // earlier import is still running. Serialize access to the shared files.
        private val modelStorageLock = Any()
    }

    fun loadExisting(onState: (String) -> Unit) {
        worker.execute {
            synchronized(modelStorageLock) {
            val ggufFile = File(context.filesDir, "assistant-model.gguf")
            val ggufTemp = File(context.filesDir, "assistant-model.gguf.tmp")
            val ggufBackup = File(context.filesDir, "assistant-model.gguf.bak")
            val ggufFailed = File(context.filesDir, "assistant-model.gguf.failed")
            if (ggufFile.exists() || ggufBackup.exists() || ggufTemp.exists()) {
                if (!LocalModelFileRecovery.recover(ggufFile, ggufTemp, ggufBackup, ggufFailed)) {
                    main.post { onState("بازیابی مدل فارسی GGUF ناموفق بود؛ نسخه پشتیبان حفظ شده است.") }
                    return@execute
                }
                if (!ggufFile.isFile || ggufFile.length() !in 1..maxModelBytes) {
                    main.post { onState("فایل مدل فارسی GGUF معتبر یا در محدوده ۶۰۰ مگابایت نیست.") }
                } else initializeGgufModel(ggufFile, onState)
            } else {
                val modelFile = File(context.filesDir, "assistant-model.litertlm")
                val temporaryFile = File(context.filesDir, "assistant-model.litertlm.tmp")
                val backupFile = File(context.filesDir, "assistant-model.litertlm.bak")
                val failedFile = File(context.filesDir, "assistant-model.litertlm.failed")
                if (!LocalModelFileRecovery.recover(modelFile, temporaryFile, backupFile, failedFile)) {
                    main.post { onState("بازیابی مدل قبلی از فایل پشتیبان ممکن نشد؛ فایل پشتیبان حذف نشده است.") }
                    return@execute
                }
                if (!modelFile.isFile || modelFile.length() == 0L) {
                    main.post { onState("برای درک آزاد فارسی، مدل فارسی GGUF را انتخاب کنید.") }
                } else if (modelFile.length() > maxModelBytes) {
                    main.post { onState("حجم مدل از سقف ۶۰۰ مگابایت بیشتر است؛ فایل حفظ شد.") }
                } else initializeModel(modelFile, onState)
            }
            }
        }
    }

    fun loadFromUri(uri: Uri, onState: (String) -> Unit) {
        worker.execute {
            synchronized(modelStorageLock) {
            try {
                val displayName = context.contentResolver.query(
                    uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }.orEmpty()
                val isGguf = displayName.endsWith(".gguf", ignoreCase = true)
                val modelFile = File(
                    context.filesDir,
                    if (isGguf) "assistant-model.gguf" else "assistant-model.litertlm"
                )
                val temporaryFile = File(
                    context.filesDir,
                    if (isGguf) "assistant-model.gguf.tmp" else "assistant-model.litertlm.tmp"
                )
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
                if (isGguf) installCandidateGgufModel(temporaryFile, modelFile, onState) else installCandidateModel(temporaryFile, modelFile, onState)
            } catch (error: Exception) {
                main.post { onState("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
            }
            }
        }
    }

    private fun createGgufCandidate(modelFile: File): LlamaModel = runBlocking {
        Llama.loadModel(
            modelPath = modelFile.absolutePath,
            config = LlamaConfig(
                contextSize = 2048,
                threads = 4,
                gpuLayers = 0,
                temperature = 0.15f,
                topP = 0.8f,
                topK = 20
            )
        )
    }

    private fun initializeGgufModel(modelFile: File, onState: (String) -> Unit) {
        val backupFile = File(context.filesDir, "assistant-model.gguf.bak")
        try {
            val candidate = createGgufCandidate(modelFile)
            val old = ggufModel
            ggufModel = candidate
            old?.let { runCatching { Llama.releaseModel(it) } }
            runCatching { conversation?.close() }
            conversation = null
            runCatching { engine?.close() }
            engine = null
            LocalModelFileRecovery.discardBackupAfterSuccessfulLoad(backupFile)
            main.post { onState("مدل فارسی محلی بارگذاری شد؛ موتور GGUF آماده است.") }
        } catch (error: Exception) {
            val restored = backupFile.isFile &&
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(
                    modelFile, backupFile, File(context.filesDir, "assistant-model.gguf.failed")
                )
            main.post {
                onState(
                    if (restored) "مدل جدید بارگذاری نشد؛ نسخه قبلی بازیابی شد."
                    else "بارگذاری مدل فارسی ناموفق بود: ${error.message ?: "خطای ناشناخته"}"
                )
            }
        }
    }

    private fun installCandidateGgufModel(
        temporaryFile: File,
        modelFile: File,
        onState: (String) -> Unit
    ) {
        val backupFile = File(context.filesDir, "assistant-model.gguf.bak")
        val failedFile = File(context.filesDir, "assistant-model.gguf.failed")
        var installed = false
        var candidate: LlamaModel? = null
        try {
            if (backupFile.exists()) {
                check(ggufModel != null && backupFile.delete()) {
                    "نسخه پشتیبان مدل فارسی هنوز تعیین تکلیف نشده است."
                }
            }
            if (modelFile.exists()) check(modelFile.renameTo(backupFile)) {
                "پشتیبان‌گیری از مدل قبلی ممکن نشد."
            }
            check(temporaryFile.renameTo(modelFile)) { "ذخیره مدل فارسی در مسیر نهایی ناموفق بود." }
            installed = true
            candidate = createGgufCandidate(modelFile)
            val old = ggufModel
            ggufModel = candidate
            candidate = null
            old?.let { runCatching { Llama.releaseModel(it) } }
            runCatching { conversation?.close() }
            conversation = null
            runCatching { engine?.close() }
            engine = null
            if (backupFile.exists()) check(backupFile.delete()) { "مدل جدید فعال شد اما پاک‌کردن نسخه پشتیبان ممکن نشد." }
            if (failedFile.exists()) failedFile.delete()
            main.post { onState("مدل فارسی محلی با موفقیت بارگذاری شد.") }
        } catch (error: Exception) {
            candidate?.let { runCatching { Llama.releaseModel(it) } }
            val restored = if (backupFile.isFile) {
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(modelFile, backupFile, failedFile)
            } else if (installed && modelFile.exists()) {
                if (failedFile.exists()) failedFile.delete()
                modelFile.renameTo(failedFile)
            } else true
            if (temporaryFile.exists()) temporaryFile.delete()
            main.post {
                onState(
                    "مدل فارسی نصب نشد؛ " +
                        LocalModelFileRecovery.installFailureRecoveryMessage(backupFile.exists(), restored) +
                        " ${error.message ?: "خطای ناشناخته"}"
                )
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

    private fun initializeModel(modelFile: File, onState: (String) -> Unit) {
        val backupFile = File(context.filesDir, "assistant-model.litertlm.bak")
        val failedFile = File(context.filesDir, "assistant-model.litertlm.failed")
        try {
            val candidate = createCandidate(modelFile)
            val oldConversation = conversation
            val oldEngine = engine
            engine = candidate.engine
            conversation = candidate.conversation
            runCatching { oldConversation?.close() }
            runCatching { oldEngine?.close() }
            LocalModelFileRecovery.discardBackupAfterSuccessfulLoad(backupFile)
            main.post { onState("مدل هوش مصنوعی آفلاین آماده است.") }
        } catch (firstError: Exception) {
            val restored = backupFile.isFile && backupFile.length() in 1..maxModelBytes &&
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(
                    modelFile, backupFile, failedFile
                )
            if (restored) {
                try {
                    val fallback = createCandidate(modelFile)
                    val oldConversation = conversation
                    val oldEngine = engine
                    engine = fallback.engine
                    conversation = fallback.conversation
                    runCatching { oldConversation?.close() }
                    runCatching { oldEngine?.close() }
                    main.post { onState("مدل جدید قابل بارگذاری نبود؛ مدل قبلی با موفقیت بازیابی شد.") }
                    return
                } catch (backupError: Exception) {
                    main.post {
                        onState("مدل جدید و نسخه پشتیبان بارگذاری نشدند؛ فایل پشتیبان حفظ شده است. خطا: ${backupError.message ?: firstError.message ?: "ناشناخته"}")
                    }
                    return
                }
            }
            main.post { onState("بارگذاری مدل انجام نشد: ${firstError.message ?: "خطای ناشناخته"}") }
        }
    }

    /**
     * Install the candidate at its final path before initializing it.
     * LiteRT may access modelPath lazily, so initializing from the temporary
     * filename and then renaming that file can leave the engine pointing at a
     * path that no longer exists. The previous model remains in .bak until the
     * candidate initialized successfully from its final installed path.
     */
    private fun installCandidateModel(temporaryFile: File, modelFile: File, onState: (String) -> Unit) {
        var candidate: LoadedModel? = null
        val backupFile = File(context.filesDir, "assistant-model.litertlm.bak")
        val failedFile = File(context.filesDir, "assistant-model.litertlm.failed")
        var candidateInstalled = false
        try {
            // A leftover backup is only disposable after the currently active
            // model has already loaded successfully in this process.
            if (backupFile.exists()) {
                check(conversation != null && backupFile.delete()) {
                    "نسخه پشتیبان قبلی هنوز تعیین تکلیف نشده است؛ برای جلوگیری از حذف مدل سالم، واردکردن مدل جدید متوقف شد."
                }
            }

            if (modelFile.exists()) {
                check(modelFile.renameTo(backupFile)) { "پشتیبان‌گیری از مدل قبلی ممکن نشد." }
            }
            if (!temporaryFile.renameTo(modelFile)) {
                error("ذخیره مدل جدید در مسیر نهایی انجام نشد.")
            }
            candidateInstalled = true

            // Initialize from the final persistent path, not the temporary path.
            candidate = createCandidate(modelFile)

            val oldConversation = conversation
            val oldEngine = engine
            engine = candidate.engine
            conversation = candidate.conversation
            candidate = null
            runCatching { oldConversation?.close() }
            runCatching { oldEngine?.close() }

            // The new model is now initialized from its final path.
            runCatching { if (backupFile.exists()) backupFile.delete() }
            runCatching { if (failedFile.exists()) failedFile.delete() }
            main.post { onState("مدل هوش مصنوعی آفلاین آماده است.") }
        } catch (error: Exception) {
            candidate?.let {
                runCatching { it.conversation.close() }
                runCatching { it.engine.close() }
            }
            // Restore the old model only through checked file operations. Never
            // report recovery as successful if a stale failed-file blocks the move.
            val hadPreviousModel = backupFile.isFile
            val restoredPrevious = if (hadPreviousModel) {
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(
                    modelFile, backupFile, failedFile
                )
            } else {
                if (candidateInstalled && modelFile.exists()) {
                    if (failedFile.exists() && !failedFile.delete()) {
                        false
                    } else {
                        modelFile.renameTo(failedFile)
                    }
                } else {
                    true
                }
            }
            if (temporaryFile.exists()) temporaryFile.delete()
            main.post {
                val recoveryMessage = LocalModelFileRecovery.installFailureRecoveryMessage(
                    hadPreviousModel, restoredPrevious
                )
                onState("مدل جدید بارگذاری نشد؛ $recoveryMessage ${error.message ?: "خطای ناشناخته"}")
            }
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
                            "تو فقط یک دسته‌بند معنای فرمان فارسی هستی، نه عامل اجرایی. " +
                                "همیشه دستورها و تحلیل داخلی را فارسی در نظر بگیر، اما خروجی را فقط به شکل یک شیء JSON بده. " +
                                "هیچ فرمانی را اجرا نکن و هیچ کار تازه‌ای پیشنهاد یا اختراع نکن. " +
                                "مقادیر مجاز kind: ACTION, QUESTION, AMBIGUOUS, NEGATED, UNKNOWN. " +
                                "مقادیر مجاز target: WIFI, MOBILE_DATA, BLUETOOTH, AIRPLANE, LOCATION, BATTERY, HOTSPOT, LANGUAGE, DATE_TIME, ACCESSIBILITY, APPS, PRIVACY, VOLUME, BRIGHTNESS, CAMERA, MUSIC, MAPS, ALARM, PHONE, MESSAGES, CALENDAR, CONTACTS, FILES, TIMER, SETTINGS. " +
                                "مقادیر مجاز operation: ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, ASK, UNSPECIFIED. " +
                                "برای ACTION فقط یک هدف و یک عملیات مجاز انتخاب کن؛ اگر چند هدف وجود دارد AMBIGUOUS بده. " +
                                "APPS فقط به معنی بازکردن مدیریت برنامه‌های نصب‌شده است؛ برای اجرای برنامه‌ای با نام مشخص از APPS استفاده نکن. " +
                                "از سؤال عمومی یا جمله مبهم، فرمان گوشی نتیجه نگیر. " +
                                "اگر جمله انجام کاری را منع یا نفی می‌کند NEGATED بده. اگر مطمئن نیستی یا هدف پشتیبانی نمی‌شود UNKNOWN بده. " +
                                "هیچ فرمان دلخواه، نام بسته برنامه، نشانی اینترنتی یا کد تولید نکن. " +
                                "معنای کل جمله را بفهم، نه صرفاً وجود یک واژه را. " +
                                "«صدای گوشی را نمی‌شنوم» فرمان افزایش صدا نیست. " +
                                "«میشه اینترنت رو برام قطع کنی؟» فقط وقتی ACTION و DISABLE است که درخواست روشن باشد. " +
                                "«نمی‌خوام بلوتوث روشن بشه» حتماً NEGATED است. " +
                                "«همونو انجام بده» یا «مثل قبلی» فقط وقتی قابل تفسیر است که در متن گفتگو دقیقاً یک مرجع روشن وجود داشته باشد؛ وگرنه AMBIGUOUS بده. " +
                                "سؤال درباره روش تغییر تنظیمات QUESTION است، نه ACTION. " +
                                "نمونه های معنایی را دقیق رعایت کن: «میشه نت گوشی رو قطع کنی؟» یعنی ACTION با MOBILE_DATA و DISABLE؛ " +
                                "«چرا اینترنت گوشی قطع میشه؟» یعنی QUESTION؛ " +
                                "«نمیخوام وای فای روشن بشه» یعنی NEGATED و هرگز ACTION نیست؛ " +
                                "«اینترنت رو خاموش کن» چون نوع اتصال روشن نیست AMBIGUOUS است؛ " +
                                "«همونو خاموش کن» بدون مرجع یکتای روشن در گفتگوی اخیر AMBIGUOUS است؛ " +
                                "«صدای گوشی رو نمی شنوم» گزارش مشکل است، نه دستور افزایش صدا؛ " +
                                "«فایل منیجر رو باز کن» یعنی ACTION با FILES و OPEN؛ " +
                                "«بلوتوث روشن نباشه» یعنی ACTION با BLUETOOTH و DISABLE؛ " +
                                "«نمیخوام بلوتوث روشن بشه» یعنی NEGATED؛ " +
                                "واژه های چسبیده و پسوندهای محاوره ای مثل «بلوتوثو»، «دیتامو»، «وایفایو» را تشخیص بده. " +
                                "اگر دو هدف مستقل در جمله هست، یک هدف را انتخاب نکن و AMBIGUOUS بده. " +
                                "اگر متن فقط بخشی از یک فرمان است یا فعل/هدف ناقص شنیده شده، UNKNOWN یا AMBIGUOUS بده. " +
                                "JSON schema: {\"kind\":\"UNKNOWN\",\"target\":\"\",\"operation\":\"UNSPECIFIED\",\"confidence\":0.0}"
                        )
                    )
                )
                try {
                    val prompt = "متن فارسی کاربر را فقط از نظر منظور دسته‌بندی کن. هیچ فرمانی اجرا نکن. " +
                        "شکل‌های محاوره‌ای مثل «رو»، «واسه»، «می‌خوام»، «میشه»، «خاموشش کن»، «وصلش کن» و غلط‌های شنیداری را با توجه به جمله تفسیر کن. " +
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
