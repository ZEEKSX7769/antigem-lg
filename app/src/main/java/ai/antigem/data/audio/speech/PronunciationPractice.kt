package ai.antigem.data.audio.speech

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One word or phrase saved from a pronunciation card for later practice. */
@Serializable
internal data class PronunciationCardEntry(
    val word: String,
    val respelling: String = "",
    val language: String = "",
    val addedAt: Long = 0L
)

/** Pronunciation flashcards on this phone only: small, offline, no account and no sync. */
internal object PronunciationCards {
    private const val PREFS = "pronunciation_cards"
    private const val KEY = "cards"
    private val json = Json { ignoreUnknownKeys = true }

    fun cards(context: Context): List<PronunciationCardEntry> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<PronunciationCardEntry>>(raw) }.getOrDefault(emptyList())
    }

    /** Saves the card once per word (ignoring case). Returns false when it was already saved. */
    fun add(context: Context, entry: PronunciationCardEntry): Boolean {
        val word = entry.word.trim()
        if (word.isEmpty()) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = cards(context)
        if (current.any { it.word.equals(word, ignoreCase = true) }) return false
        val next = current + entry.copy(word = word, addedAt = System.currentTimeMillis())
        prefs.edit().putString(KEY, json.encodeToString(next)).apply()
        return true
    }

    fun remove(context: Context, word: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val next = cards(context).filterNot { it.word.equals(word, ignoreCase = true) }
        prefs.edit().putString(KEY, json.encodeToString(next)).apply()
    }
}

/**
 * One-shot speech recognition for pronunciation practice. The device recognizer listens once, returns the best
 * transcript (or null when nothing matched), and is released immediately afterwards.
 */
internal class PronunciationPractice(private val context: Context) {
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private var recognizer: android.speech.SpeechRecognizer? = null
    private var destroyed = false

    fun start(
        language: String,
        onPartial: (String) -> Unit,
        onResult: (String?) -> Unit,
        onError: (String) -> Unit
    ) {
        main.post {
            if (destroyed) return@post
            release()
            val app = context.applicationContext
            if (!android.speech.SpeechRecognizer.isRecognitionAvailable(app)) {
                onError(ai.antigem.i18n.L.components.pronunciation.noRecognizer)
                return@post
            }
            val r = try {
                android.speech.SpeechRecognizer.createSpeechRecognizer(app)
            } catch (_: Throwable) {
                onError(ai.antigem.i18n.L.components.pronunciation.noRecognizer)
                return@post
            }
            recognizer = r
            r.setRecognitionListener(object : android.speech.RecognitionListener {
                override fun onReadyForSpeech(params: android.os.Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: android.os.Bundle?) {}

                override fun onPartialResults(partialResults: android.os.Bundle?) {
                    if (recognizer !== r) return
                    val text = partialResults
                        ?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onPartial(text)
                }

                override fun onResults(results: android.os.Bundle?) {
                    if (recognizer !== r) return
                    release()
                    val text = results
                        ?.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    onResult(text?.trim()?.takeIf { it.isNotEmpty() })
                }

                override fun onError(error: Int) {
                    if (recognizer !== r) return
                    release()
                    when (error) {
                        android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                        android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onResult(null)
                        android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            onError(ai.antigem.i18n.L.components.pronunciation.micDenied)
                        else -> onError(ai.antigem.i18n.L.components.pronunciation.noSpeech)
                    }
                }
            })
            val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(android.speech.RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(
                    android.speech.RecognizerIntent.EXTRA_LANGUAGE,
                    language.trim().ifEmpty { java.util.Locale.getDefault().toLanguageTag() }
                )
                putExtra(android.speech.RecognizerIntent.EXTRA_CALLING_PACKAGE, app.packageName)
                putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            try {
                r.startListening(intent)
            } catch (_: Throwable) {
                release()
                onError(ai.antigem.i18n.L.components.pronunciation.noRecognizer)
            }
        }
    }

    fun stop() {
        main.post { release() }
    }

    fun destroy() {
        destroyed = true
        main.post { release() }
    }

    private fun release() {
        val r = recognizer
        recognizer = null
        if (r != null) {
            runCatching { r.cancel() }
            runCatching { r.destroy() }
        }
    }
}

/** 0..1 similarity of what was heard to the target word. Punctuation, spacing, case and diacritics are ignored. */
internal fun pronunciationScore(target: String, heard: String): Float {
    fun normalize(value: String): String {
        val plain = java.text.Normalizer.normalize(value.lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
        return plain.replace(Regex("[^\\p{L}\\p{N}]+"), "")
    }
    val a = normalize(target)
    val b = normalize(heard)
    if (a.isEmpty() || b.isEmpty()) return 0f
    if (a == b) return 1f
    // Edit distance on letters: one wrong sound in a short word still gives useful partial credit.
    val row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var previous = row[0]
        row[0] = i
        for (j in 1..b.length) {
            val old = row[j]
            row[j] = minOf(row[j] + 1, row[j - 1] + 1, previous + if (a[i - 1] == b[j - 1]) 0 else 1)
            previous = old
        }
    }
    return (1f - row[b.length].toFloat() / maxOf(a.length, b.length)).coerceIn(0f, 1f)
}
