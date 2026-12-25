package ai.antigem.ui.components

import ai.antigem.domain.chat.JsonTrajectoryParser
import ai.antigem.domain.model.ToolCall
import ai.antigem.i18n.L
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.regex.Pattern

enum class TableAlignment { LEFT, CENTER, RIGHT }

enum class AlertType { NOTE, TIP, IMPORTANT, WARNING, CAUTION }

@Immutable
sealed class MarkdownBlock {
    @Immutable
    data class Paragraph(val text: String, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    data class Alert(val type: AlertType, val title: String? = null, val text: String, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    data class AgentThought(val thought: String, val durationMs: Long? = null, val isStreaming: Boolean = false) : MarkdownBlock()
    @Immutable
    data class AgentTool(val toolCall: ToolCall) : MarkdownBlock()
    @Immutable
    data class AgentError(
        val title: String = L.components.markdown.error,
        val userMessage: String = "",
        val shortError: String = "",
        val fullError: String = "",
        val errorCode: Int? = null,
        val errorId: String = "",
        val rawJson: String = "",
        /** A fix the card offers as a button ("opencode_providers": reconnect in Settings → OpenCode → Providers). */
        val action: String? = null
    ) : MarkdownBlock()
    @Immutable
    data class Header(val level: Int, val text: String) : MarkdownBlock()
    @Immutable
    data class Bullet(val indent: Int, val text: String) : MarkdownBlock()
    @Immutable
    data class Numbered(val number: String, val text: String, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    data class Task(val isChecked: Boolean, val text: String, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    data class Blockquote(val text: String, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    data class Code(val language: String, val code: String, val indent: Int = 0, val complete: Boolean = true) : MarkdownBlock()
    @Immutable
    data class Math(val latex: String, val isDisplay: Boolean = true, val indent: Int = 0, val complete: Boolean = true) : MarkdownBlock()
    @Immutable
    data class Mermaid(val code: String, val complete: Boolean = true) : MarkdownBlock()
    /** smiles / functionplot / jsxgraph / matter / tikz: drawn from the STEM bundle on Android or shown as source on desktop. */
    @Immutable
    data class Stem(val kind: StemKind, val code: String, val complete: Boolean = true) : MarkdownBlock()
    /**
     * An ```html_app block. [entry]: its file name (```html_app:index.html) when it is a site of several files, which
     * are then in [files] (path → text, the entry first). [sitePath]: the block only names an .html file on disk.
     * [complete]: its closing fence (and every file's) arrived; until then the card waits instead of reloading per token.
     */
    @Immutable
    data class InteractiveUi(
        val htmlCode: String,
        val title: String = L.components.markdown.interactiveApp,
        val entry: String = "",
        val files: Map<String, String> = emptyMap(),
        val sitePath: String = "",
        val complete: Boolean = true
    ) : MarkdownBlock()
    /** An ```antigem-memory block (Agent memory): shown as a chip; [complete] once its closing fence arrived. */
    @Immutable
    data class MemoryChip(val body: String, val complete: Boolean) : MarkdownBlock()
    /**
     * A ```pronunciation block: an interactive pronunciation card (play, speed, copy, voice practice and
     * flashcards). [language] is an optional tag such as en or ar-SA; [complete] once its closing fence arrived.
     */
    @Immutable
    data class Pronunciation(
        val word: String,
        val respelling: String = "",
        val language: String = "",
        val complete: Boolean = true
    ) : MarkdownBlock()
    @Immutable
    data class Image(val alt: String, val url: String) : MarkdownBlock()
    @Immutable
    data class Video(val alt: String, val url: String) : MarkdownBlock()
    @Immutable
    data class YouTubeVideo(
        val videoId: String,
        val originalUrl: String,
        val title: String? = null,
        val customThumbnailUrl: String? = null
    ) : MarkdownBlock()
    @Immutable
    data class Details(val summary: String, val body: String, val defaultOpen: Boolean = false, val complete: Boolean = true) : MarkdownBlock()
    @Immutable
    data class Table(val headers: List<String>, val rows: List<List<String>>, val alignments: List<TableAlignment>, val indent: Int = 0) : MarkdownBlock()
    @Immutable
    object HorizontalRule : MarkdownBlock()
}

/**
 * Plain text blocks, whose text may join the selection container around a reply. Every other block (tool cards, media,
 * diagrams, web views) keeps its own gestures and is drawn outside it: a dialog such a block opens would otherwise join
 * the container in the main window, and a double-tap on the dialog's text crashed ("layouts are not part of the same
 * hierarchy"). Code and details blocks have selection containers of their own.
 */
val MarkdownBlock.isSelectableText: Boolean
    get() = when (this) {
        is MarkdownBlock.Paragraph, is MarkdownBlock.Header, is MarkdownBlock.Bullet,
        is MarkdownBlock.Numbered, is MarkdownBlock.Task, is MarkdownBlock.Blockquote,
        is MarkdownBlock.Alert, is MarkdownBlock.Table -> true
        else -> false
    }

/** Blocks whose text flows together in the chat's text selection (tool cards are islands of their own, see feedselect). */
val MarkdownBlock.isFeedText: Boolean
    get() = isSelectableText || this is MarkdownBlock.Code || this is MarkdownBlock.Details

/**
 * A text block's text as the chat shows it (for copying a selection over a block that was never on screen); [format]
 * turns Markdown inline text into the shown text. Null for blocks that take no part in the selection.
 */
fun MarkdownBlock.feedPlainText(format: (String) -> String): String? = when (this) {
    is MarkdownBlock.Paragraph -> format(if (indent > 0) text.trimStart() else text)
    is MarkdownBlock.Header -> format(text)
    is MarkdownBlock.Blockquote -> format(text)
    is MarkdownBlock.Task -> format(text)
    is MarkdownBlock.Bullet -> (if (indent == 0) "• " else "◦ ") + format(text)
    is MarkdownBlock.Numbered -> "$number " + format(text)
    is MarkdownBlock.Alert -> {
        val shownTitle = title ?: when (type) {
            AlertType.NOTE -> L.components.markdown.note
            AlertType.TIP -> L.components.markdown.tip
            AlertType.IMPORTANT -> L.components.markdown.important
            AlertType.WARNING -> L.components.markdown.warning
            AlertType.CAUTION -> L.components.markdown.caution
        }
        if (text.isBlank()) shownTitle else shownTitle + "\n" + format(text)
    }
    is MarkdownBlock.Code -> code
    is MarkdownBlock.Table -> buildString {
        append(headers.joinToString("\t") { format(it) })
        rows.forEach { row -> append('\n').append(row.joinToString("\t") { format(it) }) }
    }
    is MarkdownBlock.Details -> format(summary) + "\n" + body
    else -> null
}

/** The code language for a multi-file app's Code tab. */
internal fun siteLanguage(name: String): String = when (val ext = name.substringAfterLast('.', "").lowercase()) {
    "htm" -> "html"
    "js", "mjs", "cjs" -> "javascript"
    "svg" -> "xml"
    "md" -> "markdown"
    else -> ext
}

// An error can carry a whole log or page (megabytes); shown in full, its Text grows taller than the layout limit.
// The card shows the start of it; Copy still copies everything.
internal const val ERROR_TEXT_MAX_CHARS = 4_000
internal const val ERROR_DETAILS_MAX_CHARS = 20_000

internal fun capErrorText(text: String, max: Int): String {
    if (text.length <= max) return text
    // never split an emoji (surrogate pair) in two
    val cut = if (Character.isHighSurrogate(text[max - 1])) max - 1 else max
    return text.substring(0, cut).trimEnd() + "\n" + L.components.markdown.moreCharsHidden(text.length - cut)
}

private val YOUTUBE_EXTRACT_REGEX = Regex(
    """(?:https?://)?(?:www\.|m\.)?(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|v/|shorts/)|youtu\.be/|img\.youtube\.com/vi/)([a-zA-Z0-9_-]{11})""",
    RegexOption.IGNORE_CASE
)

fun extractYouTubeVideoId(url: String): String? {
    val match = YOUTUBE_EXTRACT_REGEX.find(url)
    return match?.groupValues?.getOrNull(1)
}

fun parseHexOrRgbColor(str: String): Color? {
    val clean = str.trim()
    if (clean.matches(Regex("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) {
        return try {
            val hex = clean.removePrefix("#")
            val argb = when (hex.length) {
                3 -> {
                    val r = hex[0]; val g = hex[1]; val b = hex[2]
                    "FF$r$r$g$g$b$b".toLong(16)
                }
                6 -> "FF$hex".toLong(16)
                8 -> hex.toLong(16)
                else -> return null
            }
            Color(argb)
        } catch (_: Exception) { null }
    }
    if (clean.matches(Regex("^(?:Color\\()?0x([0-9a-fA-F]{6,8})\\)?$"))) {
        return try {
            val hex = clean.replace(Regex("^(?:Color\\()?0x"), "").removeSuffix(")")
            val argb = if (hex.length == 6) "FF$hex".toLong(16) else hex.toLong(16)
            Color(argb)
        } catch (_: Exception) { null }
    }
    val rgbMatch = Regex("^rgba?\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)(?:\\s*,\\s*([\\d.]+))?\\s*\\)$", RegexOption.IGNORE_CASE).find(clean)
    if (rgbMatch != null) {
        return try {
            val r = rgbMatch.groupValues[1].toInt().coerceIn(0, 255)
            val g = rgbMatch.groupValues[2].toInt().coerceIn(0, 255)
            val b = rgbMatch.groupValues[3].toInt().coerceIn(0, 255)
            val a = (rgbMatch.groupValues.getOrNull(4)?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f)
            Color(r / 255f, g / 255f, b / 255f, a)
        } catch (_: Exception) { null }
    }
    return null
}

/**
 * Intelligent LaTeX syntax highlighter that colorizes mathematical components
 * (numbers in warm amber/orange, calculus operators in cyan/teal, Greek letters in yellow/purple, functions in green/blue)
 * to provide a rich, visually stunning textbook appearance.
 */
fun colorizeLatexEquation(latex: String, isDark: Boolean): String {
    if (latex.contains("\\color") || latex.contains("\\textcolor")) {
        return latex
    }

    val numColor = if (isDark) "orange" else "orange"
    val opColor = if (isDark) "cyan" else "teal"
    val greekColor = if (isDark) "yellow" else "purple"
    val funcColor = if (isDark) "green" else "blue"

    var result = latex

    // 1. Colorize Big operators: \int, \iint, \iiint, \oint, \sum, \prod, \coprod, \lim
    result = result.replace(Regex("(\\\\(?:int|iint|iiint|oint|sum|prod|coprod|lim)\\b)"), "\\\\textcolor{$opColor}{$1}")

    // 2. Colorize Greek Letters
    val greekRegex = Regex("(\\\\(?:alpha|beta|gamma|delta|epsilon|varepsilon|zeta|eta|theta|vartheta|iota|kappa|lambda|mu|nu|xi|pi|varpi|rho|varrho|sigma|varsigma|tau|upsilon|phi|varphi|chi|psi|omega|Gamma|Delta|Theta|Lambda|Xi|Pi|Sigma|Upsilon|Phi|Psi|Omega)\\b)")
    result = result.replace(greekRegex, "\\\\textcolor{$greekColor}{$1}")

    // 3. Colorize Math Functions: \sin, \cos, \tan, \cot, \sec, \csc, \log, \ln, \exp, \det
    val funcRegex = Regex("(\\\\(?:sin|cos|tan|cot|sec|csc|log|ln|exp|det|max|min)\\b)")
    result = result.replace(funcRegex, "\\\\textcolor{$funcColor}{$1}")

    // 4. Colorize Numbers and constants (not preceded by backslash or letters)
    result = result.replace(Regex("(?<![a-zA-Z\\\\])(\\b\\d+(?:\\.\\d+)?\\b)"), "\\\\textcolor{$numColor}{$1}")

    return result
}

/**
 * Fast Native LaTeX Math formatter:
 * Converts LaTeX commands, Greek letters, operators, superscripts, subscripts, and symbols
 * into crisp Unicode mathematical typography natively without any JavaScript or WebViews.
 */
fun formatLatexToNativeMath(rawLatex: String): String {
    var text = rawLatex.trim()
        .removePrefix("$$").removeSuffix("$$")
        .removePrefix("\\[").removeSuffix("\\]")
        .removePrefix("$").removeSuffix("$")
        .trim()

    // 1. Remove layout wrappers and text formatting commands
    text = text.replace(Regex("\\\\left\\b|\\\\right\\b"), "")
    text = text.replace(Regex("\\\\(?:text|mathrm|mathbf|mathit|operatorname)\\{([^}]*)\\}"), "$1")
    text = text.replace(Regex("\\\\displaystyle\\b"), "")

    // 2. Fractions: \frac{num}{den}, \dfrac, \tfrac, \cfrac with nested braces & parentheses support
    val fracRegex = Regex("\\\\(?:frac|dfrac|tfrac|cfrac)\\{((?:[^{}]|\\{[^{}]*\\})+)\\}\\{((?:[^{}]|\\{[^{}]*\\})+)\\}")
    var fracIterations = 0
    while (fracRegex.containsMatchIn(text) && fracIterations < 10) {
        text = fracRegex.replace(text) { match ->
            val rawNum = match.groupValues[1].trim()
            val rawDen = match.groupValues[2].trim()
            val num = formatLatexToNativeMath(rawNum)
            val den = formatLatexToNativeMath(rawDen)

            when {
                num == "1" && den == "2" -> "½"
                num == "1" && den == "3" -> "⅓"
                num == "2" && den == "3" -> "⅔"
                num == "1" && den == "4" -> "¼"
                num == "3" && den == "4" -> "¾"
                num == "1" && den == "5" -> "⅕"
                num == "1" && den == "8" -> "⅛"
                !num.contains(" + ") && !num.contains(" - ") && !den.contains(" + ") && !den.contains(" - ") -> "$num/$den"
                else -> "($num) / ($den)"
            }
        }
        fracIterations++
    }

    // 3. Square roots: \sqrt{x} -> √(x), \sqrt[n]{x} -> ⁿ√(x)
    text = text.replace(Regex("\\\\sqrt\\[([^]]+)\\]\\{([^}]+)\\}"), "($1)√($2)")
    text = text.replace(Regex("\\\\sqrt\\{([^}]+)\\}"), "√($1)")

    // 4. Integrals, Summations, Limits
    text = text.replace(Regex("\\\\int_\\{([^}]+)\\}\\^\\{([^}]+)\\}"), "∫_{$1}^{$2} ")
    text = text.replace(Regex("\\\\sum_\\{([^}]+)\\}\\^\\{([^}]+)\\}"), "∑_{$1}^{$2} ")
    text = text.replace(Regex("\\\\prod_\\{([^}]+)\\}\\^\\{([^}]+)\\}"), "∏_{$1}^{$2} ")
    text = text.replace(Regex("\\\\lim_\\{([^}]+)\\}"), "lim_{$1} ")

    // 5. Greek Letters (Lower and Upper)
    val greekMap = mapOf(
        "\\alpha" to "α", "\\beta" to "β", "\\gamma" to "γ", "\\delta" to "δ",
        "\\epsilon" to "ε", "\\varepsilon" to "ε", "\\zeta" to "ζ", "\\eta" to "η",
        "\\theta" to "θ", "\\vartheta" to "ϑ", "\\iota" to "ι", "\\kappa" to "κ",
        "\\lambda" to "λ", "\\mu" to "μ", "\\nu" to "ν", "\\xi" to "ξ",
        "\\pi" to "π", "\\varpi" to "ϖ", "\\rho" to "ρ", "\\varrho" to "ϱ",
        "\\sigma" to "σ", "\\varsigma" to "ς", "\\tau" to "τ", "\\upsilon" to "υ",
        "\\phi" to "φ", "\\varphi" to "ϕ", "\\chi" to "χ", "\\psi" to "ψ", "\\omega" to "ω",
        "\\Gamma" to "Γ", "\\Delta" to "Δ", "\\Theta" to "Θ", "\\Lambda" to "Λ",
        "\\Xi" to "Ξ", "\\Pi" to "Π", "\\Sigma" to "Σ", "\\Upsilon" to "Υ",
        "\\Phi" to "Φ", "\\Psi" to "Ψ", "\\Omega" to "Ω"
    )
    for ((latexCmd, symbol) in greekMap) {
        text = text.replace(Regex(Regex.escape(latexCmd) + "(?![a-zA-Z])"), symbol)
    }

    // 6. Mathematical Operators and Relations
    val symbolMap = mapOf(
        "\\pm" to "±", "\\mp" to "∓", "\\times" to "×", "\\cdot" to "·", "\\div" to "÷",
        "\\circ" to "∘", "\\bullet" to "•", "\\infty" to "∞", "\\partial" to "∂", "\\nabla" to "∇",
        "\\int" to "∫", "\\iint" to "∬", "\\iiint" to "∭", "\\oint" to "∮",
        "\\sum" to "∑", "\\prod" to "∏",
        "\\leq" to "≤", "\\le" to "≤", "\\geq" to "≥", "\\ge" to "≥", "\\neq" to "≠", "\\ne" to "≠",
        "\\approx" to "≈", "\\equiv" to "≡", "\\sim" to "∼", "\\propto" to "∝",
        "\\ll" to "≪", "\\gg" to "≫", "\\in" to "∈", "\\notin" to "∉",
        "\\subset" to "⊂", "\\subseteq" to "⊆", "\\supset" to "⊃", "\\supseteq" to "⊇",
        "\\cap" to "∩", "\\cup" to "∪", "\\forall" to "∀", "\\exists" to "∃", "\\nexists" to "∄",
        "\\to" to "→", "\\rightarrow" to "→", "\\longrightarrow" to "⟶", "\\leftarrow" to "←", "\\longleftarrow" to "⟵",
        "\\longleftrightarrow" to "⟷", "\\leftrightarrows" to "⇄", "\\rightleftharpoons" to "⇌",
        "\\uparrow" to "↑", "\\downarrow" to "↓",
        "\\Rightarrow" to "⇒", "\\Leftarrow" to "⇐", "\\iff" to "⇔", "\\mapsto" to "↦",
        "\\dots" to "…", "\\cdots" to "⋯", "\\ddots" to "⋱", "\\vdots" to "⋮",
        "\\quad" to "   ", "\\qquad" to "      ", "\\," to " ", "\\;" to " ", "\\!" to "", "\\ " to " "
    )
    for ((latexCmd, symbol) in symbolMap) {
        text = text.replace(Regex(Regex.escape(latexCmd) + "(?![a-zA-Z])"), symbol)
    }

    // 7. Superscript conversion (e.g. ^2, ^{10}, ^x)
    val supMap = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴',
        '5' to '⁵', '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹',
        '+' to '⁺', '-' to '⁻', '=' to '⁼', '(' to '⁽', ')' to '⁾',
        'a' to 'ᵃ', 'b' to 'ᵇ', 'c' to 'ᶜ', 'd' to 'ᵈ', 'e' to 'ᵉ',
        'f' to 'ᶠ', 'g' to 'ᵍ', 'h' to 'ʰ', 'i' to 'ⁱ', 'j' to 'ʲ',
        'k' to 'ᵏ', 'l' to 'ˡ', 'm' to 'ᵐ', 'n' to 'ⁿ', 'o' to 'ᵒ',
        'p' to 'ᵖ', 'r' to 'ʳ', 's' to 'ˢ', 't' to 'ᵗ', 'u' to 'ᵘ',
        'v' to 'ᵛ', 'w' to 'ʷ', 'x' to 'ˣ', 'y' to 'ʸ', 'z' to 'ᶻ'
    )
    text = text.replace(Regex("\\^\\{([^}]+)\\}|\\^([0-9a-zA-Z+-=()])")) { match ->
        val group = (match.groups[1]?.value ?: match.groups[2]?.value) ?: ""
        val converted = group.map { supMap[it] ?: it }.joinToString("")
        if (converted.all { it in supMap.values }) converted else "^($group)"
    }

    // 8. Subscript conversion (e.g. _0, _{i+1})
    val subMap = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉',
        '+' to '₊', '-' to '₋', '=' to '₌', '(' to '₍', ')' to '₎',
        'a' to 'ₐ', 'e' to 'ₑ', 'h' to 'ₕ', 'i' to 'ᵢ', 'j' to 'ⱼ',
        'k' to 'ₖ', 'l' to 'ₗ', 'm' to 'ₘ', 'n' to 'ₙ', 'o' to 'ₒ',
        'p' to 'ₚ', 'r' to 'ᵣ', 's' to 'ₛ', 't' to 'ₜ', 'u' to 'ᵤ',
        'v' to 'ᵥ', 'x' to 'ₓ'
    )
    text = text.replace(Regex("_\\{([^}]+)\\}|_([0-9a-zA-Z+-=()])")) { match ->
        val group = (match.groups[1]?.value ?: match.groups[2]?.value) ?: ""
        val converted = group.map { subMap[it] ?: it }.joinToString("")
        if (converted.all { it in subMap.values }) converted else "_($group)"
    }

    return text.trim()
}

internal val BR_REGEX = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
internal val INLINE_TAG_STRIP_REGEX = Regex("<[^>]+>")

internal val INLINE_MARKDOWN_PATTERN: Pattern = Pattern.compile(
    // a link to a file relative to the chat's project folder ([Foo.kt](src/Foo.kt#L42), as VS Code chats write them):
    // no scheme, and a "/" or "." in it so plain words in parentheses stay text
    "(\\[(.*?)\\]\\(((?:https?|file|conversation)://[^\\s)]+|/[^\\s)]+|(?![A-Za-z][A-Za-z0-9+.\\-]*:)(?=[^\\s)]*[./])[A-Za-z0-9_.~\\-][^\\s)]*)\\))|" +       // 1: Markdown Link [text](url)
    "(<a\\s+href=[\"']((?:https?|file|conversation)://[^\"']+|/[^\"']+)[\"']\\s*>(.*?)</a>)|" + // 4: HTML Link
    "(file:///[a-zA-Z0-9_./\\-#]+)|" +                                                // 7: Bare file link
    "(conversation://[a-zA-Z0-9_./\\-#]+)|" +                                         // 8: Bare conversation link
    "(`([^`\\n]+)`)|" +                                                               // 9: Inline code `code`
    "(<code>(.*?)</code>)|" +                                                         // 11: HTML code <code>code</code>
    "(?:https?://(?:[A-Za-z0-9\\-._:/?#\\[\\]@!\$&()+,;=%{}]|~(?!~))+)|" +            // Bare http(s) URL (non-capturing: keeps group indices intact)
    "((?:[$]{2}|[$](?!\\s))([^$\\n]+)(?:[$]{2}|(?<!\\s)[$](?!\\d)))|" +               // 13: Inline Math $formula$
    "(\\\\\\((.*?)\\\\\\))|" +                                                        // 15: Inline Math \(formula\)
    "(\\*{3}(.+?)\\*{3})|" +                                                          // 17: Bold-Italic ***text***
    "(___([^_\\n]+)___)|" +                                                           // 19: Bold-Italic ___text___
    "(\\*{2}(.+?)\\*{2})|" +                                                          // 21: Bold **text**
    "(__([^_\\n]+)__)|" +                                                             // 23: Bold __text__
    "(<b>(.*?)</b>)|" +                                                               // 25: HTML bold <b>text</b>
    "(<strong>(.*?)</strong>)|" +                                                     // 27: HTML strong <strong>text</strong>
    "(~~(.+?)~~)|" +                                                                  // 29: Strikethrough ~~text~~
    "(<s>(.*?)</s>)|" +                                                               // 31: HTML strike <s>text</s>
    "(<del>(.*?)</del>)|" +                                                           // 33: HTML del <del>text</del>
    "(<strike>(.*?)</strike>)|" +                                                     // 35: HTML strike <strike>text</strike>
    "(<u>(.*?)</u>)|" +                                                               // 37: HTML underline <u>text</u>
    "(\\*(?!\\s)(.+?)(?<!\\s)\\*)|" +                                                 // 39: Italic *text*
    "(_(?!\\s)([^_\\n]+?)(?<!\\s)_)|" +                                               // 41: Italic _text_
    "(<i>(.*?)</i>)|" +                                                               // 43: HTML italic <i>text</i>
    "(<em>(.*?)</em>)|" +                                                             // 45: HTML em <em>text</em>
    "(<kbd>(.*?)</kbd>)",                                                             // 47: HTML kbd <kbd>text</kbd>
    Pattern.DOTALL or Pattern.CASE_INSENSITIVE
)

/**
 * Splits a bare `http(s)://` match into `(cleanUrl, trailing)` by stripping trailing sentence
 * punctuation, Markdown emphasis/strikethrough delimiters, unmatched closing brackets, and
 * unclosed trailing opening brackets while preserving balanced `() [] {}` inside URLs.
 */
internal fun splitBareUrlTrailing(raw: String): Pair<String, String> {
    var end = raw.length
    while (end > 0) {
        val c = raw[end - 1]
        val drop = when (c) {
            '.', ',', ';', ':', '!', '?', '*', '_', '~', '(', '[', '{' -> true
            ')' -> countCharUpTo(raw, end, ')') > countCharUpTo(raw, end, '(')
            ']' -> countCharUpTo(raw, end, ']') > countCharUpTo(raw, end, '[')
            '}' -> countCharUpTo(raw, end, '}') > countCharUpTo(raw, end, '{')
            else -> false
        }
        if (drop) end-- else break
    }
    return raw.substring(0, end) to raw.substring(end)
}

private fun countCharUpTo(text: String, endExclusive: Int, target: Char): Int {
    var count = 0
    for (i in 0 until endExclusive) {
        if (text[i] == target) count++
    }
    return count
}

/**
 * Full Markdown block parser supporting:
 * Math ($$, \[\], ```math), Fenced Code, <details><summary>, GFM Tables, Headers (1-6), Images, Task Checklists, Blockquotes, Lists, Dividers, Paragraphs.
 */
private val THOUGHT_START_REGEX = Regex("<(?:!--\\s*)?thought(?:[:\\s]+(streaming))?(?:[:\\s]+(?:duration=)?[\"']?([0-9]+)[\"']?)?(?:\\s*--)?>", RegexOption.IGNORE_CASE)
private val THOUGHT_END_REGEX = Regex("<(?:!--\\s*)?/thought(?:\\s*--)?>", RegexOption.IGNORE_CASE)
private val ERROR_START_REGEX = Regex("<(?:!--\\s*)?error(?:[:\\s]+([a-zA-Z0-9_-]+))?(?:\\s*--)?>", RegexOption.IGNORE_CASE)
private val ERROR_END_REGEX = Regex("<(?:!--\\s*)?/error(?:\\s*--)?>", RegexOption.IGNORE_CASE)
private val TOOL_MARKER_REGEX = Regex("<!--\\s*tool_call:([a-zA-Z0-9_-]+)\\s*-->")
private const val UNIFIED_TOOL_OPEN = "<tool_call\\s+name=[\"']?([a-zA-Z0-9_-]+)[\"']?\\s*>"
private val UNIFIED_TOOL_REGEX = Regex("$UNIFIED_TOOL_OPEN([\\s\\S]*?)</tool_call>", RegexOption.IGNORE_CASE)
private val CHOICE_REGEX = Regex("<(ask_choices|user_choice)>([\\s\\S]*?)</(ask_choices|user_choice)>")
private val EXEC_CMD_REGEX = Regex("<execute_command>([\\s\\S]*?)</execute_command>")
private val WEB_SEARCH_REGEX = Regex("<web_search>([\\s\\S]*?)</web_search>")
private val READ_URL_REGEX = Regex("<read_url>([\\s\\S]*?)</read_url>")
private val REPLY_SECTION_TAGS = listOf(
    THOUGHT_START_REGEX to THOUGHT_END_REGEX,
    ERROR_START_REGEX to ERROR_END_REGEX,
    Regex(UNIFIED_TOOL_OPEN, RegexOption.IGNORE_CASE) to Regex("</tool_call>", RegexOption.IGNORE_CASE),
    Regex("<(ask_choices|user_choice)>") to Regex("</(ask_choices|user_choice)>")
) + listOf("execute_command", "web_search", "read_url").map { tag ->
    Regex("<$tag>") to Regex("</$tag>")
}
private val REPLY_LINE_BREAK_REGEX = Regex("\\r\\n|[\\r\\n]")
private val REPLY_MEMORY_INFO_REGEX = Regex("[ \\t]*${MemoryBlocks.LANG}(?=\\s|\\z)", RegexOption.IGNORE_CASE)
private val VIDEO_OPEN_TAG_REGEX = Regex("<video\\b[^>]*>", RegexOption.IGNORE_CASE)
private val SOURCE_TAG_REGEX = Regex("<source\\b[^>]*>", RegexOption.IGNORE_CASE)
private val HTML_SRC_ATTR_REGEX = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val HTML_TITLE_ATTR_REGEX = Regex("""\b(title|aria-label)\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)

private fun parseErrorPayloadToBlock(raw: String): MarkdownBlock.AgentError {
    try {
        val trimmed = raw.trim()
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val json = Json.parseToJsonElement(trimmed).jsonObject
            val title = json["title"]?.jsonPrimitive?.content ?: L.components.markdown.agentExecutionError
            val userMessage = json["userMessage"]?.jsonPrimitive?.content ?: ""
            val shortError = json["shortError"]?.jsonPrimitive?.content ?: ""
            val fullError = json["fullError"]?.jsonPrimitive?.content ?: ""
            val errorCode = json["errorCode"]?.jsonPrimitive?.intOrNull
            val errorId = json["errorId"]?.jsonPrimitive?.content ?: ""
            val rawJson = json["rawJson"]?.jsonPrimitive?.content ?: ""
            val action = json["action"]?.jsonPrimitive?.content
            return MarkdownBlock.AgentError(
                action = action,
                title = title,
                userMessage = userMessage,
                shortError = shortError,
                fullError = fullError,
                errorCode = errorCode,
                errorId = errorId,
                rawJson = rawJson
            )
        }
    } catch (_: Exception) {}

    val clean = raw.removePrefix("⚠️").trim()
    val lines = clean.lines()
    val firstLine = lines.firstOrNull() ?: L.components.markdown.agentExecutionError
    val rest = if (lines.size > 1) lines.drop(1).joinToString("\n").trim() else ""
    val isStackOrTrace = rest.contains("stack trace", ignoreCase = true) || rest.contains("Wraps:", ignoreCase = true)
    return MarkdownBlock.AgentError(
        title = if (firstLine.length < 50 && !firstLine.contains('\n')) firstLine else L.components.markdown.executionNotice,
        userMessage = if (firstLine.length >= 50) firstLine else (if (rest.isNotBlank() && !isStackOrTrace) rest else firstLine),
        shortError = if (rest.isNotBlank() && !isStackOrTrace) rest else (if (firstLine.length >= 50) firstLine else ""),
        fullError = if (isStackOrTrace) rest else (if (clean.contains("stack trace", ignoreCase = true)) clean else "")
    )
}

private val DETAILS_OPEN_TAG = Regex("^\\s*<details(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
private val DETAILS_TAG = Regex("<(/?)details(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
private val DETAILS_OPEN_ATTR = Regex("(^|\\s)open(\\s|=|$)", RegexOption.IGNORE_CASE)
private val SUMMARY_BLOCK = Regex("^<summary(?:\\s[^>]*)?>([\\s\\S]*?)</summary>", RegexOption.IGNORE_CASE)
private val SUMMARY_LINE = Regex("^<summary(?:\\s[^>]*)?>(.*)", RegexOption.IGNORE_CASE)
private val INLINE_HTML_TAG = Regex("</?[a-zA-Z][^>]*>")

private val FOOTNOTE_DEF = Regex("^\\[\\^([^\\]\\s]+)\\]:\\s?(.*)$")
private val FOOTNOTE_REF = Regex("\\[\\^([^\\]\\s]+)\\](?!:)")
private const val SUPERSCRIPT_DIGITS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/** Returns the length of an opening backtick fence (>= 3) on [line], or 0 when not a fence opener. */
private fun openingFenceLength(line: String): Int {
    val t = line.trimStart()
    if (!t.startsWith("```")) return 0
    return t.takeWhile { it == '`' }.length
}

/** True when [line] closes an active backtick fence of length [openLen]. */
private fun isClosingFence(line: String, openLen: Int): Boolean {
    val t = line.trimStart()
    val len = t.takeWhile { it == '`' }.length
    return len >= openLen && t.substring(len).isBlank()
}

/** The filtered length is available even when the text exceeds the clipboard limit. */
internal data class AssistantReplyCopy(val text: String?, val length: Int)

private fun replyMetadataEnd(raw: String, start: Int): Int? {
    TOOL_MARKER_REGEX.matchAt(raw, start)?.let { return it.range.last + 1 }
    for ((opening, closing) in REPLY_SECTION_TAGS) {
        val tag = opening.matchAt(raw, start) ?: continue
        // Search for the closing marker without matching or capturing the payload.
        return closing.find(raw, tag.range.last + 1)?.range?.last?.plus(1) ?: raw.length
    }
    return null
}

/** Collects the reply's source Markdown while keeping at most [maxChars] characters. */
internal suspend fun assistantReplyMarkdown(raw: String, maxChars: Int): AssistantReplyCopy {
    val context = currentCoroutineContext()
    if ('<' !in raw && !raw.contains(MemoryBlocks.LANG, ignoreCase = true)) {
        return AssistantReplyCopy(raw.takeIf { it.length <= maxChars }, raw.length)
    }

    val text = StringBuilder()
    var length = 0
    var offset = 0
    var lineEnd = 0
    var nextLine = 0
    var fence = 0
    var memoryFence = false
    var skipBlankLines = false
    fun keepLine(end: Int) {
        length += end - offset
        if (length <= maxChars) text.append(raw, offset, end)
    }

    while (offset < raw.length) {
        context.ensureActive()
        if (offset >= nextLine) {
            val lineBreak = REPLY_LINE_BREAK_REGEX.find(raw, offset)
            lineEnd = lineBreak?.range?.first ?: raw.length
            nextLine = lineBreak?.range?.last?.plus(1) ?: raw.length
        }
        val start = (offset until lineEnd).firstOrNull { !raw[it].isWhitespace() } ?: lineEnd
        var fenceEnd = start
        while (fenceEnd < lineEnd && raw[fenceEnd] == '`') fenceEnd++
        val width = fenceEnd - start
        if (fence > 0) {
            if (!memoryFence) keepLine(nextLine)
            if (width >= fence && (fenceEnd until lineEnd).all { raw[it].isWhitespace() }) {
                fence = 0
                memoryFence = false
            }
            offset = nextLine
            continue
        }

        if (width >= 3) {
            fence = width
            memoryFence = REPLY_MEMORY_INFO_REGEX.matchAt(raw, fenceEnd) != null
            if (memoryFence) {
                skipBlankLines = true
                offset = nextLine
                continue
            }
        } else if (start < lineEnd && raw[start] == '<') {
            val end = replyMetadataEnd(raw, start)
            if (end != null) {
                // Keep any reply text following the closing tag on the same line.
                offset = end
                skipBlankLines = true
                continue
            }
        }

        if (!skipBlankLines || start < lineEnd) {
            keepLine(nextLine)
            skipBlankLines = false
        }
        offset = nextLine
    }
    return AssistantReplyCopy(if (length <= maxChars) text.toString() else null, length)
}

/** True when [lines] leaves a fenced code block unclosed at the end (e.g. still streaming). */
internal fun hasUnclosedCodeFence(lines: List<String>): Boolean {
    var openLen = 0
    for (line in lines) {
        if (openLen == 0) {
            val len = openingFenceLength(line)
            if (len >= 3) openLen = len
        } else if (isClosingFence(line, openLen)) {
            openLen = 0
        }
    }
    return openLen > 0
}

/**
 * Markdown footnotes: each `[^label]: text` definition (with its indented continuation lines) leaves the text, each
 * `[^label]` reference becomes a superscript number (in order of first use), and the definitions follow at the end as
 * a numbered list under a rule. Code fences are left as they are; text without definitions comes back unchanged.
 */
internal fun resolveFootnotes(text: String): String {
    if (!text.contains("[^")) return text
    val defs = LinkedHashMap<String, StringBuilder>()
    val body = ArrayList<String>()
    var openFence = 0
    var current: StringBuilder? = null
    for (line in text.lines()) {
        if (openFence == 0) {
            val len = openingFenceLength(line)
            if (len >= 3) {
                openFence = len
                current = null
                body.add(line)
                continue
            }
        } else {
            if (isClosingFence(line, openFence)) openFence = 0
            body.add(line)
            continue
        }
        val def = FOOTNOTE_DEF.find(line)
        if (def != null) {
            current = StringBuilder(def.groupValues[2].trim()).also { defs[def.groupValues[1]] = it }
            continue
        }
        if (current != null && line.isNotBlank() && (line.startsWith("    ") || line.startsWith("\t"))) {
            current.append(' ').append(line.trim())
            continue
        }
        current = null
        body.add(line)
    }
    if (defs.isEmpty()) return text
    val order = ArrayList<String>()
    openFence = 0
    val out = body.map { line ->
        when {
            openFence == 0 && openingFenceLength(line) >= 3 -> {
                openFence = openingFenceLength(line)
                line
            }
            openFence > 0 -> {
                if (isClosingFence(line, openFence)) openFence = 0
                line
            }
            else -> FOOTNOTE_REF.replace(line) { r ->
                val label = r.groupValues[1]
                if (label !in defs) r.value
                else {
                    if (label !in order) order.add(label)
                    (order.indexOf(label) + 1).toString().map { SUPERSCRIPT_DIGITS[it - '0'] }.joinToString("")
                }
            }
        }
    }
    defs.keys.filter { it !in order }.forEach { order.add(it) }
    return out.joinToString("\n").trimEnd() + "\n\n---\n\n" +
        order.mapIndexed { n, label -> "${n + 1}. ${defs[label]}" }.joinToString("\n")
}

/** [s] with the text inside `inline code` blanked (same length, so positions still match). */
private fun maskInlineCode(s: String): String {
    if (s.indexOf('`') < 0) return s
    val out = StringBuilder(s)
    var inCode = false
    for (k in s.indices) {
        if (s[k] == '`') inCode = !inCode
        else if (inCode) out.setCharAt(k, ' ')
    }
    return out.toString()
}

/** Runs of white space in a `<details>` summary (made once, not per block). */
private val SUMMARY_SPACES = Regex("\\s+")

/** A `<details>` block read by [parseDetailsAt]: the block, the line after it, and text that followed `</details>`. */
internal class DetailsParse(val block: MarkdownBlock.Details, val next: Int, val trailing: String)

/**
 * The `<details>` block opening at [lines][start]. It ends at its own `</details>`: nested blocks are counted (and kept
 * in the body, which is drawn as markdown again) and tags inside code fences don't count. It is open only when its
 * tag says `open`. The `<summary>` may share the line with `<details>` or span lines; text after `</details>` on the
 * same line comes back as [DetailsParse.trailing]. Unclosed (still streaming): the rest of the text is its body.
 */
internal fun parseDetailsAt(lines: List<String>, start: Int): DetailsParse {
    val open = DETAILS_OPEN_TAG.find(lines[start])
    val defaultOpen = open?.groupValues?.get(1)?.let { DETAILS_OPEN_ATTR.containsMatchIn(it) } == true
    val inner = mutableListOf<String>()
    var depth = 1
    var openFence = 0
    var closed = false
    var trailing = ""
    var i = start
    var segment = if (open != null) lines[start].substring(open.range.last + 1) else lines[start]
    while (true) {
        if (openFence > 0) {
            if (isClosingFence(segment, openFence)) openFence = 0
            inner.add(segment)
        } else {
            val fenceLen = openingFenceLength(segment)
            if (fenceLen >= 3) {
                openFence = fenceLen
                inner.add(segment)
            } else {
                var cut = -1
                // a tag written as `code` ("use `<details>` for…") is text, not a block
                for (m in DETAILS_TAG.findAll(maskInlineCode(segment))) {
                    if (m.groupValues[1].isEmpty()) depth++ else depth--
                    if (depth == 0) {
                        cut = m.range.first
                        trailing = segment.substring(m.range.last + 1)
                        closed = true
                        break
                    }
                }
                if (cut >= 0) {
                    inner.add(segment.substring(0, cut))
                    i++
                    break
                }
                inner.add(segment)
            }
        }
        i++
        if (i >= lines.size) break
        segment = lines[i]
    }
    var body = inner.joinToString("\n").trimStart()
    var summary = L.common.details
    val block = SUMMARY_BLOCK.find(body)
    if (block != null) {
        summary = block.groupValues[1]
        body = body.substring(block.range.last + 1)
    } else SUMMARY_LINE.find(body.lineSequence().first())?.let { m ->
        // an unclosed <summary>: its line is the title
        summary = m.groupValues[1]
        body = body.substringAfter('\n', "")
    }
    summary = summary.replace(INLINE_HTML_TAG, "").replace(SUMMARY_SPACES, " ").trim().ifBlank { L.common.details }
    return DetailsParse(MarkdownBlock.Details(summary = summary, body = body.trim(), defaultOpen = defaultOpen, complete = closed), i, trailing)
}

/** One cell of a table's separator row (":---:"). */
private val TABLE_SEP_CELL_REGEX = Regex("^:?-+:?$")

// Line patterns of [parseMarkdownBlocks], compiled once (it used to build each of them again for every line it read).
private val THOUGHT_DURATION_REGEX = Regex("""(?:duration=|:)([0-9]+)""", RegexOption.IGNORE_CASE)
private val LINKED_IMAGE_LINE_REGEX = Regex("""^\s*\[!\[(.*?)\]\((.*?)\)\]\((.*?)\)\s*$""", RegexOption.IGNORE_CASE)
// Capture alt text and one destination. The optional title stays out of the media source.
private val MEDIA_LINE_REGEX = Regex(
    """^\s*!\[((?:(?!\]\().)*+)\]\([ \t]*(?:<([^<>\p{Cntrl}]+)>|([^\s()<>"\p{Cntrl}]+))""" +
        """(?:[ \t]+(?:"(?:\\.|[^"\\])*+"|'(?:\\.|[^'\\])*+'|\((?:\\.|[^()\\])*+\)))?[ \t]*\)\s*$"""
)
private val VIDEO_DESTINATION_REGEX = Regex("""^.+\.(?:mp4|webm|mov|m4v|3gp|m3u8)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
private val IMAGE_URL_REGEX = Regex("""^(?:https?://|file://|content://|data:image/).+$""", RegexOption.IGNORE_CASE)
private val IMAGE_PATH_REGEX = Regex("""^.+\.(?:png|jpe?g|webp|gif|svg)(?:\?.*)?$""", RegexOption.IGNORE_CASE)
private val HEADER_LINE_REGEX = Regex("^(#{1,6})\\s+(.*)")
private val TASK_LINE_REGEX = Regex("^[-*]\\s+\\[([ xX])\\]\\s+.*")
private val TASK_PARTS_REGEX = Regex("^[-*]\\s+\\[([ xX])\\]\\s+(.*)")
private val ALERT_TAG_REGEX = Regex("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION|INFO)\\](.*)", RegexOption.IGNORE_CASE)
private val ALERT_LINE_REGEX = Regex("^\\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION|INFO)\\](\\s+.*)?", RegexOption.IGNORE_CASE)
private val LIST_ITEM_LINE_REGEX = Regex("^[-*]\\s+.*")
private val NUMBERED_LINE_REGEX = Regex("^\\d+\\.\\s+.*")
private val NUMBERED_PARTS_REGEX = Regex("^(\\d+\\.)\\s+(.*)")

private fun parseStandaloneMedia(line: String): MarkdownBlock? {
    val match = MEDIA_LINE_REGEX.matchEntire(line) ?: return null
    val (alt, bracketed, bare) = match.destructured
    val destination = bracketed.ifEmpty { bare }
    val isImageUrl = IMAGE_URL_REGEX.matches(destination)
    // Decode spaces in bare filesystem paths. Preserve bracketed filenames and let URI handlers decode their own inputs.
    val source = if (bracketed.isEmpty() && !isImageUrl) destination.replace("%20", " ") else destination

    if (VIDEO_DESTINATION_REGEX.matches(destination)) return MarkdownBlock.Video(alt, source)
    if (isImageUrl) {
        val videoId = extractYouTubeVideoId(source)
        if (videoId != null) {
            return MarkdownBlock.YouTubeVideo(
                videoId = videoId,
                originalUrl = if (source.contains("youtube.com/watch") || source.contains("youtu.be")) source else "https://www.youtube.com/watch?v=$videoId",
                title = alt.ifBlank { L.components.markdown.youtubeVideo },
                customThumbnailUrl = if (source.contains("img.youtube.com")) source else null
            )
        }
    } else if (!IMAGE_PATH_REGEX.matches(destination)) {
        return null
    }
    return MarkdownBlock.Image(alt, source)
}

fun parseMarkdownBlocks(
    rawText: String,
    toolCalls: List<ToolCall> = emptyList()
): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()

    // footnotes: [^1] references become superscript numbers, their definitions a numbered list at the end
    val lines = resolveFootnotes(rawText).lines()
    var i = 0
    val handledIds = HashSet<String>()
    var handledScan = 0

    while (i < lines.size) {
        val line = lines[i]
        // Retain the original block keys and code whitespace. Indented continuations
        // only participate in compact spacing when there actually is a parent item.
        val depth = ((line.length - line.trimStart().length) / 2).coerceAtMost(6)
        val parent = result.lastOrNull()
        val indent = if (depth > 0 && (parent is MarkdownBlock.Bullet || parent is MarkdownBlock.Task ||
                parent is MarkdownBlock.Numbered || (parent?.continuation ?: 0) > 0)) depth else 0

        // Fast-path for tool tags, errors & thoughts
        if (line.contains('<')) {
            // -0.5. Structured Agent Error Block <!-- error -->...<!-- /error -->
            val errorStartMatch = ERROR_START_REGEX.find(line)
            if (errorStartMatch != null) {
                val errorLines = mutableListOf<String>()
                if (line.contains("</error>", ignoreCase = true) || line.contains("<!-- /error -->", ignoreCase = true)) {
                    val raw = line.replace(ERROR_START_REGEX, "").replace(ERROR_END_REGEX, "").trim()
                    if (raw.isNotBlank()) {
                        result.add(parseErrorPayloadToBlock(raw))
                    }
                    i++
                    continue
                }

                val firstLine = line.replace(ERROR_START_REGEX, "").trim()
                if (firstLine.isNotBlank()) errorLines.add(firstLine)

                i++
                while (i < lines.size) {
                    val curr = lines[i]
                    if (curr.contains("</error>", ignoreCase = true) || curr.contains("<!-- /error -->", ignoreCase = true)) {
                        val endContent = curr.replace(ERROR_END_REGEX, "").trim()
                        if (endContent.isNotBlank()) errorLines.add(endContent)
                        i++
                        break
                    }
                    errorLines.add(curr)
                    i++
                }

                val finalErrorPayload = errorLines.joinToString("\n").trim()
                if (finalErrorPayload.isNotBlank()) {
                    result.add(parseErrorPayloadToBlock(finalErrorPayload))
                }
                continue
            }

            // -1. Sequential Agent Thought Block <!-- thought -->...<!-- /thought --> or <thought>
            val thoughtStartMatch = THOUGHT_START_REGEX.find(line)
            if (thoughtStartMatch != null) {
                val isExplicitStreaming = line.contains(":streaming", ignoreCase = true) || line.contains(" streaming", ignoreCase = true)
                val durationMs = THOUGHT_DURATION_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    ?: thoughtStartMatch.groupValues.getOrNull(2)?.toLongOrNull()
                val thoughtLines = mutableListOf<String>()

                if (line.contains("</thought>", ignoreCase = true) || line.contains("<!-- /thought -->", ignoreCase = true)) {
                    val raw = line.replace(THOUGHT_START_REGEX, "").replace(THOUGHT_END_REGEX, "").trim()
                    if (raw.isNotBlank()) {
                        result.add(MarkdownBlock.AgentThought(raw, durationMs, isStreaming = isExplicitStreaming))
                    }
                    i++
                    continue
                }

                val firstLine = line.replace(THOUGHT_START_REGEX, "").trim()
                if (firstLine.isNotBlank()) thoughtLines.add(firstLine)

                i++
                var closed = false
                while (i < lines.size) {
                    val curr = lines[i]
                    if (curr.contains("</thought>", ignoreCase = true) || curr.contains("<!-- /thought -->", ignoreCase = true)) {
                        val endContent = curr.replace(THOUGHT_END_REGEX, "").trim()
                        if (endContent.isNotBlank()) thoughtLines.add(endContent)
                        closed = true
                        i++
                        break
                    }
                    thoughtLines.add(curr)
                    i++
                }

                val finalThought = thoughtLines.joinToString("\n").trim()
                val isStreamingThought = isExplicitStreaming || !closed
                if (finalThought.isNotBlank()) {
                    result.add(MarkdownBlock.AgentThought(finalThought, durationMs, isStreaming = isStreamingThought))
                } else if (!closed || isExplicitStreaming) {
                    result.add(MarkdownBlock.AgentThought(L.components.markdown.thinking, durationMs, isStreaming = true))
                }
                continue
            }

            // 0. Inline Agent Tool Call Marker <!-- tool_call:ID --> or <tool_call>
            val toolMarkerMatch = TOOL_MARKER_REGEX.find(line)
            if (toolMarkerMatch != null) {
                val toolId = toolMarkerMatch.groupValues[1]
                // the ids of the cards placed so far (only new blocks are looked at: the list only grows here)
                while (handledScan < result.size) {
                    (result[handledScan] as? MarkdownBlock.AgentTool)?.let { handledIds.add(it.toolCall.id) }
                    handledScan++
                }
                val targetStep = toolId.substringAfterLast("_")
                val matchedTool = toolCalls.find { it.id == toolId }
                    ?: toolCalls.find { tc ->
                        tc.id !in handledIds && tc.id.substringAfterLast("_") == targetStep
                    }
                    ?: toolCalls.find { tc ->
                        tc.id !in handledIds && (
                            JsonTrajectoryParser.normalizeToolName(tc.name) == JsonTrajectoryParser.normalizeToolName(toolId.substringBefore("_").removePrefix("tool_"))
                        )
                    }
                if (matchedTool != null) {
                    result.add(MarkdownBlock.AgentTool(matchedTool))
                }
                i++
                continue
            }

            val unifiedToolMatch = UNIFIED_TOOL_REGEX.find(line)
            if (unifiedToolMatch != null) {
                val name = unifiedToolMatch.groupValues[1].trim().lowercase()
                val payload = unifiedToolMatch.groupValues[2].trim()
                if (name == "interactive_ui" || name == "render_ui" || name == "create_interactive_app" || name == "interactive_app") {
                    result.add(MarkdownBlock.InteractiveUi(htmlCode = payload))
                    i++
                    continue
                }
                val matchedTool = toolCalls.find { it.command == payload }
                    ?: ToolCall(name = name, command = payload, status = if (name == "ask_choices") "AWAITING_CHOICE" else "RUNNING")
                result.add(MarkdownBlock.AgentTool(matchedTool))
                i++
                continue
            }

            val choiceMatch = CHOICE_REGEX.find(line)
            if (choiceMatch != null) {
                val json = choiceMatch.groupValues[2].trim()
                val matchedTool = toolCalls.find { it.command == json && (it.name == "ask_choices" || it.name == "user_choice") }
                    ?: ToolCall(name = "ask_choices", command = json, status = "AWAITING_CHOICE")
                result.add(MarkdownBlock.AgentTool(matchedTool))
                i++
                continue
            }

            val execCmdMatch = EXEC_CMD_REGEX.find(line)
            if (execCmdMatch != null) {
                val cmd = execCmdMatch.groupValues[1].trim()
                val matchedTool = toolCalls.find { it.command == cmd } ?: ToolCall(command = cmd, status = "RUNNING")
                result.add(MarkdownBlock.AgentTool(matchedTool))
                i++
                continue
            }

            val webSearchMatch = WEB_SEARCH_REGEX.find(line)
            if (webSearchMatch != null) {
                val query = webSearchMatch.groupValues[1].trim()
                val matchedTool = toolCalls.find { it.command == query && it.name == "web_search" } ?: ToolCall(name = "web_search", command = query, status = "RUNNING")
                result.add(MarkdownBlock.AgentTool(matchedTool))
                i++
                continue
            }

            val readUrlMatch = READ_URL_REGEX.find(line)
            if (readUrlMatch != null) {
                val url = readUrlMatch.groupValues[1].trim()
                val matchedTool = toolCalls.find { it.command == url && it.name == "read_url" } ?: ToolCall(name = "read_url", command = url, status = "RUNNING")
                result.add(MarkdownBlock.AgentTool(matchedTool))
                i++
                continue
            }
        }

        // 0.5 Warning notice / fallback error notice starting with ⚠️
        if (line.trimStart().startsWith("⚠️")) {
            val errorLines = mutableListOf<String>()
            errorLines.add(line.trimStart())
            i++
            while (i < lines.size && lines[i].isNotBlank() && !lines[i].startsWith('#') && !lines[i].startsWith('<') && !lines[i].startsWith("```") && !lines[i].startsWith("$$")) {
                errorLines.add(lines[i])
                i++
            }
            val raw = errorLines.joinToString("\n").trim()
            result.add(parseErrorPayloadToBlock(raw))
            continue
        }

        // 1. Math block starting with $$
        if (line.trimStart().startsWith("$$")) {
            val firstLineContent = line.trimStart().removePrefix("$$")
            if (firstLineContent.endsWith("$$") && firstLineContent.length >= 2) {
                val math = firstLineContent.removeSuffix("$$").trim()
                result.add(MarkdownBlock.Math(latex = math, isDisplay = true, indent = indent, complete = true))
                i++
                continue
            } else {
                val mathLines = mutableListOf<String>()
                if (firstLineContent.isNotBlank()) mathLines.add(firstLineContent)
                i++
                while (i < lines.size && !lines[i].contains("$$")) {
                    mathLines.add(lines[i])
                    i++
                }
                val closed = i < lines.size
                if (closed) {
                    val lastLineContent = lines[i].substringBefore("$$").trim()
                    if (lastLineContent.isNotBlank()) mathLines.add(lastLineContent)
                }
                result.add(MarkdownBlock.Math(latex = mathLines.joinToString("\n").trim(), isDisplay = true, indent = indent, complete = closed))
                i++
                continue
            }
        }

        // 2. Math block starting with \[
        if (line.trimStart().startsWith("\\[")) {
            val firstLineContent = line.trimStart().removePrefix("\\[")
            if (firstLineContent.contains("\\]")) {
                val math = firstLineContent.substringBefore("\\]").trim()
                result.add(MarkdownBlock.Math(latex = math, isDisplay = true, indent = indent, complete = true))
                i++
                continue
            } else {
                val mathLines = mutableListOf<String>()
                if (firstLineContent.isNotBlank()) mathLines.add(firstLineContent)
                i++
                while (i < lines.size && !lines[i].contains("\\]")) {
                    mathLines.add(lines[i])
                    i++
                }
                val closed = i < lines.size
                if (closed) {
                    val lastLineContent = lines[i].substringBefore("\\]").trim()
                    if (lastLineContent.isNotBlank()) mathLines.add(lastLineContent)
                }
                result.add(MarkdownBlock.Math(latex = mathLines.joinToString("\n").trim(), isDisplay = true, indent = indent, complete = closed))
                i++
                continue
            }
        }

        // 3. Fenced Code block starts: ``` (matches opening fence length so nested backtick fences stay intact)
        val fenceLen = openingFenceLength(line)
        if (fenceLen >= 3) {
            val lang = line.trimStart().substring(fenceLen).trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !isClosingFence(lines[i], fenceLen)) {
                codeLines.add(lines[i])
                i++
            }
            val closed = i < lines.size
            val stemKind = StemKind.fromLang(lang)
            if (lang.equals("math", ignoreCase = true) || lang.equals("latex", ignoreCase = true) || lang.equals("katex", ignoreCase = true)) {
                result.add(MarkdownBlock.Math(latex = codeLines.joinToString("\n"), isDisplay = true, indent = indent, complete = closed))
            } else if (lang.equals(MemoryBlocks.LANG, ignoreCase = true)) {
                // Agent memory: the bridge saves it, the chat shows a chip
                result.add(MarkdownBlock.MemoryChip(body = codeLines.joinToString("\n"), complete = closed))
            } else if (lang.equals(PronunciationBlock.LANG, ignoreCase = true)) {
                // Pronunciation card: JSON or "word | respelling" lines; malformed or empty blocks stay as plain code
                val body = codeLines.joinToString("\n")
                val pronunciation = PronunciationBlock.parse(body)
                if (pronunciation != null) result.add(MarkdownBlock.Pronunciation(
                    word = pronunciation.word, respelling = pronunciation.respelling,
                    language = pronunciation.language, complete = closed
                )) else result.add(MarkdownBlock.Code(language = lang, code = body, indent = indent, complete = closed))
            } else if (lang.equals("mermaid", ignoreCase = true)) {
                result.add(MarkdownBlock.Mermaid(code = codeLines.joinToString("\n").trim(), complete = closed))
            } else if (stemKind != null) {
                // Keeps partial streamed fences consistent with final parse; Android StemBlockView waits for complete==true.
                result.add(MarkdownBlock.Stem(kind = stemKind, code = codeLines.joinToString("\n").trim(), complete = closed))
            } else if (isAppLang(lang.substringBefore(':'))) {
                // ```html_app (one page), ```html_app:index.html (a site whose other files are ```css:style.css … blocks
                // in this message, see groupAppFiles) or ```html_app with only /abs/path/page.html (a site on disk)
                val code = codeLines.joinToString("\n").trim()
                val entry = lang.substringAfter(':', "").trim().let { appFilePath(it) ?: "" }
                val sitePath = code.takeIf { !it.contains('\n') && it.startsWith("/") && (it.endsWith(".html", true) || it.endsWith(".htm", true)) } ?: ""
                result.add(MarkdownBlock.InteractiveUi(htmlCode = code, entry = entry, sitePath = sitePath, complete = closed))
            } else {
                result.add(MarkdownBlock.Code(language = lang, code = codeLines.joinToString("\n"), indent = indent, complete = closed))
            }
            i++
            continue
        }

        // 4. <details> and <summary> Collapsible Sections (nested ones stay in the body; see parseDetailsAt)
        if (DETAILS_OPEN_TAG.containsMatchIn(line)) {
            val details = parseDetailsAt(lines, i)
            result.add(details.block)
            i = details.next
            if (details.trailing.isNotBlank()) result.addAll(parseMarkdownBlocks(details.trailing))
            continue
        }

        // 4b. HTML video: <video src="..."></video>, or <video> with <source src="..."> lines up to </video>
        if (line.trimStart().startsWith("<video", ignoreCase = true)) {
            var end = i
            while (end < lines.size && end - i < 20 && !lines[end].contains("</video>", ignoreCase = true)) end++
            if (end >= lines.size || end - i >= 20) end = i
            val html = lines.subList(i, end + 1).joinToString("\n")
            val openTag = VIDEO_OPEN_TAG_REGEX.find(html)?.value.orEmpty()
            val src = HTML_SRC_ATTR_REGEX.find(openTag)?.groupValues?.get(1)
                ?: SOURCE_TAG_REGEX.findAll(html).firstNotNullOfOrNull { HTML_SRC_ATTR_REGEX.find(it.value)?.groupValues?.get(1) }
            if (!src.isNullOrBlank()) {
                val title = HTML_TITLE_ATTR_REGEX.find(openTag)?.groupValues?.get(2).orEmpty()
                result.add(MarkdownBlock.Video(alt = title, url = src.trim()))
                i = end + 1
                continue
            }
        }

        // 5a. Linked Markdown Images: [![alt](imgUrl)](linkUrl)
        val linkedImageMatch = LINKED_IMAGE_LINE_REGEX.find(line)
        if (linkedImageMatch != null) {
            val alt = linkedImageMatch.groupValues[1]
            val imgUrl = linkedImageMatch.groupValues[2]
            val linkUrl = linkedImageMatch.groupValues[3]
            val ytId = extractYouTubeVideoId(linkUrl) ?: extractYouTubeVideoId(imgUrl)
            if (ytId != null) {
                result.add(
                    MarkdownBlock.YouTubeVideo(
                        videoId = ytId,
                        originalUrl = if (linkUrl.isNotBlank()) linkUrl else "https://www.youtube.com/watch?v=$ytId",
                        title = alt.ifBlank { L.components.markdown.youtubeVideo },
                        customThumbnailUrl = imgUrl.takeIf { it.isNotBlank() }
                    )
                )
            } else {
                result.add(MarkdownBlock.Image(alt = alt, url = imgUrl))
            }
            i++
            continue
        }

        // 5b. Standalone Markdown images and videos.
        val media = parseStandaloneMedia(line)
        if (media != null) {
            result.add(media)
            i++
            continue
        }

        // 6. GFM Tables: | header | header |
        if (line.contains("|") && i + 1 < lines.size) {
            val tableResult = parseTable(lines, i)
            if (tableResult != null) {
                result.add(if (indent == 0) tableResult.first else tableResult.first.copy(indent = indent))
                i = tableResult.second
                continue
            }
        }

        // 7. Headers: # to ######
        val headerMatch = HEADER_LINE_REGEX.find(line.trimStart())
        if (headerMatch != null) {
            val level = headerMatch.groupValues[1].length
            val title = headerMatch.groupValues[2].trim()
            result.add(MarkdownBlock.Header(level, title))
        }
        // 8. Task List: - [ ] or - [x]
        else if (line.trimStart().matches(TASK_LINE_REGEX)) {
            val taskMatch = TASK_PARTS_REGEX.find(line.trimStart())
            if (taskMatch != null) {
                val isChecked = taskMatch.groupValues[1].trim().lowercase() == "x"
                val taskText = taskMatch.groupValues[2].trim()
                result.add(MarkdownBlock.Task(isChecked, taskText, depth))
            } else {
                result.add(MarkdownBlock.Paragraph(line, indent))
            }
        }
        // 9. Blockquotes & Callout Alerts: >
        else if (line.trimStart().startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            val rawFirst = line.trimStart().removePrefix(">").trim()
            quoteLines.add(rawFirst)
            i++
            while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                quoteLines.add(lines[i].trimStart().removePrefix(">").trim())
                i++
            }

            val firstLine = quoteLines.firstOrNull() ?: ""
            val alertMatch = ALERT_TAG_REGEX.find(firstLine)
            if (alertMatch != null) {
                val tag = alertMatch.groupValues[1].uppercase()
                val customTitleOrInline = alertMatch.groupValues[2].trim()
                val alertType = when (tag) {
                    "TIP" -> AlertType.TIP
                    "IMPORTANT" -> AlertType.IMPORTANT
                    "WARNING" -> AlertType.WARNING
                    "CAUTION" -> AlertType.CAUTION
                    else -> AlertType.NOTE
                }
                val bodyLines = mutableListOf<String>()
                if (customTitleOrInline.isNotBlank()) {
                    bodyLines.add(customTitleOrInline)
                }
                if (quoteLines.size > 1) {
                    bodyLines.addAll(quoteLines.drop(1))
                }
                val alertBody = bodyLines.joinToString("\n").trim()
                result.add(MarkdownBlock.Alert(type = alertType, text = alertBody, indent = indent))
            } else {
                result.add(MarkdownBlock.Blockquote(quoteLines.joinToString("\n").trim(), indent = indent))
            }
            continue
        }
        // 9b. Standalone Alert Callout: [!NOTE], [!TIP], etc. without >
        else if (line.trimStart().matches(ALERT_LINE_REGEX)) {
            val alertMatch = ALERT_TAG_REGEX.find(line.trimStart())
            if (alertMatch != null) {
                val tag = alertMatch.groupValues[1].uppercase()
                val customTitleOrInline = alertMatch.groupValues[2].trim()
                val alertType = when (tag) {
                    "TIP" -> AlertType.TIP
                    "IMPORTANT" -> AlertType.IMPORTANT
                    "WARNING" -> AlertType.WARNING
                    "CAUTION" -> AlertType.CAUTION
                    else -> AlertType.NOTE
                }
                val bodyLines = mutableListOf<String>()
                if (customTitleOrInline.isNotBlank()) {
                    bodyLines.add(customTitleOrInline)
                }
                i++
                while (i < lines.size && lines[i].isNotBlank() && !lines[i].startsWith("#") && !lines[i].startsWith("```") && !lines[i].startsWith(">") && !lines[i].startsWith("<") && !lines[i].matches(LIST_ITEM_LINE_REGEX) && !lines[i].matches(NUMBERED_LINE_REGEX)) {
                    bodyLines.add(lines[i].trim())
                    i++
                }
                result.add(MarkdownBlock.Alert(type = alertType, text = bodyLines.joinToString("\n").trim(), indent = indent))
                continue
            }
        }
        // 10. Horizontal Rules: ---, ***, ___
        else if (line.trim() == "---" || line.trim() == "***" || line.trim() == "___") {
            result.add(MarkdownBlock.HorizontalRule)
        }
        // 11. Numbered Lists: 1. , 2.
        else if (line.trimStart().matches(NUMBERED_LINE_REGEX)) {
            val match = NUMBERED_PARTS_REGEX.find(line.trimStart())
            if (match != null) {
                val num = match.groupValues[1]
                val content = match.groupValues[2]
                result.add(MarkdownBlock.Numbered(num, content, depth))
            } else {
                result.add(MarkdownBlock.Paragraph(line, indent))
            }
        }
        // 12. Bullet Lists (with nested indentation support)
        else if (line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") || line.trimStart().startsWith("+ ")) {
            val leadingSpaces = line.takeWhile { it == ' ' || it == '\t' }.length
            val indentLevel = (leadingSpaces / 2).coerceIn(0, 6)
            val bulletContent = line.trimStart().substring(2).trim()
            result.add(MarkdownBlock.Bullet(indent = indentLevel, text = bulletContent))
        }
        // 13. Regular Paragraphs
        else if (line.isNotBlank()) {
            result.add(MarkdownBlock.Paragraph(line, indent))
        }

        i++
    }

    // Append any tool calls that were not explicitly embedded in the text
    val handledTools = result.filterIsInstance<MarkdownBlock.AgentTool>().map { it.toolCall }
    val handledToolIds = handledTools.map { it.id }.toSet()
    toolCalls.filter { it.id !in handledToolIds }.forEach { orphanTool ->
        val orphanNorm = JsonTrajectoryParser.normalizeToolName(orphanTool.name)
        val alreadyCovered = handledTools.any {
            JsonTrajectoryParser.normalizeToolName(it.name) == orphanNorm &&
            (it.command == orphanTool.command || it.command.isBlank() || orphanTool.command.isBlank())
        }
        if (!alreadyCovered) {
            result.add(MarkdownBlock.AgentTool(orphanTool))
        }
    }

    return groupAppFiles(result, lines)
}

private fun isAppLang(lang: String): Boolean = lang.lowercase() in APP_LANGS

private val APP_LANGS = setOf("interactive_ui", "interactive_app", "html_app", "canvas_app", "widget", "ui", "mini_app")

/** A file name after ```lang: — a relative path inside the app (no "..", no hidden parts), or null. */
private fun appFilePath(raw: String): String? {
    val p = raw.trim().removePrefix("./").trimStart('/')
    if (p.isEmpty() || p.length > 200 || p.any { it.isWhitespace() || it == '\\' || it == '?' || it == '#' }) return null
    if (p.split('/').any { it.isEmpty() || it.startsWith(".") }) return null
    return p
}

/**
 * A multi-file app: when a message has an ```html_app:<entry> block, its ```lang:<path> code blocks (css:style.css,
 * js:app.js, html_app:about.html …) are the app's other files. They join the first named app block (one card, with a
 * file picker in its Code tab) instead of showing as code. Without a named app block, nothing changes. While a fence
 * is still open a file may still be arriving: the app waits (no reload per token).
 */
private fun groupAppFiles(blocks: MutableList<MarkdownBlock>, lines: List<String>): List<MarkdownBlock> {
    val appIndex = blocks.indexOfFirst { it is MarkdownBlock.InteractiveUi && it.entry.isNotEmpty() && it.sitePath.isEmpty() }
    if (appIndex < 0) return blocks
    val app = blocks[appIndex] as MarkdownBlock.InteractiveUi
    val files = linkedMapOf(app.entry to app.htmlCode)
    val out = ArrayList<MarkdownBlock>(blocks.size)
    var appAt = 0
    blocks.forEachIndexed { index, block ->
        if (index == appIndex) {
            appAt = out.size
            return@forEachIndexed
        }
        val named = when {
            block is MarkdownBlock.Code && block.language.contains(':') ->
                appFilePath(block.language.substringAfter(':'))?.let { it to block.code.trimEnd() }
            block is MarkdownBlock.InteractiveUi && block.entry.isNotEmpty() && block.sitePath.isEmpty() -> block.entry to block.htmlCode
            else -> null
        }
        if (named != null) files.putIfAbsent(named.first, named.second) else out.add(block)
    }
    // an open fence anywhere: a file may still be arriving
    val streaming = hasUnclosedCodeFence(lines)
    out.add(appAt, app.copy(files = files, complete = app.complete && !streaming))
    return out
}

/**
 * Splits a markdown table row by '|', handling escaped pipes '\|' and trimming whitespace.
 */
private fun splitTableRow(line: String): List<String> {
    var trimmed = line.trim()
    if (trimmed.startsWith("|")) trimmed = trimmed.substring(1)
    if (trimmed.endsWith("|") && !trimmed.endsWith("\\|")) trimmed = trimmed.substring(0, trimmed.length - 1)

    val placeholder = "\u0000"
    val safeLine = trimmed.replace("\\|", placeholder)
    return safeLine.split("|").map { cell ->
        cell.replace(placeholder, "|").trim()
    }
}

/**
 * Parses markdown table header, separator, and data rows.
 */
private fun parseTable(lines: List<String>, startIndex: Int): Pair<MarkdownBlock.Table, Int>? {
    if (startIndex + 1 >= lines.size) return null
    val headerLine = lines[startIndex].trim()
    val sepLine = lines[startIndex + 1].trim()

    if (!headerLine.contains("|") || !sepLine.contains("|")) return null

    val sepCells = splitTableRow(sepLine)
    if (sepCells.isEmpty() || !sepCells.all { it.replace(" ", "").matches(TABLE_SEP_CELL_REGEX) }) return null

    val rawHeaders = splitTableRow(headerLine)
    val alignments = sepCells.map { cell ->
        val clean = cell.replace(" ", "")
        val left = clean.startsWith(":")
        val right = clean.endsWith(":")
        if (left && right) TableAlignment.CENTER
        else if (right) TableAlignment.RIGHT
        else TableAlignment.LEFT
    }

    val numCols = maxOf(rawHeaders.size, sepCells.size)
    val headers = if (rawHeaders.isNotEmpty()) {
        if (rawHeaders.size < numCols) rawHeaders + List(numCols - rawHeaders.size) { "" }
        else rawHeaders.take(numCols)
    } else {
        (1..numCols).map { L.components.markdown.columnValue(it) }
    }

    val normalizedAlignments = if (alignments.size < numCols) {
        alignments + List(numCols - alignments.size) { TableAlignment.LEFT }
    } else {
        alignments.take(numCols)
    }

    val rows = mutableListOf<List<String>>()
    var currIndex = startIndex + 2
    while (currIndex < lines.size) {
        val rowLine = lines[currIndex].trim()
        if (rowLine.isBlank() || !rowLine.contains("|")) break
        val rawCells = splitTableRow(rowLine)
        if (rawCells.isNotEmpty()) {
            val normalizedCells = if (rawCells.size < numCols) {
                rawCells + List(numCols - rawCells.size) { "" }
            } else {
                rawCells.take(numCols)
            }
            rows.add(normalizedCells)
            currIndex++
        } else {
            break
        }
    }

    return Pair(MarkdownBlock.Table(headers, rows, normalizedAlignments), currIndex)
}

/**
 * A formula math engines should not expand (no recursion depth limit in JLaTeXMath): very long, or defining many
 * macros (macros that call each other can blow up). It shows as its source text instead.
 */
private val latexMacroDef = Regex("""\\(?:re)?newcommand|\\def\b|\\let\b""")
internal fun latexTooHeavy(tex: String): Boolean =
    tex.length > 8_000 || latexMacroDef.findAll(tex).take(9).count() > 8
