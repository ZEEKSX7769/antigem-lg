package ai.antigem.desktop.render

import ai.antigem.theme.ChatMono
import ai.antigem.ui.components.BR_REGEX
import ai.antigem.ui.components.ByteLruCache
import ai.antigem.ui.components.FileLinkHandler
import ai.antigem.ui.components.INLINE_MARKDOWN_PATTERN
import ai.antigem.ui.components.INLINE_TAG_STRIP_REGEX
import ai.antigem.ui.components.LocalFileLinkHandler
import ai.antigem.ui.components.MessageInk
import ai.antigem.ui.components.SafeLinkPolicy
import ai.antigem.ui.components.messageInk
import ai.antigem.ui.components.parseHexOrRgbColor
import ai.antigem.ui.components.splitBareUrlTrailing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class DesktopRichText(
    val annotated: AnnotatedString,
    val inlineContent: Map<String, InlineTextContent>,
)

/**
 * Bounded byte-budgeted LRU cache for desktop inline Markdown [AnnotatedString] builds.
 * Entries with active per-session file link callbacks are built against the current handler
 * without retaining stale chat closures across session switches.
 */
internal object DesktopMarkdownTextCache {
    private const val MAX_BYTES = 8 * 1024 * 1024

    private data class Key(
        val text: String,
        val isDark: Boolean,
        val strikethrough: Boolean,
        val primaryArgb: ULong,
        val baseArgb: ULong,
        val ink: MessageInk?,
    )

    private val cache = ByteLruCache<Key, DesktopRichText>(MAX_BYTES) { key, value ->
        val chars = key.text.length.toLong() + value.annotated.length
        val spans = value.annotated.spanStyles.size.toLong()
        (chars * 2L + spans * 48L + value.inlineContent.size * 128L + 64L)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun getOrBuild(
        text: String,
        isDark: Boolean,
        strikethrough: Boolean,
        primaryColor: Color,
        baseTextColor: Color,
        ink: MessageInk?,
        fileLinkHandler: FileLinkHandler,
        externalOpener: DesktopExternalUrlOpener,
        onBlockedLink: (String, String) -> Unit,
    ): DesktopRichText {
        // Links embed callbacks; only cache pure text without links so no closure ever leaks across chats.
        val hasPotentialLink = text.contains("](") || text.contains("http://", true) ||
            text.contains("https://", true) || text.contains("file://", true) ||
            text.contains("conversation://", true) || text.contains("<a ", true)
        if (hasPotentialLink) {
            return buildDesktopRichText(
                text = text,
                isDark = isDark,
                strikethrough = strikethrough,
                primaryColor = primaryColor,
                baseTextColor = baseTextColor,
                ink = ink,
                fileLinkHandler = fileLinkHandler,
                externalOpener = externalOpener,
                onBlockedLink = onBlockedLink,
            )
        }
        val key = Key(text, isDark, strikethrough, primaryColor.value, baseTextColor.value, ink)
        cache.get(key)?.let { return it }
        return buildDesktopRichText(
            text = text,
            isDark = isDark,
            strikethrough = strikethrough,
            primaryColor = primaryColor,
            baseTextColor = baseTextColor,
            ink = ink,
            fileLinkHandler = fileLinkHandler,
            externalOpener = externalOpener,
            onBlockedLink = onBlockedLink,
        ).also { cache.put(key, it) }
    }

    fun trim(fraction: Float) {
        cache.trimToSize((MAX_BYTES * fraction).toInt())
    }

    fun clear() {
        cache.evictAll()
    }
}

@Composable
internal fun DesktopFormattedInlineText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    strikethrough: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val ink = messageInk()
    val isDark = colors.surface.luminance() < 0.5f
    val fileLinkHandler = LocalFileLinkHandler.current
    val externalOpener = LocalDesktopExternalUrlOpener.current
    val onBlocked = LocalDesktopBlockedLinkObserver.current
    val resolvedColor = when {
        color != Color.Unspecified -> color
        style.color != Color.Unspecified -> style.color
        else -> ink?.body ?: colors.onSurface
    }
    val rich = remember(text, isDark, strikethrough, colors.primary, resolvedColor, ink, fileLinkHandler, externalOpener) {
        DesktopMarkdownTextCache.getOrBuild(
            text = text,
            isDark = isDark,
            strikethrough = strikethrough,
            primaryColor = colors.primary,
            baseTextColor = resolvedColor,
            ink = ink,
            fileLinkHandler = fileLinkHandler,
            externalOpener = externalOpener,
            onBlockedLink = onBlocked,
        )
    }
    Text(
        text = rich.annotated,
        inlineContent = rich.inlineContent,
        style = style.copy(color = resolvedColor, textDirection = TextDirection.Content),
        modifier = modifier,
    )
}

