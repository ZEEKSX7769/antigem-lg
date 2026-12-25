package ai.antigem.ui.components

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * A ```pronunciation block in a reply. The body is either one JSON object
 * `{"word":"wild-life","respelling":"WYLD LYFE","language":"en-US"}` or plain lines:
 *
 *     wild-life | WYLD LYFE | en-US
 *
 * (the respelling and language are optional). A malformed or empty block stays a plain code block.
 */
internal object PronunciationBlock {
    const val LANG = "pronunciation"

    data class Parsed(val word: String, val respelling: String, val language: String)

    fun parse(body: String): Parsed? {
        val text = body.trim()
        if (text.isEmpty()) return null
        if (text.startsWith("{")) {
            val obj = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            if (obj != null) {
                fun field(vararg names: String): String {
                    for (name in names) {
                        val value = (obj[name] as? JsonPrimitive)?.contentOrNull?.trim()
                        if (!value.isNullOrEmpty()) return value
                    }
                    return ""
                }
                val word = field("word", "text", "phrase", "term")
                if (word.isEmpty()) return null
                return Parsed(
                    word = word,
                    respelling = field("respelling", "phonetic", "ipa", "pronunciation"),
                    language = field("language", "lang", "locale")
                )
            }
        }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val first = lines[0]
        if ('|' in first) {
            val parts = first.split('|').map { it.trim() }
            val word = parts.getOrNull(0).orEmpty()
            if (word.isEmpty()) return null
            return Parsed(
                word = word,
                respelling = parts.getOrNull(1).orEmpty(),
                language = parts.getOrNull(2).orEmpty()
            )
        }
        return Parsed(
            word = first,
            respelling = lines.getOrNull(1).orEmpty(),
            language = lines.getOrNull(2).orEmpty()
        )
    }
}
