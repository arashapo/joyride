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
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Persian-first local language engine. GGUF is the primary Persian runtime;
 * legacy LiteRT-LM remains supported. Model files stay in app-private storage.
 */
class LocalModelAssistant(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var ggufModel: LlamaModel? = null
    @Volatile private var closed = false
    private val maxModelBytes = 600_000_000L

    companion object {
        internal const val QWEN_PRIMARY_URL =
            "https://huggingface.co/MohammadBeigi/Qwen3.5-0.8B-Persian-Agent-GGUF/resolve/main/Qwen3.5-0.8B-Persian-Agent-Q4_K_M.gguf"
        // Independent mirror; downloaded bytes are accepted only after SHA-256 verification.
        internal const val QWEN_MIRROR_URL =
            "https://huffingface.co/MohammadBeigi/Qwen3.5-0.8B-Persian-Agent-GGUF/resolve/main/Qwen3.5-0.8B-Persian-Agent-Q4_K_M.gguf"
        internal const val QWEN_SHA256 = "da5b39e0e2dc50306f71dcefebaac3a80fe4b731891de963018a9fef888a11a8"

        // Activity recreation can create a second assistant instance while an
        // earlier import is still running. Serialize access to the shared files.
        private val modelStorageLock = Any()

        internal fun chooseTranscriptFromModelOutput(output: String, candidates: List<String>): String? {
            val json = Regex("\\{[\\s\\S]*?\\}").find(output)?.value ?: return null
            val obj = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return null
            val index = obj.optInt("id", -1)
            val confidence = obj.optDouble("confidence", 0.0)
            return candidates.getOrNull(index)?.takeIf { confidence >= 0.72 }
        }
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
                }.orEmpty().ifBlank { uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty() }
                val mimeType = context.contentResolver.getType(uri).orEmpty()
                val isGguf = displayName.endsWith(".gguf", ignoreCase = true) ||
                    mimeType.contains("gguf", ignoreCase = true)
                val isLiteRt = displayName.endsWith(".litertlm", ignoreCase = true) ||
                    mimeType.contains("litertlm", ignoreCase = true)
                require(isGguf || isLiteRt) {
                    "فقط فایل مدل GGUF فارسی یا فایل قدیمی LiteRT-LM پشتیبانی می‌شود."
                }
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
                                    "حجم مدل بیش از حد مجاز است؛ حداکثر ۶۰۰ مگابایت."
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

    /**
     * Downloads the public Persian-tuned GGUF once, only after an explicit user tap.
     * No prompts, transcripts, or conversation data are sent to the model host.
     */
    fun downloadPersianModel(
        sourceUrl: String = QWEN_PRIMARY_URL,
        onProgress: (Int) -> Unit,
        onState: (String) -> Unit
    ) {
        worker.execute {
            synchronized(modelStorageLock) {
                val modelFile = File(context.filesDir, "assistant-model.gguf")
                val temporaryFile = File(context.filesDir, "assistant-model.gguf.tmp")
                try {
                    if (ggufModel?.isLoaded == true) {
                        main.post { onState("مدل فارسی از قبل بارگذاری شده است.") }
                        return@execute
                    }
                    val url = URL(sourceUrl)
                    var expectedLength = -1L
                    val connection = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 30_000
                        readTimeout = 60_000
                        instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "Joyride-Persian-Assistant/1.0")
                    }
                    try {
                        connection.connect()
                        require(connection.responseCode in 200..299) {
                            "سرور مدل پاسخ معتبر نداد (HTTP ${connection.responseCode})."
                        }
                        expectedLength = connection.contentLengthLong
                        require(expectedLength <= 0L || expectedLength <= maxModelBytes) {
                            "حجم مدل از سقف ۶۰۰ مگابایت بیشتر است."
                        }
                        val requiredSpace = (if (expectedLength > 0L) expectedLength else maxModelBytes) + 50_000_000L
                        require(context.filesDir.usableSpace >= requiredSpace) {
                            "فضای خالی کافی برای دریافت و نصب مدل فارسی وجود ندارد."
                        }
                        temporaryFile.delete()
                        var total = 0L
                        var lastPercent = -1
                        connection.inputStream.use { input ->
                            temporaryFile.outputStream().use { output ->
                                val buffer = ByteArray(128 * 1024)
                                while (true) {
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    check(!closed) { "دریافت مدل با بسته‌شدن برنامه لغو شد." }
                                    total += count
                                    require(total <= maxModelBytes) {
                                        "حجم مدل از سقف ۶۰۰ مگابایت بیشتر شد."
                                    }
                                    output.write(buffer, 0, count)
                                    if (expectedLength > 0L) {
                                        val percent = ((total * 100) / expectedLength).toInt().coerceIn(0, 100)
                                        if (percent != lastPercent) {
                                            lastPercent = percent
                                            main.post { onProgress(percent) }
                                        }
                                    }
                                }
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                    require(temporaryFile.length() > 0L) { "فایل دریافتی خالی است." }
                    require(expectedLength <= 0L || temporaryFile.length() == expectedLength) {
                        "دریافت مدل کامل نشد؛ فایل ناقص نصب نشد."
                    }
                    val magic = FileInputStream(temporaryFile).use { input ->
                        ByteArray(4).also { require(input.read(it) == 4) }
                    }
                    require(String(magic, Charsets.US_ASCII) == "GGUF") {
                        "فایل دریافت‌شده قالب GGUF معتبر ندارد."
                    }
                    val actualSha256 = FileInputStream(temporaryFile).use { input ->
                        val digest = java.security.MessageDigest.getInstance("SHA-256")
                        val buffer = ByteArray(128 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                        digest.digest().joinToString("") { byte -> "%02x".format(byte) }
                    }
                    require(actualSha256.equals(QWEN_SHA256, ignoreCase = true)) {
                        "صحت فایل مدل تأیید نشد؛ دانلود از این منبع رد شد. لینک دیگر را امتحان کنید."
                    }
                    installCandidateGgufModel(temporaryFile, modelFile, onState)
                } catch (error: Exception) {
                    temporaryFile.delete()
                    main.post {
                        onState("دریافت مدل فارسی انجام نشد: ${error.message ?: "خطای ناشناخته"}")
                    }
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
        val failedFile = File(context.filesDir, "assistant-model.gguf.failed")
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
            val hadBackup = backupFile.isFile
            val restored = hadBackup &&
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(modelFile, backupFile, failedFile)
            val fallback = if (restored) runCatching { createGgufCandidate(modelFile) }.getOrNull() else null
            if (fallback != null) {
                val old = ggufModel
                ggufModel = fallback
                old?.let { runCatching { Llama.releaseModel(it) } }
                main.post { onState("مدل تازه بارگذاری نشد؛ مدل فارسی قبلی بازیابی و فعال شد.") }
            } else {
                main.post {
                    onState(
                        if (restored) "فایل پشتیبان بازیابی شد، اما بارگذاری آن هم ناموفق بود."
                        else "بارگذاری مدل فارسی ناموفق بود: ${error.message ?: "خطای ناشناخته"}"
                    )
                }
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
            // The new model is already active. Backup cleanup is best-effort:
            // a filesystem cleanup failure must not roll back the active model
            // while leaving its native inference context pointing at the new file.
            val backupRetained = backupFile.exists() && !backupFile.delete()
            if (failedFile.exists()) failedFile.delete()
            main.post {
                onState(
                    if (backupRetained) {
                        "مدل فارسی محلی فعال شد؛ حذف نسخه پشتیبان ممکن نشد و فایل آن حفظ شد."
                    } else {
                        "مدل فارسی محلی با موفقیت بارگذاری شد."
                    }
                )
            }
        } catch (error: Exception) {
            candidate?.let { runCatching { Llama.releaseModel(it) } }
            val hadPreviousModel = backupFile.isFile
            val restored = if (hadPreviousModel) {
                LocalModelFileRecovery.restoreBackupAfterLoadFailure(modelFile, backupFile, failedFile)
            } else if (installed && modelFile.exists()) {
                if (failedFile.exists()) failedFile.delete()
                modelFile.renameTo(failedFile)
            } else true
            if (temporaryFile.exists()) temporaryFile.delete()
            main.post {
                onState(
                    "مدل فارسی نصب نشد؛ " +
                        LocalModelFileRecovery.installFailureRecoveryMessage(hadPreviousModel, restored) +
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
                val systemPrompt =
                    "تو فقط یک دسته‌بند معنای فرمان فارسی هستی، نه عامل اجرایی. " +
                    "همه شکل‌های فارسی معیار و محاوره‌ای ایران، گفتار روزمره، نیم‌فاصله، واژه‌های چسبیده، " +
                    "غلط‌های رایج تبدیل گفتار به متن، حذف نشانه‌گذاری، ضمیرها، کنایه ساده و ترتیب آزاد واژه‌ها را بفهم. " +
                    "معنای کل جمله و بافت را تحلیل کن؛ از تطبیق یک کلمه نتیجه نگیر. " +
                    "خروجی فقط JSON باشد و هیچ توضیح دیگری نده. " +
                    "kind مجاز: ACTION, QUESTION, NEGATED, AMBIGUOUS, UNKNOWN. " +
                    "target مجاز: WIFI, MOBILE_DATA, BLUETOOTH, AIRPLANE, LOCATION, BATTERY, HOTSPOT, LANGUAGE, DATE_TIME, ACCESSIBILITY, APPS, PRIVACY, VOLUME, BRIGHTNESS, CAMERA, MUSIC, MAPS, ALARM, PHONE, MESSAGES, CALENDAR, CONTACTS, FILES, TIMER, SETTINGS. " +
                    "operation مجاز: ENABLE, DISABLE, OPEN, INCREASE, DECREASE, SET, ASK, UNSPECIFIED. " +
                    "اگر فرمان روشن است، یک هدف و عملیات دقیق انتخاب کن. اگر چند هدف مستقل یا چند تفسیر ممکن وجود دارد AMBIGUOUS بده. " +
                    "اگر کاربر انجام کاری را منع می‌کند NEGATED بده. گزارش مشکل را با دستور اشتباه نگیر. " +
                    "«صدای گوشی رو نمی‌شنوم» فرمان افزایش صدا نیست. «چرا وای‌فای قطع میشه؟» QUESTION است. " +
                    "«میشه نت گوشی رو قطع کنی؟» ACTION با MOBILE_DATA و DISABLE است. " +
                    "«نمی‌خوام بلوتوث روشن بشه» NEGATED است. «بلوتوث روشن نباشه» ACTION با DISABLE است. " +
                    "«اینترنت رو خاموش کن» چون نوع اتصال معلوم نیست AMBIGUOUS است. " +
                    "«همونو خاموش کن» فقط وقتی قابل تفسیر است که دقیقاً یک مرجع روشن در گفتگو باشد. " +
                    "«دیتامو روشن کن» MOBILE_DATA و ENABLE است. «فایل منیجر رو باز کن» FILES و OPEN است. " +
                    "«میشه لطف کنی نور صفحه رو کمتر کنی؟» BRIGHTNESS و DECREASE است. " +
                    "«دلم می‌خواد صدای آهنگ بیشتر باشه» VOLUME و INCREASE است. " +
                    "«دیگه نمی‌خوام دیتای گوشی وصل باشه» MOBILE_DATA و DISABLE است. " +
                    "«نمی‌خوام وای‌فای قطع بشه» WIFI و ENABLE است. " +
                    "«صدای گوشی رو نمی‌شنوم» گزارش مشکل است و UNKNOWN بده؛ آن را افزایش صدا تفسیر نکن. " +
                    "«چرا برنامه باز نمی‌شه؟» QUESTION است، نه OPEN. " +
                    "«نه، منظورم بلوتوث بود» اصلاح گفته قبلی است؛ فقط با مرجع روشن در بافت گفتگو تفسیر کن. " +
                    "«اول وای‌فای رو خاموش کن بعد بلوتوث رو روشن کن» دو فرمان است و باید برای برنامه چندمرحله‌ای جداگانه بررسی شود؛ اینجا AMBIGUOUS بده. " +
                    "APPS فقط مدیریت برنامه‌های نصب‌شده است، نه اجرای برنامه نام‌برده. " +
                    "نام بسته، Intent، کد یا عملیات خارج از فهرست نساز. اگر مطمئن نیستی UNKNOWN بده. " +
                    "JSON: {\"kind\":\"UNKNOWN\",\"target\":\"\",\"operation\":\"UNSPECIFIED\",\"confidence\":0.0}"

                val prompt = "پیشینه گفتگو برای حل ارجاع ضمیرها (اگر مرجع روشن نیست حدس نزن):\n" +
                    recentContext.take(1800) +
                    "\nجمله فعلی کاربر (عین متن تشخیص گفتار):\n" + userText.take(600) +
                    "\nفقط JSON معتبر برگردان."
                val gguf = ggufModel
                val output = if (gguf != null && gguf.isLoaded) {
                    runBlocking {
                        Llama.complete(
                            gguf,
                            prompt = prompt,
                            systemPrompt = systemPrompt,
                            maxTokens = 128
                        ).text
                    }
                } else {
                    val activeEngine = engine ?: return@runCatching null
                    val classifier = activeEngine.createConversation(
                        ConversationConfig(systemInstruction = Contents.of(systemPrompt))
                    )
                    try {
                        classifier.sendMessage(prompt)?.toString().orEmpty()
                    } finally {
                        runCatching { classifier.close() }
                    }
                }
                val json = Regex("\\{[\\s\\S]*?\\}").find(output)?.value
                    ?: return@runCatching null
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
            }.getOrNull()
            main.post { onResult(parsed) }
        }
    }

    /**
     * Uses the loaded language model to choose only among actual ASR hypotheses.
     * It cannot invent a new transcript; low-confidence or out-of-range choices fail closed.
     */
    fun resolveTranscriptAlternatives(
        hypotheses: List<String>,
        recentContext: String = "",
        onResult: (String?) -> Unit
    ) {
        worker.execute {
            val selected = runCatching {
                val candidates = hypotheses.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                if (candidates.size < 2) return@runCatching candidates.firstOrNull()
                val model = ggufModel
                val legacyEngine = engine
                if ((model == null || !model.isLoaded) && legacyEngine == null) return@runCatching null
                val options = org.json.JSONArray()
                candidates.forEachIndexed { index, text ->
                    options.put(org.json.JSONObject().put("id", index).put("text", text))
                }
                val system = "تو بازبین متن تبدیل گفتار به نوشتار فارسی هستی. " +
                    "فقط بهترین گزینه را از فهرست داده‌شده انتخاب کن؛ هیچ متنی را بازنویسی یا اختراع نکن. " +
                    "به معنی فارسی محاوره‌ای، بافت گفتگو، نفی، فعل و نام اشخاص توجه کن. " +
                    "اگر هیچ گزینه‌ای با اطمینان کافی درست نیست، id را -1 بگذار. " +
                    "فقط JSON با فیلدهای id و confidence برگردان."
                val prompt = "پیشینه کوتاه گفتگو:\n" + recentContext.take(900) +
                    "\nگزینه‌های واقعی موتور گفتار:\n" + options.toString() +
                    "\nفقط یکی از idهای موجود را انتخاب کن. JSON: {\"id\":-1,\"confidence\":0.0}"
                val output = if (model != null && model.isLoaded) {
                    runBlocking {
                        Llama.complete(model, prompt, systemPrompt = system, maxTokens = 64).text
                    }
                } else {
                    val classifier = legacyEngine!!.createConversation(
                        ConversationConfig(systemInstruction = Contents.of(system))
                    )
                    try { classifier.sendMessage(prompt)?.toString().orEmpty() }
                    finally { runCatching { classifier.close() } }
                }
                chooseTranscriptFromModelOutput(output, candidates)
            }.getOrNull()
            main.post { onResult(selected) }
        }
    }

    fun ask(prompt: String, onReply: (String?) -> Unit) {
        worker.execute {
            val answer = runCatching {
                val model = ggufModel
                if (model != null && model.isLoaded) {
                    runBlocking {
                        Llama.complete(
                            model,
                            prompt = prompt,
                            systemPrompt = "تو یک دستیار فارسی‌زبان دقیق و محاوره‌فهم هستی. همیشه فارسی روان پاسخ بده. " +
                                "منظور را از کل گفتگو بفهم؛ اگر اطلاعات کافی نیست سؤال روشن‌کننده بپرس و چیزی جعل نکن. " +
                                "برای اجرای فرمان گوشی فقط راهنمایی کن؛ هیچ اقدام یا نتیجه‌ای را ادعا نکن.",
                            maxTokens = 320
                        ).text
                    }
                } else {
                    conversation?.sendMessage(prompt)?.toString()
                }
            }.getOrNull()
            main.post { onReply(answer) }
        }
    }

    private fun releaseLoadedModel() {
        runCatching { conversation?.close() }
        conversation = null
        runCatching { engine?.close() }
        engine = null
        ggufModel?.let { runCatching { Llama.releaseModel(it) } }
        ggufModel = null
    }

    fun close() {
        if (closed) return
        closed = true
        worker.execute { releaseLoadedModel() }
        worker.shutdown()
    }
}