internal fun buildDesktopRichText(
    text: String,
    isDark: Boolean,
    strikethrough: Boolean,
    primaryColor: Color,
    baseTextColor: Color,
    ink: MessageInk?,
    fileLinkHandler: FileLinkHandler,
    externalOpener: DesktopExternalUrlOpener,
    onBlockedLink: (String, String) -> Unit = { _, _ -> },
): DesktopRichText {
    val cleanInput = BR_REGEX.replace(text, "\n")
    val inlineContent = LinkedHashMap<String, InlineTextContent>()
    val annotated = buildAnnotatedString {
        if (strikethrough) {
            pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
        }
        appendInlineSegment(
            builder = this,
            segment = cleanInput,
            inlineContent = inlineContent,
            isDark = isDark,
            primaryColor = primaryColor,
            baseTextColor = baseTextColor,
            ink = ink,
            fileLinkHandler = fileLinkHandler,
            externalOpener = externalOpener,
            onBlockedLink = onBlockedLink,
            depth = 0,
        )
        if (strikethrough) pop()
    }
    return DesktopRichText(annotated, inlineContent)
}

private fun appendInlineSegment(
    builder: AnnotatedString.Builder,
    segment: String,
    inlineContent: MutableMap<String, InlineTextContent>,
    isDark: Boolean,
    primaryColor: Color,
    baseTextColor: Color,
    ink: MessageInk?,
    fileLinkHandler: FileLinkHandler,
    externalOpener: DesktopExternalUrlOpener,
    onBlockedLink: (String, String) -> Unit,
    depth: Int,
) {
    if (depth > 8 || segment.isEmpty()) {
        builder.append(segment)
        return
    }
    val matcher = INLINE_MARKDOWN_PATTERN.matcher(segment)
    var lastEnd = 0
    val inlineCodeBg = ink?.inlineFill ?: if (isDark) Color(0x26FFFFFF) else Color(0x14000000)
    val inlineCodeFg = ink?.inlineText ?: primaryColor
    val linkStyles = TextLinkStyles(
        style = SpanStyle(
            color = primaryColor,
            textDecoration = TextDecoration.Underline,
            fontWeight = FontWeight.Medium,
        )
    )

    while (matcher.find()) {
        if (matcher.start() > lastEnd) {
            builder.append(segment.substring(lastEnd, matcher.start()))
        }
        when {
            // 1. Markdown Link [title](url)
            matcher.group(1) != null -> {
                val rawTitle = matcher.group(2).orEmpty()
                val rawUrl = matcher.group(3).orEmpty()
                appendSafeLink(
                    builder = builder,
                    rawTitle = rawTitle,
                    rawUrl = rawUrl,
                    linkStyles = linkStyles,
                    fileLinkHandler = fileLinkHandler,
                    externalOpener = externalOpener,
                    onBlockedLink = onBlockedLink,
                    fallbackRaw = matcher.group(0),
                )
            }
            // 4. HTML Link <a href="url">title</a>
            matcher.group(4) != null -> {
                val rawUrl = matcher.group(5).orEmpty()
                val rawTitle = INLINE_TAG_STRIP_REGEX.replace(matcher.group(6).orEmpty(), "")
                appendSafeLink(
                    builder = builder,
                    rawTitle = rawTitle,
                    rawUrl = rawUrl,
                    linkStyles = linkStyles,
                    fileLinkHandler = fileLinkHandler,
                    externalOpener = externalOpener,
                    onBlockedLink = onBlockedLink,
                    fallbackRaw = matcher.group(0),
                )
            }
            // 7. Bare file:///...
            matcher.group(7) != null -> {
                val fileUrl = matcher.group(7).orEmpty()
                appendSafeLink(
                    builder = builder,
                    rawTitle = "",
                    rawUrl = fileUrl,
                    linkStyles = linkStyles,
                    fileLinkHandler = fileLinkHandler,
                    externalOpener = externalOpener,
                    onBlockedLink = onBlockedLink,
                    fallbackRaw = fileUrl,
                )
            }
            // 8. Bare conversation://...
            matcher.group(8) != null -> {
                val convUrl = matcher.group(8).orEmpty()
                appendSafeLink(
                    builder = builder,
                    rawTitle = convUrl.removePrefix("conversation://"),
                    rawUrl = convUrl,
                    linkStyles = linkStyles,
                    fileLinkHandler = fileLinkHandler,
                    externalOpener = externalOpener,
                    onBlockedLink = onBlockedLink,
                    fallbackRaw = convUrl,
                )
            }
            // 9 / 11. Inline code (`code` or <code>code</code>)
            matcher.group(9) != null || matcher.group(11) != null -> {
                val codeText = matcher.group(10) ?: matcher.group(12) ?: ""
                val swatch = parseHexOrRgbColor(codeText)
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = ChatMono,
                        color = inlineCodeFg,
                        background = inlineCodeBg,
                        fontSize = 13.sp,
                    )
                )
                if (swatch != null) {
                    val id = "swatch_${inlineContent.size}"
                    inlineContent[id] = InlineTextContent(
                        Placeholder(13.sp, 13.sp, PlaceholderVerticalAlign.TextCenter)
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(0.75.dp, Color.Gray.copy(alpha = 0.5f), CircleShape)
                        )
                    }
                    builder.append(" ")
                    builder.appendInlineContent(id, "●")
                    builder.append(" ")
                }
                builder.append(codeText)
                builder.pop()
            }
            // 13 / 15. Inline math ($formula$ or \(formula\))
            matcher.group(13) != null || matcher.group(15) != null -> {
                val latex = matcher.group(14) ?: matcher.group(16) ?: ""
                appendDesktopInlineMath(
                    builder = builder,
                    rawLatex = latex,
                    isDark = isDark,
                    baseColor = baseTextColor,
                    inlineBg = inlineCodeBg.copy(alpha = inlineCodeBg.alpha * 0.65f),
                )
            }
            // 17 / 19. Bold-Italic
            matcher.group(17) != null || matcher.group(19) != null -> {
                val inner = matcher.group(18) ?: matcher.group(20) ?: ""
                builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
                appendInlineSegment(builder, inner, inlineContent, isDark, primaryColor, baseTextColor, ink, fileLinkHandler, externalOpener, onBlockedLink, depth + 1)
                builder.pop()
            }
            // 21 / 23 / 25 / 27. Bold
            matcher.group(21) != null || matcher.group(23) != null || matcher.group(25) != null || matcher.group(27) != null -> {
                val inner = matcher.group(22) ?: matcher.group(24) ?: matcher.group(26) ?: matcher.group(28) ?: ""
                builder.pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink?.strong ?: baseTextColor))
                appendInlineSegment(builder, inner, inlineContent, isDark, primaryColor, baseTextColor, ink, fileLinkHandler, externalOpener, onBlockedLink, depth + 1)
                builder.pop()
            }
            // 29 / 31 / 33 / 35. Strikethrough
            matcher.group(29) != null || matcher.group(31) != null || matcher.group(33) != null || matcher.group(35) != null -> {
                val inner = matcher.group(30) ?: matcher.group(32) ?: matcher.group(34) ?: matcher.group(36) ?: ""
                builder.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                appendInlineSegment(builder, inner, inlineContent, isDark, primaryColor, baseTextColor, ink, fileLinkHandler, externalOpener, onBlockedLink, depth + 1)
                builder.pop()
            }
            // 37. Underline
            matcher.group(37) != null -> {
                val inner = matcher.group(38).orEmpty()
                builder.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                appendInlineSegment(builder, inner, inlineContent, isDark, primaryColor, baseTextColor, ink, fileLinkHandler, externalOpener, onBlockedLink, depth + 1)
                builder.pop()
            }
            // 39 / 41 / 43 / 45. Italic
            matcher.group(39) != null || matcher.group(41) != null || matcher.group(43) != null || matcher.group(45) != null -> {
                val inner = matcher.group(40) ?: matcher.group(42) ?: matcher.group(44) ?: matcher.group(46) ?: ""
                builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                appendInlineSegment(builder, inner, inlineContent, isDark, primaryColor, baseTextColor, ink, fileLinkHandler, externalOpener, onBlockedLink, depth + 1)
                builder.pop()
            }
            // 47. <kbd>
            matcher.group(47) != null -> {
                val key = matcher.group(48).orEmpty()
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = ChatMono,
                        fontWeight = FontWeight.SemiBold,
                        background = inlineCodeBg,
                        fontSize = 12.sp,
                    )
                )
                builder.append(" $key ")
                builder.pop()
            }
            // Bare http(s) URL (non-capturing branch)
            else -> {
                val rawMatch = matcher.group(0).orEmpty()
                val (cleanUrl, trailing) = splitBareUrlTrailing(rawMatch)
                if (cleanUrl.substringAfter("://", "").isNotEmpty()) {
                    appendSafeLink(
                        builder = builder,
                        rawTitle = cleanUrl,
                        rawUrl = cleanUrl,
                        linkStyles = linkStyles,
                        fileLinkHandler = fileLinkHandler,
                        externalOpener = externalOpener,
                        onBlockedLink = onBlockedLink,
                        fallbackRaw = cleanUrl,
                    )
                    if (trailing.isNotEmpty()) builder.append(trailing)
                } else {
                    builder.append(rawMatch)
                }
            }
        }
        lastEnd = matcher.end()
    }
    if (lastEnd < segment.length) {
        builder.append(segment.substring(lastEnd))
    }
}

