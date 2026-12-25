package ai.antigem.data.audio.speech

import ai.antigem.i18n.L
import android.content.Context
import android.util.Log
import com.github.csukuangfj.piper.phonemize.PiperPhonemizeResult
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tukaani.xz.XZInputStream

/**
 * Small built-in neural voices: Piper VITS (int8) models run by sherpa-onnx on the phone's CPU, with
 * piper-phonemize (espeak-ng) turning text into phoneme IDs. Nothing leaves the phone and no key is used.
 *
 * The native libraries and two compact models (Arabic Kareem, English Amy) travel in the APK. On first use for a
 * voice, its model is unpacked from assets into app-private storage; the APK keeps it xz-compressed.
 */
internal object LocalTts {
    private const val TAG = "LocalTts"
    private const val REVISION = "1"

    internal data class Model(val id: String, val dir: String, val file: String, val espeakVoice: String)

    val models: List<Model> = listOf(
        Model("ar_JO-kareem-low-int8", "ar_JO-kareem-low-int8", "ar_JO-kareem-low.onnx", "ar"),
        Model("en_US-amy-low-int8", "en_US-amy-low-int8", "en_US-amy-low.onnx", "en-us")
    )

    private var appContext: Context? = null
    private var piperReady = false
    private val mutex = Mutex()
    private val engines = HashMap<String, OfflineTts>()
    private val arabic = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")

    /** Cheap; native libraries load only on the first synthesis. */
    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    /** Voice ids for the voice picker. A blank profile voice means automatic (Arabic text → Arabic voice). */
    fun voices(): List<SpeechVoice> = listOf(
        SpeechVoice(models[0].id, L.speech.localArabicVoice, "ar"),
        SpeechVoice(models[1].id, L.speech.localEnglishVoice, "en")
    )

    fun modelFor(profile: VoiceProfile, text: String): Model {
        models.firstOrNull { it.id == profile.voice.trim() }?.let { return it }
        return if (arabic.containsMatchIn(text)) models[0] else models[1]
    }

    suspend fun synthesize(profile: VoiceProfile, text: String, rate: Float): ByteArray {
        val context = appContext ?: throw SpeechFailure(SpeechProblem.LOCAL)
        val model = modelFor(profile, text)
        return withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    preparePiper(context)
                    val dir = prepareModel(context, model)
                    val engine = engines.getOrPut(model.id) { createEngine(dir, model) }
                    val phonemes = phonemize(text, model.espeakVoice)
                    val config = GenerationConfig(sid = 0, speed = rate.coerceIn(0.3f, 2.5f))
                    config.phonemeCodepoints = phonemes
                    val audio = engine.generateWithConfigAndCallback(text = "", config = config) { 1 }
                    val samples = audio.samples
                    val sampleRate = audio.sampleRate
                    if (samples.isEmpty() || sampleRate <= 0) throw SpeechFailure(SpeechProblem.LOCAL)
                    wav(samples, sampleRate)
                } catch (e: SpeechFailure) {
                    throw e
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.w(TAG, "On-device speech failed: ${e.javaClass.simpleName}: ${e.message}")
                    throw SpeechFailure(SpeechProblem.LOCAL)
                }
            }
        }
    }

    private fun preparePiper(context: Context) {
        if (piperReady) return
        // Extracts assets/espeak-ng-data into filesDir (piper-phonemize does this once itself).
        piperPhonemizeInitialize(context)
        piperReady = true
    }

    private fun prepareModel(context: Context, model: Model): File {
        val dir = File(File(context.filesDir, "tts-local"), model.dir)
        val marker = File(dir, ".ready")
        val onnx = File(dir, model.file)
        val tokens = File(dir, "tokens.txt")
        val current = runCatching { marker.readText() }.getOrNull()
        if (current == REVISION && onnx.isFile && onnx.length() > 0L && tokens.isFile && tokens.length() > 0L) return dir
        if (!dir.isDirectory && !dir.mkdirs()) throw SpeechFailure(SpeechProblem.LOCAL)
        copyAsset(context, "tts/${model.dir}/model.onnx.xz", onnx, xz = true)
        copyAsset(context, "tts/${model.dir}/tokens.txt", tokens, xz = false)
        marker.writeText(REVISION)
        return dir
    }

    private fun copyAsset(context: Context, asset: String, target: File, xz: Boolean) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        try {
            context.assets.open(asset).use { raw ->
                val input = if (xz) XZInputStream(raw) else raw
                input.use { src -> tmp.outputStream().use { out -> src.copyTo(out) } }
            }
            if (tmp.length() <= 0L) throw SpeechFailure(SpeechProblem.LOCAL)
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun createEngine(dir: File, model: Model): OfflineTts {
        val config = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = File(dir, model.file).absolutePath,
                    lexicon = "",
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = ""
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu"
            )
        )
        return OfflineTts(config = config)
    }

    private fun phonemize(text: String, voice: String): Array<IntArray> {
        val result: PiperPhonemizeResult = piperPhonemizeText(text, voice) ?: throw SpeechFailure(SpeechProblem.LOCAL)
        try {
            if (result.numSentences <= 0) throw SpeechFailure(SpeechProblem.LOCAL)
            return Array(result.numSentences) { i -> result.getPhonemes(i) }
        } finally {
            result.close()
        }
    }

    /** 16-bit mono PCM WAV, which MediaPlayer plays from a MemoryAudio source. */
    internal fun wav(samples: FloatArray, sampleRate: Int): ByteArray {
        val pcm = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val v = (samples[i].coerceIn(-1f, 1f) * 32767f).toInt()
            pcm[i * 2] = (v and 0xFF).toByte()
            pcm[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        val out = ByteArrayOutputStream(44 + pcm.size)
        fun ascii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun le16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }
        fun le32(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }
        ascii("RIFF"); le32(36 + pcm.size); ascii("WAVE")
        ascii("fmt "); le32(16); le16(1); le16(1); le32(sampleRate); le32(sampleRate * 2); le16(2); le16(16)
        ascii("data"); le32(pcm.size); out.write(pcm)
        return out.toByteArray()
    }
}
