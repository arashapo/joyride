package inc.`fun`.joyride

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Small, fully local Persian ASR.
 *
 * The first run downloads the model once; subsequent recognition runs without
 * network access. Audio is captured as 16 kHz mono PCM and decoded locally.
 */
class OfflinePersianAsr(context: Context) {
    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val MAX_SECONDS = 30
        private const val MIN_MODEL_BYTES = 110_000_000L
        private const val MODEL_REPO =
            "https://huggingface.co/Reza2kn/Shenava-Rizeh-v1.0-sherpa-onnx/resolve/main/"
    }

    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var cancelled = false
    @Volatile private var sessionToken = 0
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var activeConnection: HttpURLConnection? = null
    @Volatile private var closed = false
    private var recognizer: OfflineRecognizer? = null

    @Synchronized
    fun start(
        onStatus: (String) -> Unit,
        onResult: (String?, String?) -> Unit
    ) {
        if (closed) return
        val token = ++sessionToken
        cancelled = false
        worker.execute {
            // A queued recognition request may outlive a stop/close call.
            // Do not begin a model download or touch native resources for it.
            if (isCancelled(token)) return@execute
            try {
                val files = ensureModel(onStatus, token)
                if (isCancelled(token)) return@execute
                val engine = recognizer ?: createRecognizer(files.first, files.second).also {
                    recognizer = it
                }
                if (isCancelled(token)) return@execute
                postStatus(onStatus, "میکروفون فعال شد؛ اکنون فارسی صحبت کنید.", token)
                val samples = recordUtterance(token)
                if (isCancelled(token)) return@execute
                if (samples.isEmpty()) {
                    postResult(onResult, null, "صدایی دریافت نشد؛ دوباره گوی را لمس کنید.", token)
                    return@execute
                }
                postStatus(onStatus, "در حال تبدیل گفتار فارسی به متن…", token)
                val stream = engine.createStream()
                try {
                    stream.acceptWaveform(samples, sampleRate = SAMPLE_RATE)
                    engine.decode(stream)
                    val text = engine.getResult(stream).text.trim()
                    if (text.isBlank()) postResult(onResult, null, "گفتار واضح تشخیص داده نشد؛ دوباره تلاش کنید.", token)
                    else postResult(onResult, text, null, token)
                } finally {
                    stream.release()
                }
            } catch (e: Exception) {
                if (!isCancelled(token)) {
                    postResult(onResult, null, "موتور فارسی آماده نشد: ${e.message ?: "خطای نامشخص"}", token)
                }
            } finally {
                releaseRecorder()
            }
        }
    }

    fun stop() {
        cancelled = true
        sessionToken++
        // Stop the blocking read; the worker owns final release in its finally block.
        audioRecord?.let { recorder -> synchronized(recorder) { runCatching { recorder.stop() } } }
        runCatching { activeConnection?.disconnect() }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        cancelled = true
        sessionToken++
        // Interrupt a blocking AudioRecord.read(); the worker releases the
        // recorder in its finally block and owns the native recognizer handle.
        audioRecord?.let { recorder -> synchronized(recorder) { runCatching { recorder.stop() } } }
        runCatching { activeConnection?.disconnect() }
        // Queue native cleanup behind the active recognition task. Releasing
        // Sherpa while decode() is running can race JNI and crash the process.
        runCatching {
            worker.execute {
                runCatching { recognizer?.release() }
                recognizer = null
            }
            worker.shutdown()
        }.onFailure {
            // The executor is already unavailable, so no worker can still own
            // an active recognition task.
            worker.shutdownNow()
            runCatching { recognizer?.release() }
            recognizer = null
        }
    }

    private fun ensureModel(onStatus: (String) -> Unit, token: Int): Pair<File, File> {
        val dir = File(appContext.filesDir, "persian_asr_rizeh_pizeh").apply { mkdirs() }
        val model = File(dir, "model.onnx")
        val tokens = File(dir, "tokens.txt")
        if (model.length() < MIN_MODEL_BYTES) {
            postStatus(onStatus, "دریافت یک‌بارهٔ مدل فارسی (حدود ۱۱۷ مگابایت)…", token)
            download("${MODEL_REPO}model.onnx", model, token)
        }
        if (tokens.length() < 1_000L) {
            postStatus(onStatus, "دریافت واژگان مدل فارسی…", token)
            download("${MODEL_REPO}tokens.txt", tokens, token)
        }
        check(model.length() >= MIN_MODEL_BYTES && tokens.length() >= 1_000L) {
            "فایل‌های مدل فارسی ناقص هستند"
        }
        return model to tokens
    }

    private fun download(address: String, target: File, token: Int) {
        if (isCancelled(token)) throw InterruptedException("دانلود لغو شد")
        val temporary = File(target.parentFile, target.name + ".part")
        temporary.delete()
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Joyride-PersianAssistant/1.0")
        }
        activeConnection = connection
        try {
            if (isCancelled(token)) throw InterruptedException("دانلود لغو شد")
            connection.connect()
            check(connection.responseCode in 200..299) {
                "دریافت مدل ناموفق بود (HTTP ${connection.responseCode})"
            }
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled(token)) throw InterruptedException("دانلود لغو شد")
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                }
            }
            check(temporary.length() > 0L) { "فایل مدل خالی است" }
            if (target.exists()) target.delete()
            check(temporary.renameTo(target)) { "ذخیرهٔ فایل مدل ممکن نشد" }
        } finally {
            if (activeConnection === connection) activeConnection = null
            connection.disconnect()
            temporary.delete()
        }
    }

    private fun createRecognizer(model: File, tokens: File): OfflineRecognizer {
        val modelConfig = OfflineModelConfig(
            nemo = OfflineNemoEncDecCtcModelConfig(model = model.absolutePath),
            tokens = tokens.absolutePath,
            numThreads = 2,
            provider = "cpu"
        )
        return OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
                modelConfig = modelConfig
            )
        )
    }

    private fun recordUtterance(token: Int): FloatArray {
        val minimum = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        check(minimum > 0) { "راه‌اندازی میکروفون ممکن نشد" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minimum * 2, 8_192)
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("میکروفون در دسترس نیست")
        }
        audioRecord = recorder
        val capacity = SAMPLE_RATE * MAX_SECONDS
        val output = FloatArray(capacity)
        val buffer = ShortArray(1_024)
        var count = 0
        var speechStarted = false
        var silenceSamples = 0
        val silenceLimit = SAMPLE_RATE * 11 / 10
        val startLimit = SAMPLE_RATE * 6
        try {
            synchronized(recorder) {
                if (isCancelled(token)) return FloatArray(0)
                recorder.startRecording()
            }
            while (!isCancelled(token) && count < capacity) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read < 0) throw IllegalStateException("خواندن صدای میکروفون ناموفق بود: $read")
                if (read == 0) continue
                // AudioRecord may return a full buffer when fewer samples remain
                // before the utterance cap. Never write past the fixed output array.
                val accepted = minOf(read, capacity - count)
                var energy = 0.0
                for (i in 0 until accepted) {
                    val value = buffer[i].toInt()
                    energy += value.toDouble() * value.toDouble()
                }
                val rms = sqrt(energy / accepted).toInt()
                if (rms >= 300) {
                    speechStarted = true
                    silenceSamples = 0
                } else if (speechStarted) {
                    silenceSamples += accepted
                }
                for (i in 0 until accepted) output[count + i] = buffer[i] / 32768.0f
                count += accepted
                if (speechStarted && silenceSamples >= silenceLimit) break
                if (!speechStarted && count >= startLimit) break
            }
        } finally {
            synchronized(recorder) {
                if (audioRecord === recorder) audioRecord = null
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
        return if (speechStarted && count > SAMPLE_RATE / 3) output.copyOf(count) else FloatArray(0)
    }

    private fun releaseRecorder() {
        val active = audioRecord ?: return
        synchronized(active) {
            if (audioRecord === active) audioRecord = null
            runCatching { active.stop() }
            runCatching { active.release() }
        }
    }

    private fun isCancelled(token: Int): Boolean =
        closed || cancelled || token != sessionToken

    private fun postStatus(callback: (String) -> Unit, message: String, token: Int) {
        main.post { if (!isCancelled(token)) callback(message) }
    }

    private fun postResult(callback: (String?, String?) -> Unit, text: String?, error: String?, token: Int) {
        main.post { if (!isCancelled(token)) callback(text, error) }
    }
}