private fun appendSafeLink(
    builder: AnnotatedString.Builder,
    rawTitle: String,
    rawUrl: String,
    linkStyles: TextLinkStyles,
    fileLinkHandler: FileLinkHandler,
    externalOpener: DesktopExternalUrlOpener,
    onBlockedLink: (String, String) -> Unit,
    fallbackRaw: String,
) {
    val classified = SafeLinkPolicy.classify(rawUrl)
    when (classified.kind) {
        SafeLinkPolicy.LinkKind.WEB -> {
            val label = SafeLinkPolicy.sanitizeDisplayLabel(rawTitle).ifBlank { classified.target }
            builder.pushLink(
                LinkAnnotation.Clickable(
                    tag = "web",
                    styles = linkStyles,
                    linkInteractionListener = {
                        if (!externalOpener.open(classified.target)) {
                            onBlockedLink(classified.target, "Could not open external browser")
                        }
                    },
                )
            )
            builder.append(label)
            builder.pop()
        }
        SafeLinkPolicy.LinkKind.FILE -> {
            val label = SafeLinkPolicy.safeFileDisplayLabel(rawTitle, classified.target)
            builder.pushLink(
                LinkAnnotation.Clickable(
                    tag = "file",
                    styles = linkStyles,
                    linkInteractionListener = {
                        fileLinkHandler.onOpenFile(classified.target)
                    },
                )
            )
            builder.append(label)
            builder.pop()
        }
        SafeLinkPolicy.LinkKind.CONVERSATION -> {
            val label = SafeLinkPolicy.sanitizeDisplayLabel(rawTitle).ifBlank { classified.target }
            builder.pushLink(
                LinkAnnotation.Clickable(
                    tag = "conversation",
                    styles = linkStyles,
                    linkInteractionListener = {
                        fileLinkHandler.onOpenConversation(classified.target)
                    },
                )
            )
            builder.append(label)
            builder.pop()
        }
        SafeLinkPolicy.LinkKind.BLOCKED -> {
            // Never attach a clickable link for blocked schemes/URLs; keep inert text only.
            builder.append(SafeLinkPolicy.sanitizeDisplayLabel(fallbackRaw))
        }
    }
}
