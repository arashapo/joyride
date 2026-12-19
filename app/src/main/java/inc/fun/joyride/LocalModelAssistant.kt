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
                context.contentResolver.openInputStream(uri).use { input ->
                    requireNotNull(input) { "خواندن فایل مدل ممکن نشد." }
                    modelFile.outputStream().use { output -> input.copyTo(output) }
                }
                require(modelFile.length() > 0L) { "فایل مدل خالی است." }
                initializeModel(modelFile, onState)
            } catch (error: Exception) {
                releaseLoadedModel()
                main.post { onState("بارگذاری مدل انجام نشد: ${error.message ?: "خطای ناشناخته"}") }
            }
        }
    }

    private fun initializeModel(modelFile: File, onState: (String) -> Unit) {
        try {
            releaseLoadedModel()
            val candidate = Engine(
                EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = Backend.CPU(),
                    cacheDir = context.cacheDir.absolutePath
                )
            )
            candidate.initialize()
            engine = candidate
            conversation = candidate.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(
                        "تو یک دستیار فارسی‌زبان و محلی هستی. پاسخ‌ها را روشن و کوتاه بده. " +
                            "تو اجازه اجرای مستقیم فرمان‌های گوشی را نداری؛ فقط راهنمایی متنی ارائه کن. " +
                            "اگر مطمئن نیستی، صادقانه بگو."
                    )
                )
            )
            main.post { onState("مدل هوش مصنوعی آفلاین آماده است.") }
        } catch (error: Exception) {
            releaseLoadedModel()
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
