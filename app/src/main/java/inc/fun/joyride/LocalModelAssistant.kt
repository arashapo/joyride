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
    private val maxModelBytes = 1_200_000_000L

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
                                    "حجم مدل بیش از حد مجاز (حداکثر ۱٫۲ گیگابایت) است."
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
                        "تو یک دستیار فارسی‌زبان و محلی هستی. پاسخ‌ها را روشن و کوتاه بده. " +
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
