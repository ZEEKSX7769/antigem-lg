package ai.antigem.ui.components

import ai.antigem.data.clipboard.SafeClipboard
import ai.antigem.ui.components.feedselect.FeedBlock
import ai.antigem.ui.components.feedselect.LocalFeedItem
import ai.antigem.ui.components.feedselect.isInFeedSelection
import ai.antigem.ui.components.feedselect.rememberFeedText
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.horizontalScroll
import ai.antigem.theme.isAppInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import android.util.Log
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.*
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.viewinterop.AndroidView
import ru.noties.jlatexmath.JLatexMathDrawable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.material.icons.filled.BrokenImage
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import ai.antigem.data.remote.HubMediaResolver
import ai.antigem.theme.ClaudeTerracotta
import ai.antigem.theme.LocalChatType
import ai.antigem.theme.ChatMono
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Error2
import top.yukonga.miuix.kmp.icon.symbol.Feedback2
import top.yukonga.miuix.kmp.icon.symbol.Info as AlertInfo
import top.yukonga.miuix.kmp.icon.symbol.QuickNotes
import top.yukonga.miuix.kmp.icon.symbol.Report as AlertReport
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleBorder
import ai.antigem.theme.ThemeManager
import ai.antigem.theme.GeminiBlue
import ai.antigem.theme.QuotaGreen
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.delay
import java.util.regex.Pattern
import ai.antigem.i18n.L

@Composable
fun MarkdownBlockView(
    block: MarkdownBlock,
    modifier: Modifier = Modifier,
    onApproveTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onRejectTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onTerminateTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onSubmitChoices: ((ai.antigem.domain.model.ToolCall, List<ai.antigem.data.remote.dto.AskQuestionResponseItemDto>, String) -> Unit)? = null,
    onSkipChoices: ((ai.antigem.domain.model.ToolCall, List<ai.antigem.data.remote.dto.AskQuestionResponseItemDto>) -> Unit)? = null
) {
    val ink = messageInk()
    val modifier = if (ink != null && block.continuation > 0)
        modifier.padding(start = (block.continuation * 14).dp) else modifier
    when (block) {
        is MarkdownBlock.AgentThought -> {
            ThinkingAccordion(
                thoughtText = block.thought,
                durationMs = block.durationMs,
                isStreaming = block.isStreaming,
                modifier = modifier.blockMargin(4.dp)
            )
        }
        is MarkdownBlock.AgentTool -> {
            AgentToolCallCard(
                toolCall = block.toolCall,
                onApprove = onApproveTool,
                onReject = onRejectTool,
                onTerminate = onTerminateTool,
                onSubmitChoices = onSubmitChoices,
                onSkipChoices = onSkipChoices,
                modifier = modifier
            )
        }
        is MarkdownBlock.AgentError -> {
            AgentErrorCard(error = block, modifier = modifier)
        }
        is MarkdownBlock.InteractiveUi -> {
            InteractiveUiView(
                htmlCode = block.htmlCode,
                title = block.title,
                files = block.files,
                entry = block.entry,
                sitePath = block.sitePath,
                complete = block.complete,
                modifier = modifier
            )
        }
        is MarkdownBlock.Math -> {
            NativeMathView(latex = block.latex, isDisplay = block.isDisplay, modifier = modifier)
        }
        is MarkdownBlock.Mermaid -> {
            MermaidDiagramView(code = block.code, modifier = modifier)
        }
        is MarkdownBlock.MemoryChip -> {
            MemoryChipView(body = block.body, complete = block.complete, modifier = modifier)
        }
        is MarkdownBlock.Pronunciation -> {
            PronunciationCardView(
                word = block.word,
                respelling = block.respelling,
                language = block.language,
                complete = block.complete,
                modifier = modifier
            )
        }
        is MarkdownBlock.Stem -> {
            StemBlockView(kind = block.kind, code = block.code, modifier = modifier, complete = block.complete)
        }
        is MarkdownBlock.Code -> {
            CodeBlock(code = block.code, language = block.language, modifier = modifier)
        }
        is MarkdownBlock.Table -> {
            MarkdownTableView(table = block, modifier = modifier)
        }
        is MarkdownBlock.Image -> {
            MarkdownImageView(image = block, modifier = modifier)
        }
        is MarkdownBlock.Video -> {
            MarkdownVideoView(video = block, modifier = modifier)
        }
        is MarkdownBlock.YouTubeVideo -> {
            YouTubeVideoView(video = block, modifier = modifier)
        }
        is MarkdownBlock.Details -> {
            MarkdownDetailsView(details = block, modifier = modifier)
        }
        is MarkdownBlock.Header -> {
            val (fontSize, topPad, bottomPad) = when (block.level) {
                1 -> Triple(20.sp, 10.dp, 5.dp)
                2 -> Triple(17.5.sp, 9.dp, 4.dp)
                3 -> Triple(15.5.sp, 8.dp, 4.dp)
                4 -> Triple(14.sp, 7.dp, 3.dp)
                5 -> Triple(13.sp, 6.dp, 2.dp)
                else -> Triple(12.5.sp, 5.dp, 2.dp)
            }
            FormattedInlineText(
                text = block.text,
                feedPart = 0L,
                style = LocalChatType.current?.heading(block.level)?.copy(color = ink?.strong ?: MaterialTheme.colorScheme.onSurface) ?: TextStyle(
                    fontSize = fontSize,
                    fontWeight = FontWeight.Bold,
                    color = if (block.level <= 3) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                ),
                // TalkBack can jump from heading to heading
                modifier = (if (ink == null) modifier.padding(top = topPad, bottom = bottomPad) else modifier).semantics { heading() }
            )
        }
        is MarkdownBlock.Bullet -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .blockMargin(2.dp)
                    .padding(start = (block.indent * 14).dp),
                verticalAlignment = Alignment.Top
            ) {
                val bulletFeed = rememberFeedText(0L, join = "")
                Text(
                    text = if (block.indent == 0) "• " else "◦ ",
                    fontWeight = FontWeight.Bold,
                    color = if (ink != null) Color.Transparent else ClaudeTerracotta,
                    style = LocalChatType.current?.body ?: TextStyle(
                        fontSize = 14.sp, lineHeight = 21.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    onTextLayout = { bulletFeed?.onTextLayout?.invoke(it) },
                    // the marker is no stop of its own for TalkBack ("bullet"); the item's text is
                    modifier = Modifier.markerReveal(1L)
                        .then(if (ink != null) Modifier.bullet(ink, block.indent) else Modifier)
                        .clearAndSetSemantics { }.then(bulletFeed?.modifier ?: Modifier)
                )
                FormattedInlineText(
                    text = block.text,
                    modifier = Modifier.weight(1f),
                    feedPart = 1L,
                    feedJoin = ""
                )
            }
        }
        is MarkdownBlock.Numbered -> if (rememberTalkBackOn()) {
            // TalkBack: one Text, so one stop ("1. First item") that keeps the text's links and reading by line (the
            // Row below left the number and the text as extra stops). Without TalkBack it is drawn as before.
            NumberedItemOneText(block, modifier)
        } else {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .then(if (ink == null) Modifier.padding(2.dp) else Modifier.padding(start = (block.indent * 14).dp))
                    // other accessibility services (Switch / Voice Access): the number with the item's text as one item
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.Top
            ) {
                val numFeed = rememberFeedText(0L, join = "")
                Text(
                    text = "${block.number} ",
                    fontWeight = if (ink == null) FontWeight.Bold else FontWeight.Medium,
                    color = ink?.marker ?: ClaudeTerracotta,
                    style = LocalChatType.current?.body ?: TextStyle(
                        fontSize = 13.5.sp, lineHeight = 21.sp,
                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                        lineHeightStyle = LineHeightStyle(
                            alignment = LineHeightStyle.Alignment.Center,
                            trim = LineHeightStyle.Trim.None
                        )
                    ),
                    onTextLayout = { numFeed?.onTextLayout?.invoke(it) },
                    modifier = Modifier.markerReveal(1L)
                        .then(if (ink != null) Modifier.padding(end = 6.dp)
                            .widthIn(min = maxOf(18, (block.number.length - 1) * 9 + 6).dp) else Modifier)
                        .then(numFeed?.modifier ?: Modifier)
                )
                FormattedInlineText(
                    text = block.text,
                    modifier = Modifier.weight(1f),
                    feedPart = 1L,
                    feedJoin = ""
                )
            }
        }
        is MarkdownBlock.Task -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .then(if (ink == null) Modifier.padding(2.dp) else Modifier.padding(start = (block.indent * 14).dp)),
                verticalAlignment = Alignment.Top
            ) {
                if (ink != null) TaskMarker(block.isChecked, ink) else Icon(
                    imageVector = if (block.isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (block.isChecked) QuotaGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    // the box is no stop of its own for TalkBack: the item's text says done / not done
                    modifier = Modifier
                        .padding(top = 1.5.dp, end = 6.dp)
                        .size(17.dp)
                        .clearAndSetSemantics { }
                )
                // one TalkBack stop: the item's text, then "Completed" / "Incomplete" (a Row merging the box and the
                // text left both as extra stops)
                FormattedInlineText(
                    text = block.text,
                    isStrikethrough = block.isChecked,
                    feedPart = 0L,
                    modifier = Modifier
                        .weight(1f)
                        .semantics {
                            stateDescription = if (block.isChecked) L.components.markdown.completed else L.components.markdown.incomplete
                        }
                )
            }
        }
        is MarkdownBlock.Alert -> {
            MarkdownAlertView(
                alert = block,
                modifier = modifier
            )
        }

        is MarkdownBlock.Blockquote -> if (ink != null) {
            FormattedInlineText(
                text = block.text, style = inlineBodyStyle().copy(color = ink.quote), feedPart = 0L,
                modifier = modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(3.dp, 10.dp, 10.dp, 3.dp))
                    .background(ink.quoteFill)
                    .drawBehind {
                        val width = 2.5.dp.toPx()
                        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                        drawRect(ink.rail, Offset(x, 0f), Size(width, size.height))
                    }
                    .padding(start = 13.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            )
        } else {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .blockMargin(5.dp),
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            ) {
                Row(modifier = Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(4.dp)
                            .background(ClaudeTerracotta)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    FormattedInlineText(
                        text = block.text,
                        modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                        feedPart = 0L
                    )
                }
            }
        }
        is MarkdownBlock.HorizontalRule -> {
            HorizontalDivider(
                modifier = modifier.blockMargin(8.dp),
                thickness = 1.dp,
                color = ink?.rule ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)
            )
        }
        is MarkdownBlock.Paragraph -> {
            FormattedInlineText(
                text = if (ink != null && block.indent > 0) block.text.trimStart() else block.text,
                modifier = modifier.blockMargin(3.dp),
                feedPart = 0L
            )
        }
    }
}

/**
 * A numbered list item while TalkBack is on: the number and the item's text in ONE Text, so TalkBack has one stop that
 * keeps the text's links, selection and reading by line. Looks like the two-part Row (the number in its own column,
 * wrapped lines and lines after a <br> starting under the text), except that the number goes with the text's direction
 * (an Arabic item in an English app has its number on the right).
 */
@Composable
private fun NumberedItemOneText(block: MarkdownBlock.Numbered, modifier: Modifier) {
    val isDark = isAppInDarkTheme()
    val density = LocalDensity.current
    val fileLinkHandler = LocalFileLinkHandler.current
    val ink = messageInk()
    val body = remember(ink, block.text, isDark, density, fileLinkHandler, ThemeManager.colors) {
        MarkdownTextCache.styled(block.text, false, isDark, density, fileLinkHandler, ink)
    }
    val markerSize = LocalChatType.current?.body?.fontSize ?: 13.5.sp
    val style = inlineBodyStyle()
    val prefix = "${block.number} "
    val textMeasurer = rememberTextMeasurer()
    // the number's width: the text's wrapped lines start there
    val indent = remember(prefix, density, textMeasurer, style, markerSize) {
        val width = textMeasurer.measure(
            AnnotatedString(prefix),
            style = style.merge(TextStyle(fontWeight = FontWeight.Bold, fontSize = markerSize))
        ).size.width
        with(density) { width.toSp() }
    }
    val text = remember(body.annotatedString, prefix, indent, markerSize, ink, ClaudeTerracotta) {
        val all = body.annotatedString
        // a <br> starts a new paragraph, whose first line would start under the number: the text after the first one
        // is its own paragraph indented throughout (the first line break becomes that paragraph boundary)
        val br = all.text.indexOf('\n')
        buildAnnotatedString {
            withStyle(ParagraphStyle(textIndent = TextIndent(firstLine = 0.sp, restLine = indent))) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = ink?.marker ?: ClaudeTerracotta, fontSize = markerSize)) {
                    append(prefix)
                }
                append(if (br < 0) all else all.subSequence(0, br))
            }
            if (br >= 0 && br + 1 < all.length) {
                withStyle(ParagraphStyle(textIndent = TextIndent(firstLine = indent, restLine = indent))) {
                    append(all.subSequence(br + 1, all.length))
                }
            }
        }
    }
    val feedText = rememberFeedText(1L)
    Text(
        text = text,
        inlineContent = body.inlineContent,
        style = style,
        onTextLayout = { feedText?.onTextLayout?.invoke(it) },
        modifier = modifier
            .fillMaxWidth()
            .then(if (ink == null) Modifier.padding(2.dp) else Modifier.padding(start = (block.indent * 14).dp))
            .then(feedText?.modifier ?: Modifier)
    )
}

private data class AlertStyle(
    val accentColor: Color,
    val lightBg: Color,
    val darkBg: Color,
    val defaultTitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun MarkdownAlertView(
    alert: MarkdownBlock.Alert,
    modifier: Modifier = Modifier
) {
    val isDark = isAppInDarkTheme()
    val style = when (alert.type) {
        AlertType.NOTE -> AlertStyle(
            accentColor = ai.antigem.theme.AppColors.info,
            lightBg = ai.antigem.theme.AppColors.infoContainer,
            darkBg = ai.antigem.theme.AppColors.info.copy(alpha = 0.13f),
            defaultTitle = L.components.markdown.note,
            icon = Icons.Outlined.Info
        )
        AlertType.TIP -> AlertStyle(
            accentColor = ai.antigem.theme.AppColors.success,
            lightBg = ai.antigem.theme.AppColors.successContainer,
            darkBg = ai.antigem.theme.AppColors.success.copy(alpha = 0.13f),
            defaultTitle = L.components.markdown.tip,
            icon = Icons.Outlined.Lightbulb
        )
        AlertType.IMPORTANT -> AlertStyle(
            accentColor = ai.antigem.theme.AppColors.accentAlt,
            lightBg = ai.antigem.theme.AppColors.fill,
            darkBg = ai.antigem.theme.AppColors.accentAlt.copy(alpha = 0.13f),
            defaultTitle = L.components.markdown.important,
            icon = Icons.Outlined.PriorityHigh
        )
        AlertType.WARNING -> AlertStyle(
            accentColor = ai.antigem.theme.AppColors.warning,
            lightBg = ai.antigem.theme.AppColors.warningContainer,
            darkBg = ai.antigem.theme.AppColors.warning.copy(alpha = 0.13f),
            defaultTitle = L.components.markdown.warning,
            icon = Icons.Outlined.Warning
        )
        AlertType.CAUTION -> AlertStyle(
            accentColor = ai.antigem.theme.AppColors.danger,
            lightBg = ai.antigem.theme.AppColors.dangerContainer,
            darkBg = ai.antigem.theme.AppColors.danger.copy(alpha = 0.13f),
            defaultTitle = L.components.markdown.caution,
            icon = Icons.Outlined.Report
        )
    }

    val displayTitle = alert.title ?: style.defaultTitle

    val ink = messageInk()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(5.dp),
        shape = RoundedCornerShape(if (ink == null) 8.dp else 12.dp),
        color = if (ink != null) style.accentColor.copy(alpha = if (ink.dark) .10f else .055f)
            else if (isDark) style.darkBg else style.lightBg,
        border = if (ink == null) BorderStroke(1.dp, style.accentColor.copy(alpha = if (isDark) .35f else .25f))
            else BorderStroke(.5.dp, style.accentColor.copy(alpha = .20f))
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            if (ink == null) Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(4.dp)
                    .background(style.accentColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(if (ink != null) Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                        else Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = when {
                        alert.text.isBlank() -> 0.dp
                        ink == null -> 4.dp
                        else -> 6.dp
                    })
                ) {
                    if (ink != null) {
                        val symbol = when (alert.type) {
                            AlertType.NOTE -> MiuixIcons.Symbol.AlertInfo
                            AlertType.TIP -> MiuixIcons.Symbol.QuickNotes
                            AlertType.IMPORTANT -> MiuixIcons.Symbol.Feedback2
                            AlertType.WARNING -> MiuixIcons.Symbol.Error2
                            AlertType.CAUTION -> MiuixIcons.Symbol.AlertReport
                        }
                        Icon(rememberSymbolPainter(symbol), null, Modifier.size(15.dp), tint = style.accentColor)
                    } else Icon(
                        imageVector = style.icon,
                        // the title next to it says it (it was read twice)
                        contentDescription = null,
                        tint = style.accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val titleFeed = rememberFeedText(0L)
                    val titleReveal = rememberAnswerReveal(AnnotatedString(displayTitle), 0L)
                    Text(
                        text = displayTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (ink != null) 13.5.sp else 13.sp,
                        color = style.accentColor,
                        letterSpacing = 0.3.sp,
                        onTextLayout = { titleFeed?.onTextLayout?.invoke(it); titleReveal?.layout(it) },
                        modifier = Modifier.semantics { heading() }.then(titleReveal?.modifier ?: Modifier).then(titleFeed?.modifier ?: Modifier)
                    )
                }

                if (alert.text.isNotBlank()) {
                    FormattedInlineText(
                        text = alert.text,
                        modifier = Modifier.fillMaxWidth(),
                        feedPart = 1L
                    )
                }
            }
        }
    }
}



@Composable
fun MarkdownContent(
    content: String,
    toolCalls: List<ai.antigem.domain.model.ToolCall> = emptyList(),
    modifier: Modifier = Modifier,
    onApproveTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onRejectTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onTerminateTool: ((ai.antigem.domain.model.ToolCall) -> Unit)? = null,
    onSubmitChoices: ((ai.antigem.domain.model.ToolCall, List<ai.antigem.data.remote.dto.AskQuestionResponseItemDto>, String) -> Unit)? = null,
    onSkipChoices: ((ai.antigem.domain.model.ToolCall, List<ai.antigem.data.remote.dto.AskQuestionResponseItemDto>) -> Unit)? = null
) {
    val t0 = System.nanoTime()
    val blocks = remember(content, toolCalls) {
        val bStart = System.nanoTime()
        val parsed = parseMarkdownBlocks(content, toolCalls)
        val bDt = (System.nanoTime() - bStart) / 1_000_000.0
        Log.d("PERF_TRACE", "  🔨 [Markdown Parse] len=${content.length}, blocks=${parsed.size}, took=${"%.2f".format(bDt)}ms")
        parsed
    }

    SideEffect {
        val dt = (System.nanoTime() - t0) / 1_000_000.0
        if (dt > 1.0) {
            Log.w("PERF_TRACE", "  📦 [MarkdownContent Comp] len=${content.length}, blocks=${blocks.size}, took=${"%.2f".format(dt)}ms")
        }
    }

    val inFeed = isInFeedSelection()
    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEachIndexed { index, block ->
            if (index > 0 && LocalChatType.current != null) {
                Spacer(Modifier.height(blockGap(blocks[index - 1], block)))
            }
            val blockView: @Composable () -> Unit = {
                MarkdownBlockView(
                    block = block,
                    onApproveTool = onApproveTool,
                    onRejectTool = onRejectTool,
                    onTerminateTool = onTerminateTool,
                    onSubmitChoices = onSubmitChoices,
                    onSkipChoices = onSkipChoices
                )
            }
            if (inFeed) {
                // the chat's text selection: text, code and details blocks flow together; a tool card is an island of
                // its own; thinking, media and the rest take no part
                when {
                    block.isFeedText -> FeedBlock(index) { blockView() }
                    block is MarkdownBlock.AgentTool -> FeedBlock(index, island = true) { blockView() }
                    else -> CompositionLocalProvider(LocalFeedItem provides null) { blockView() }
                }
            } else {
                // only text blocks join a selection container around this content (see isSelectableText)
                if (block.isSelectableText) blockView() else DisableSelection { blockView() }
            }
        }
    }
}

/** Built formulas by exact LaTeX, colour and size (a hash key could hand one formula's drawing to another). */
private val mathDrawableCache = android.util.LruCache<String, JLatexMathDrawable>(150)

/**
 * 100% Native Android Canvas JLaTeXMath Renderer:
 * Renders limits, integrals, fractions, matrices, square roots, and complex LaTeX formulas
 * directly to native Android Canvas with zero WebViews, 120 FPS performance, and 0ms latency.
 */
@Composable
fun NativeMathView(
    latex: String,
    isDisplay: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isDark = isAppInDarkTheme()
    val textColor = if (isDark) android.graphics.Color.parseColor("#ECECF1") else android.graphics.Color.parseColor("#1A1A1A")
    val density = LocalDensity.current
    val textSizePx = with(density) { (if (isDisplay) 18.sp else 15.sp).toPx() }

    val cleanLatex = remember(latex) {
        latex.trim()
            .removePrefix("$$").removeSuffix("$$")
            .removePrefix("\\[").removeSuffix("\\]")
            .removePrefix("$").removeSuffix("$")
            .trim()
    }
    // \ce{...} / \pu{...} chemistry rewritten into plain LaTeX (Settings → STEM & diagrams → Chemical equations)
    val chemOn = ai.antigem.data.render.RenderComponent.CHEM in ai.antigem.data.render.RenderBundle.active.collectAsState().value
    val texLatex = remember(cleanLatex, chemOn) {
        if (chemOn) ai.antigem.data.render.ChemNotation.expand(cleanLatex) else cleanLatex
    }
    val isChem = texLatex != cleanLatex

    val cacheKey = remember(texLatex, textColor, textSizePx) { "$textColor|${textSizePx.toInt()}|$texLatex" }
    val jLatexDrawable = remember(texLatex, textColor, textSizePx, isDark) {
        mathDrawableCache.get(cacheKey) ?: run {
            // Throwable, not Exception: a recursive \newcommand overflows the stack (StackOverflowError is an Error);
            // the formula then shows as text instead of crashing the app each time the chat opens
            val built = if (latexTooHeavy(texLatex)) null else try {
                // First attempt: Colorized LaTeX formula with syntax highlighting (chemistry stays one colour)
                val colorizedLatex = if (isChem) texLatex else colorizeLatexEquation(texLatex, isDark)
                JLatexMathDrawable.builder(colorizedLatex)
                    .textSize(textSizePx)
                    .color(textColor)
                    .background(android.graphics.Color.TRANSPARENT)
                    .build()
            } catch (_: Throwable) {
                try {
                    // Fallback: Standard monochrome native LaTeX
                    JLatexMathDrawable.builder(texLatex)
                        .textSize(textSizePx)
                        .color(textColor)
                        .background(android.graphics.Color.TRANSPARENT)
                        .build()
                } catch (_: Throwable) {
                    null
                }
            }
            if (built != null) {
                mathDrawableCache.put(cacheKey, built)
            }
            built
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(4.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = if (isDisplay) Alignment.Center else Alignment.CenterStart
        ) {
            if (jLatexDrawable != null) {
                AndroidView(
                    factory = { ctx ->
                        ImageView(ctx).apply {
                            adjustViewBounds = true
                            setImageDrawable(jLatexDrawable)
                        }
                    },
                    update = { view ->
                        view.setImageDrawable(jLatexDrawable)
                    },
                    // the formula is a picture: TalkBack reads its LaTeX source
                    modifier = Modifier.semantics { contentDescription = cleanLatex }
                )
            } else {
                // High-performance typographic fallback if LaTeX formula syntax contains custom non-standard commands
                Text(
                    text = formatLatexToNativeMath(cleanLatex),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Medium,
                    fontSize = if (isDisplay) 16.5.sp else 14.5.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/**
 * Interactive Mermaid Diagram Renderer:
 * Supports Flowcharts, Sequence Diagrams, Class Diagrams, State Diagrams, ER diagrams, Mindmaps, Git graphs.
 * Features Diagram / Code tabs and copy support.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MermaidDiagramView(
    code: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isAppInDarkTheme()
    var selectedTab by remember { mutableStateOf(0) } // 0 = Diagram, 1 = Code
    var isCopied by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2500)
            isCopied = false
        }
    }

    // the diagram source as a JS string literal: it goes into the page as text (textContent), never as HTML, so a
    // block with </div><script>… in it can't run anything. "<" is escaped too, so no "</script>" ends the script early.
    val safeCode = remember(code) {
        org.json.JSONObject.quote(code.trim()).replace("<", "\\u003c")
    }

    val mermaidTheme = if (isDark) "dark" else "default"
    // the bundled copy when installed and switched on (Settings → STEM & diagrams), else the CDN
    remember { ai.antigem.data.render.RenderBundle.init(context) }
    val renderActive by ai.antigem.data.render.RenderBundle.active.collectAsState()
    val mermaidSrc = if (ai.antigem.data.render.RenderComponent.MERMAID in renderActive)
        "${ai.antigem.data.render.RenderBundle.BASE_URL}mermaid/mermaid.min.js"
    else ai.antigem.data.render.RenderBundle.MERMAID_CDN
    val htmlContent = remember(safeCode, mermaidTheme, mermaidSrc) {
        """
        <!DOCTYPE html>
        <html>
        <head>
            <meta name="viewport" content="width=device-width, initial-scale=1.0, minimum-scale=0.1, maximum-scale=5.0, user-scalable=yes">
            <script src="$mermaidSrc"></script>
            <style>
                * { box-sizing: border-box; }
                html, body {
                    margin: 0;
                    padding: 10px;
                    background-color: transparent;
                    width: 100%;
                    min-height: 100%;
                    display: flex;
                    justify-content: center;
                    align-items: center;
                    overflow: auto;
                    font-family: system-ui, -apple-system, sans-serif;
                }
                .mermaid {
                    width: 100%;
                    display: flex;
                    justify-content: center;
                }
                svg {
                    max-width: 100% !important;
                    height: auto !important;
                }
            </style>
        </head>
        <body>
            <div class="mermaid" id="diagram"></div>
            <script>
                var source = $safeCode;
                document.getElementById('diagram').textContent = source;
                try {
                    mermaid.initialize({
                        startOnLoad: true,
                        theme: '$mermaidTheme',
                        securityLevel: 'strict'
                    });
                } catch (e) {
                    document.body.textContent = source;
                }
            </script>
        </body>
        </html>
        """.trimIndent()
    }

    val panel = messageInk()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(6.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (panel != null) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = if (panel != null) BorderStroke(.5.dp, panel.border) else BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 34.dp)
                    .background(panel?.codeHeader ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(start = 14.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = ClaudeTerracotta,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (panel == null) "MERMAID DIAGRAM" else "Mermaid",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = panel?.secondary ?: ClaudeTerracotta
                )

                Spacer(modifier = Modifier.weight(1f))

                // Diagram / Code Switcher Pills
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(2.dp)
                        .selectableGroup()
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selectedTab == 0) ClaudeTerracotta else Color.Transparent)
                            .selectable(selected = selectedTab == 0, role = Role.Tab) { selectedTab = 0 }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = L.components.markdown.diagram,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedTab == 0) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selectedTab == 1) ClaudeTerracotta else Color.Transparent)
                            .selectable(selected = selectedTab == 1, role = Role.Tab) { selectedTab = 1 }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = L.common.code,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedTab == 1) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        if (SafeClipboard.copy(context, "Mermaid Diagram", code)) {
                            isCopied = true
                            Toast.makeText(context, L.components.markdown.diagramCodeCopied, Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(28.dp)
                ) {
                    if (isCopied) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = L.common.copied,
                            tint = QuotaGreen,
                            modifier = Modifier.size(15.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = L.common.copy,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.OpenInFull,
                        contentDescription = L.components.codeBlock.fullscreen,
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

            // Body: Visual Diagram vs Raw Code
            if (selectedTab == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 420.dp)
                        .padding(6.dp)
                ) {
                    // kept alive while the chat is open (ChatWebViewCache), so scrolling back doesn't draw it again
                    KeptWebView(
                        part = "mermaid",
                        factory = { ctx ->
                            android.webkit.WebView(ctx).apply {
                                layoutParams = android.view.ViewGroup.LayoutParams(
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                    android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                isNestedScrollingEnabled = false
                                isVerticalScrollBarEnabled = false
                                isHorizontalScrollBarEnabled = false
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                webViewClient = ai.antigem.data.render.RenderBundle.webViewClient(allowNetwork = true, navigate = false)
                                tag = htmlContent
                                loadDataWithBaseURL("https://cdn.jsdelivr.net", htmlContent, "text/html", "UTF-8", null)
                            }
                        },
                        update = { webView ->
                            if (webView.tag != htmlContent) {
                                webView.tag = htmlContent
                                webView.loadDataWithBaseURL("https://cdn.jsdelivr.net", htmlContent, "text/html", "UTF-8", null)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                CodeBlock(code = code, language = "mermaid")
            }
        }
    }

    if (isFullscreen) {
        MermaidFullscreenDialog(
            code = code,
            htmlContent = htmlContent,
            onDismiss = { isFullscreen = false }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MermaidFullscreenDialog(
    code: String,
    htmlContent: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableStateOf(0) }
    var isCopied by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<android.webkit.WebView?>(null) }

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2500)
            isCopied = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
            ) {
                // Fullscreen Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = L.common.close,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = L.components.markdown.mermaidDiagram,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Diagram / Code Switcher Pills
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(2.dp)
                            .selectableGroup()
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selectedTab == 0) ClaudeTerracotta else Color.Transparent)
                                .selectable(selected = selectedTab == 0, role = Role.Tab) { selectedTab = 0 }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = L.components.markdown.diagram,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedTab == 0) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selectedTab == 1) ClaudeTerracotta else Color.Transparent)
                                .selectable(selected = selectedTab == 1, role = Role.Tab) { selectedTab = 1 }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = L.common.code,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selectedTab == 1) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Zoom Controls (when in Diagram mode)
                    if (selectedTab == 0) {
                        IconButton(
                            onClick = { webViewRef?.zoomOut() },
                            modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomOut,
                                contentDescription = L.components.markdown.zoomOut,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = { webViewRef?.zoomIn() },
                            modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ZoomIn,
                                contentDescription = L.components.markdown.zoomIn,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                webViewRef?.loadDataWithBaseURL("https://cdn.jsdelivr.net", htmlContent, "text/html", "UTF-8", null)
                            },
                            modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = L.components.markdown.resetZoom,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(2.dp))
                    }

                    // Copy Button
                    IconButton(
                        onClick = {
                            if (SafeClipboard.copy(context, "Mermaid Diagram", code)) {
                                isCopied = true
                                Toast.makeText(context, L.components.markdown.diagramCodeCopied, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(36.dp)
                    ) {
                        if (isCopied) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = L.common.copied,
                                tint = QuotaGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = L.common.copy,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))

                // Fullscreen Content
                if (selectedTab == 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                android.webkit.WebView(ctx).apply {
                                    layoutParams = android.view.ViewGroup.LayoutParams(
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                                    setLayerType(android.view.View.LAYER_TYPE_HARDWARE, null)
                                    isVerticalScrollBarEnabled = true
                                    isHorizontalScrollBarEnabled = true
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.loadWithOverviewMode = true
                                    settings.useWideViewPort = true
                                    settings.setSupportZoom(true)
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    webViewClient = ai.antigem.data.render.RenderBundle.webViewClient(allowNetwork = true, navigate = false)
                                    webViewRef = this
                                    loadDataWithBaseURL("https://cdn.jsdelivr.net", htmlContent, "text/html", "UTF-8", null)
                                }
                            },
                            update = { webView ->
                                webViewRef = webView
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                    ) {
                        CodeBlock(
                            code = code,
                            language = "mermaid",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

/**
 * Expandable <details><summary> component with animated rotation and embedded markdown content.
 */
@Composable
fun MarkdownDetailsView(
    details: MarkdownBlock.Details,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(details.defaultOpen) }
    val work = LocalWorkContext.current
    val rotationAngle by animateFloatAsState(targetValue = if (isExpanded) 180f else 0f, label = "details_arrow")

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(5.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // TalkBack: "Expanded" / "Collapsed", and "double-tap to expand / collapse"
                    .semantics { stateDescription = if (isExpanded) L.components.a11y.expanded else L.components.a11y.collapsed }
                    .clickable(onClickLabel = if (isExpanded) L.common.collapse else L.common.expand) {
                        if (!isExpanded) work?.onExpand?.invoke()
                        isExpanded = !isExpanded
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.ExpandMore,
                    // the row says Expanded / Collapsed
                    contentDescription = null,
                    tint = ClaudeTerracotta,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(rotationAngle)
                )
                Spacer(modifier = Modifier.width(8.dp))
                FormattedInlineText(
                    text = details.summary,
                    modifier = Modifier.weight(1f),
                    feedPart = 0L
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = WorkEnter,
                exit = WorkExit
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 28.dp, end = 12.dp, top = 2.dp, bottom = 10.dp)
                ) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    if (isInFeedSelection()) {
                        FeedBlock(1) { MarkdownContent(content = details.body) }
                    } else {
                        // Own container, rebuilt on toggle so a selection can't outlive the expand/collapse
                        key(isExpanded) {
                            SelectionContainer { MarkdownContent(content = details.body) }
                        }
                    }
                }
            }
        }
    }
}

/** Keep the failure visible in the transcript without tinting the entire message. */
@Composable
fun AgentErrorCard(
    error: MarkdownBlock.AgentError,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val work = LocalWorkContext.current
    var expanded by remember { mutableStateOf(false) }
    val title = error.title.ifBlank { L.components.markdown.agentExecutionError }
    val hasDetails = error.fullError.isNotBlank() || error.rawJson.isNotBlank() || error.errorId.isNotBlank()
    val reconnect = error.action == ai.antigem.ui.opencode.OpenCodeUiEvents.ACTION_PROVIDERS
    Column(modifier.fillMaxWidth().blockMargin(6.dp).messagePanel()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.ErrorOutline, L.components.markdown.error, Modifier.size(18.dp), tint = colors.error)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface)
                error.errorCode?.takeIf { it != 0 }?.let { code ->
                    Text(L.components.markdown.codeErrorcode(code), fontSize = 11.5.sp, lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace, color = colors.onSurfaceVariant)
                }
            }
            IconButton(
                onClick = {
                    val copyText = buildString {
                        appendLine(L.components.markdown.errorTitle(error.title))
                        if (error.userMessage.isNotBlank()) appendLine(L.components.markdown.messageUsermessage(error.userMessage))
                        if (error.shortError.isNotBlank()) appendLine(L.components.markdown.detailShorterror(error.shortError))
                        if (error.errorCode != null) appendLine(L.components.markdown.codeErrorcode(error.errorCode))
                        if (error.errorId.isNotBlank()) appendLine("ID: ${error.errorId}")
                        if (error.fullError.isNotBlank()) appendLine(L.components.markdown.fullTraceFullerror(error.fullError))
                        if (error.rawJson.isNotBlank()) appendLine(L.components.markdown.rawJsonRawjson(error.rawJson))
                    }.trim()
                    if (SafeClipboard.copy(context, "Error Details", copyText)) Toast.makeText(context, L.components.markdown.errorDetailsCopiedToClipboard, Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(36.dp)
            ) {
                Icon(ChatActionIcons.Copy, L.components.markdown.copyErrorDetails,
                    Modifier.size(16.dp), tint = colors.onSurfaceVariant)
            }
        }
        val message = error.userMessage.takeIf { it.isNotBlank() && it != title }
        val detail = error.shortError.takeIf { it.isNotBlank() && it != title && it != message }
        if (message != null || detail != null) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (message != null) Text(capErrorText(message, ERROR_TEXT_MAX_CHARS),
                    fontSize = 13.5.sp, lineHeight = 20.sp, color = colors.onSurface)
                if (detail != null) Text(capErrorText(detail, ERROR_TEXT_MAX_CHARS),
                    fontSize = 12.sp, lineHeight = 17.sp, fontFamily = FontFamily.Monospace,
                    color = colors.onSurfaceVariant)
            }
        }
        if (reconnect || hasDetails) {
            HorizontalDivider(thickness = .5.dp, color = colors.onSurface.copy(alpha = .1f))
        }
        if (reconnect) {
            TextButton(
                onClick = { ai.antigem.ui.opencode.OpenCodeUiEvents.requestProviders() },
                modifier = Modifier.padding(horizontal = 6.dp)
            ) { Text(L.components.markdown.reconnectInSettings, fontSize = 13.sp) }
        }
        if (hasDetails) {
            Row(
                Modifier.fillMaxWidth()
                    .semantics { stateDescription = if (expanded) L.components.a11y.expanded else L.components.a11y.collapsed }
                    .clickable(role = Role.Button) {
                        if (!expanded) work?.onExpand?.invoke()
                        expanded = !expanded
                    }
                    .a11yMinTouchTarget(LocalTalkBackOn.current).heightIn(min = 40.dp)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (expanded) L.components.markdown.hideErrorDetailsStackTrace else L.components.markdown.viewErrorDetailsStackTrace,
                    Modifier.weight(1f), fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium,
                    color = colors.onSurfaceVariant)
                WorkChevron(expanded)
            }
            AnimatedVisibility(visible = expanded, enter = WorkEnter, exit = WorkExit) {
                val trace = error.fullError.ifBlank { error.rawJson }
                SelectionContainer {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (error.errorId.isNotBlank()) Text(L.components.markdown.errorIdErrorid(error.errorId),
                            fontSize = 11.5.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant)
                        if (trace.isNotBlank()) Text(capErrorText(trace, ERROR_DETAILS_MAX_CHARS),
                            fontSize = 11.5.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace,
                            color = colors.onSurface)
                    }
                }
            }
        }
    }
}

/**
 * Renders an Image in Markdown using Coil with rounded corners and full-screen viewer.
 */
@Composable
fun MarkdownImageView(
    image: MarkdownBlock.Image,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showFullDialog by remember { mutableStateOf(false) }
    var resolvedUrl by remember(image.url) {
        mutableStateOf(HubMediaResolver.getResolvedUriSync(context, image.url))
    }

    LaunchedEffect(image.url) {
        if (!HubMediaResolver.isLocalOrCached(context, image.url)) {
            val res = HubMediaResolver.resolveMediaUri(context, image.url)
            if (res.isNotBlank()) resolvedUrl = res
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        var isImageLoading by remember(resolvedUrl) { mutableStateOf(resolvedUrl.isNotBlank()) }
        var isImageError by remember(resolvedUrl) { mutableStateOf(false) }

        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f)),
                    RoundedCornerShape(12.dp)
                )
                .clickable(onClickLabel = L.components.a11y.viewImage, role = Role.Image) {
                    showFullDialog = true
                },
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 340.dp)
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(resolvedUrl)
                        .crossfade(true)
                        .setHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36 AntiGem/1.0")
                        .decoderFactory(SvgDecoder.Factory())
                        .listener(
                            onStart = { isImageLoading = true; isImageError = false },
                            onSuccess = { _, _ -> isImageLoading = false; isImageError = false },
                            onError = { _, res ->
                                isImageLoading = false
                                isImageError = true
                                android.util.Log.e("MarkdownImageView", "Failed to load image $resolvedUrl: ${res.throwable.message}")
                            }
                        )
                        .build(),
                    // never an unlabeled image for TalkBack
                    contentDescription = image.alt.ifBlank { L.components.a11y.image },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isImageLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (isImageError) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.BrokenImage,
                            contentDescription = L.components.markdown.failedToLoadImage,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = image.alt.ifBlank { L.components.markdown.imageCouldNotBeLoaded },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (image.alt.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = image.alt,
                fontSize = 11.5.sp,
                fontStyle = if (messageInk() == null) FontStyle.Italic else FontStyle.Normal,
                color = messageInk()?.secondary ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                textAlign = TextAlign.Center,
                // the image above already reads its alt text
                modifier = Modifier.clearAndSetSemantics { }
            )
        }
    }

    if (showFullDialog) {
        FullScreenImageDialog(
            imageUrl = resolvedUrl,
            title = image.alt,
            onDismiss = { showFullDialog = false }
        )
    }
}

/**
 * Renders a local or remote video file (mp4/webm/mov) or HLS stream (m3u8) inline: thumbnail and length first, then a player with seek,
 * double-tap skip, full screen, speed, download and share (see [ChatVideoPlayer]).
 */
@Composable
fun MarkdownVideoView(
    video: MarkdownBlock.Video,
    modifier: Modifier = Modifier
) {
    ChatVideoPlayer(source = video.url, caption = video.alt, modifier = modifier)
}

/**
 * Embedded playable YouTube Video player card with 16:9 placeholder thumbnail,
 * direct in-chat WebView iframe playback, and an open in YouTube app / browser button.
 */
@Composable
fun YouTubeVideoView(
    video: MarkdownBlock.YouTubeVideo,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val videoUrl = remember(video.videoId, video.originalUrl) {
        if (video.originalUrl.isNotBlank() && (video.originalUrl.contains("youtube.com") || video.originalUrl.contains("youtu.be"))) {
            video.originalUrl
        } else {
            "https://www.youtube.com/watch?v=${video.videoId}"
        }
    }
    val thumbnailUrl = remember(video.videoId, video.customThumbnailUrl) {
        video.customThumbnailUrl?.takeIf { it.isNotBlank() }
            ?: "https://img.youtube.com/vi/${video.videoId}/hqdefault.jpg"
    }
    val thumbnailRequest = remember(context, thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.DISABLED)
            .crossfade(false)
            .build()
    }
    val activeVideoId by remember {
        ai.antigem.data.media.YouTubeMediaSessionManager.playbackState
            .map { it?.takeUnless { state -> state.isBrowserMedia }?.videoId }
            .distinctUntilChanged()
    }.collectAsState(initial = null)
    val isPlaying = activeVideoId == video.videoId
    val onStartPlay: () -> Unit = {
        ai.antigem.data.media.YouTubeMediaSessionManager.getOrCreatePlayer(
            context = context,
            video = video
        )
    }
    var customFullscreenView by remember { mutableStateOf<android.view.View?>(null) }
    var customViewCallback by remember { mutableStateOf<android.webkit.WebChromeClient.CustomViewCallback?>(null) }

    if (customFullscreenView != null) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = {
                try {
                    customViewCallback?.onCustomViewHidden()
                } catch (_: Exception) {}
                customFullscreenView = null
                customViewCallback = null
            },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            val dialogView = androidx.compose.ui.platform.LocalView.current
            DisposableEffect(dialogView) {
                val window = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
                    ?: (dialogView.context as? android.app.Activity)?.window
                if (window != null) {
                    val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, dialogView)
                    insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    insetsController.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
                onDispose {
                    if (window != null) {
                        val insetsController = androidx.core.view.WindowCompat.getInsetsController(window, dialogView)
                        insetsController.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { _ ->
                        val v = customFullscreenView!!
                        (v.parent as? android.view.ViewGroup)?.removeView(v)
                        v
                    },
                    modifier = Modifier.fillMaxSize().nativeChatContent()
                )
            }
        }
    }

    val panel = messageInk()
    Card(
        shape = RoundedCornerShape(if (panel == null) 14.dp else 12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (panel != null) MaterialTheme.colorScheme.surfaceContainer
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        border = if (panel != null) BorderStroke(.5.dp, panel.border) else BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // YouTube Red Icon
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFF0000)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "YouTube",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = video.title?.takeIf { it.isNotBlank() } ?: L.components.markdown.youtubeVideo,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPlaying) {
                        IconButton(
                            onClick = {
                                ai.antigem.data.media.YouTubeMediaSessionManager.release()
                            },
                            modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = L.components.markdown.closePlayer,
                                tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    // Open in External App / Browser
                    IconButton(
                        onClick = {
                            try {
                                uriHandler.openUri(videoUrl)
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.a11yMinTouchTarget(LocalTalkBackOn.current).size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = L.components.markdown.openInYoutube,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // 16:9 Video Player / Thumbnail Area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!isPlaying) {
                    // Thumbnail Preview
                    AsyncImage(
                        model = thumbnailRequest,
                        contentDescription = video.title ?: L.components.markdown.youtubeVideoThumbnail,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClickLabel = L.components.markdown.playVideo) { onStartPlay() }
                    )

                    // Soft dark gradient overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.45f)
                                    )
                                )
                            )
                            // touch only: for TalkBack it was an unlabeled button over the thumbnail (before the
                            // clickable, so its semantics are cleared too)
                            .clearAndSetSemantics { }
                            .clickable { onStartPlay() }
                    )

                    // Big Centered Play Button
                    Surface(
                        onClick = onStartPlay,
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFF0000).copy(alpha = 0.92f),
                        shadowElevation = 6.dp,
                        modifier = Modifier.size(width = 62.dp, height = 42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = L.components.markdown.playVideo,
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                } else {
                    DisposableEffect(video.videoId) {
                        onDispose {
                            ai.antigem.data.media.YouTubeMediaSessionManager.parkActivePlayer(context)
                        }
                    }

                    AndroidView(
                        factory = { ctx ->
                            ai.antigem.data.media.YouTubeMediaSessionManager.getOrCreatePlayer(
                                context = ctx,
                                video = video,
                                onCustomView = { view, callback ->
                                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                                    customFullscreenView = view
                                    customViewCallback = callback
                                },
                                onHideCustomView = {
                                    try {
                                        customViewCallback?.onCustomViewHidden()
                                    } catch (_: Exception) {}
                                    customFullscreenView = null
                                    customViewCallback = null
                                }
                            )
                        },
                        update = { _ ->
                            ai.antigem.data.media.YouTubeMediaSessionManager.updateCallbacks(
                                onCustomView = { view, callback ->
                                    (view.parent as? android.view.ViewGroup)?.removeView(view)
                                    customFullscreenView = view
                                    customViewCallback = callback
                                },
                                onHideCustomView = {
                                    try {
                                        customViewCallback?.onCustomViewHidden()
                                    } catch (_: Exception) {}
                                    customFullscreenView = null
                                    customViewCallback = null
                                }
                            )
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

/**
 * Native Jetpack Compose Table renderer with horizontal scrolling and styled borders.
 */
@Composable
fun MarkdownTableView(
    table: MarkdownBlock.Table,
    modifier: Modifier = Modifier
) {
    val t0 = System.nanoTime()
    val isDark = isAppInDarkTheme()
    val density = LocalDensity.current
    // table semantics (row / column for each cell) only while TalkBack is on: no extra nodes per cell otherwise
    val talkBackOn = rememberTalkBackOn()

    val numCols = maxOf(
        table.headers.size,
        table.rows.maxOfOrNull { it.size } ?: 0,
        table.alignments.size
    )
    if (numCols == 0) return

    val normalizedHeaders = remember(table.headers, numCols) {
        if (table.headers.size < numCols) {
            table.headers + List(numCols - table.headers.size) { "" }
        } else {
            table.headers.take(numCols)
        }
    }
    val normalizedRows = remember(table.rows, numCols) {
        table.rows.map { row ->
            if (row.size < numCols) {
                row + List(numCols - row.size) { "" }
            } else {
                row.take(numCols)
            }
        }
    }

    val ink = messageInk()
    if (ink != null) {
        ChatTable(normalizedHeaders, normalizedRows, table.alignments, ink, talkBackOn, modifier)
        return
    }

    // Memoize cell AnnotatedStrings so table layout & scrolling takes 0.00ms
    val cachedHeaders = remember(normalizedHeaders, isDark, density, ThemeManager.colors) {
        normalizedHeaders.map { header ->
            buildRichAnnotatedString(header, false, isDark, density)
        }
    }
    val cachedRows = remember(normalizedRows, isDark, density, ThemeManager.colors) {
        normalizedRows.map { row ->
            row.map { cell ->
                buildRichAnnotatedString(cell, false, isDark, density)
            }
        }
    }

    // Compute consistent natural column widths for every column based on maximum content length
    val colNaturalWidths = remember(normalizedHeaders, normalizedRows, numCols) {
        (0 until numCols).map { colIdx ->
            val headerLen = normalizedHeaders.getOrNull(colIdx)?.length ?: 0
            val maxRowLen = normalizedRows.maxOfOrNull { it.getOrNull(colIdx)?.length ?: 0 } ?: 0
            val maxLen = maxOf(headerLen, maxRowLen)
            // Average character width ~8.5dp at 13sp + padding (24dp) + safety buffer
            (maxLen * 8.5f + 28f).coerceIn(80f, 280f)
        }
    }

    SideEffect {
        val dt = (System.nanoTime() - t0) / 1_000_000.0
        Log.d("PERF_TRACE", "📊 [Table Comp] rows=${table.rows.size}, cols=$numCols, took=${"%.2f".format(dt)}ms")
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .blockMargin(6.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
                RoundedCornerShape(10.dp)
            )
    ) {
        val availableWidthDp = maxWidth.value
        val hasBoundedWidth = maxWidth != androidx.compose.ui.unit.Dp.Infinity &&
                maxWidth != androidx.compose.ui.unit.Dp.Unspecified &&
                availableWidthDp > 0f
        val totalNaturalWidth = colNaturalWidths.sum()
        val dividerTotalWidth = ((numCols - 1).coerceAtLeast(0) * 1f)
        val netAvailableWidth = (availableWidthDp - dividerTotalWidth).coerceAtLeast(0f)

        // Scale widths to fill available space if it fits comfortably without wrapping too small,
        // otherwise retain natural widths and allow smooth horizontal scrolling.
        val finalWidths = remember(colNaturalWidths, netAvailableWidth, totalNaturalWidth, hasBoundedWidth) {
            if (hasBoundedWidth && netAvailableWidth > totalNaturalWidth && totalNaturalWidth > 0f) {
                val scale = netAvailableWidth / totalNaturalWidth
                if (scale <= 2.2f) {
                    colNaturalWidths.map { (it * scale).dp }
                } else {
                    colNaturalWidths.map { (it * 1.5f).dp }
                }
            } else {
                colNaturalWidths.map { it.dp }
            }
        }

        val tableTotalWidth = remember(finalWidths, numCols) {
            finalWidths.fold(0.dp) { acc, dp -> acc + dp } + (numCols - 1).coerceAtLeast(0).dp
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
        ) {
            val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)

            Column(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .width(tableTotalWidth)
                    .then(
                        if (talkBackOn) Modifier.semantics {
                            collectionInfo = CollectionInfo(rowCount = cachedRows.size + 1, columnCount = numCols)
                        } else Modifier
                    )
            ) {
                // Table Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                ) {
                    cachedHeaders.forEachIndexed { colIdx, headerResult ->
                        if (colIdx > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .width(1.dp)
                                    .background(dividerColor)
                            )
                        }

                        val colWidth = finalWidths.getOrElse(colIdx) { 100.dp }
                        val alignment = table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }
                        val textAlign = when (alignment) {
                            TableAlignment.CENTER -> TextAlign.Center
                            TableAlignment.RIGHT -> TextAlign.End
                            TableAlignment.LEFT -> TextAlign.Start
                        }

                        Box(
                            modifier = Modifier
                                .width(colWidth)
                                .fillMaxHeight()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.TopStart
                        ) {
                            val headerFeed = rememberFeedText(colIdx.toLong(), join = if (colIdx > 0) "\t" else "\n")
                            Text(
                                text = headerResult.annotatedString,
                                inlineContent = headerResult.inlineContent,
                                onTextLayout = { headerFeed?.onTextLayout?.invoke(it) },
                                modifier = Modifier.fillMaxWidth().then(
                                    if (talkBackOn) Modifier.semantics {
                                        heading()
                                        collectionItemInfo = CollectionItemInfo(rowIndex = 0, rowSpan = 1, columnIndex = colIdx, columnSpan = 1)
                                    } else Modifier
                                ).then(headerFeed?.modifier ?: Modifier),
                                style = (LocalChatType.current?.table ?: TextStyle(fontSize = 13.sp)).copy(
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = textAlign
                                )
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f))

                // Table Data Rows
                cachedRows.forEachIndexed { rowIdx, rowCells ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .background(
                                if (rowIdx % 2 == 0) Color.Transparent
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                            )
                    ) {
                        rowCells.forEachIndexed { colIdx, cellResult ->
                            if (colIdx > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(1.dp)
                                        .background(dividerColor)
                                )
                            }

                            val colWidth = finalWidths.getOrElse(colIdx) { 100.dp }
                            val alignment = table.alignments.getOrElse(colIdx) { TableAlignment.LEFT }
                            val textAlign = when (alignment) {
                                TableAlignment.CENTER -> TextAlign.Center
                                TableAlignment.RIGHT -> TextAlign.End
                                TableAlignment.LEFT -> TextAlign.Start
                            }

                            Box(
                                modifier = Modifier
                                    .width(colWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                contentAlignment = Alignment.TopStart
                            ) {
                                val cellPart = (rowIdx + 1).toLong() * (numCols.coerceAtLeast(1).toLong() + 1L) + colIdx.toLong()
                                val cellFeed = rememberFeedText(cellPart, join = if (colIdx > 0) "\t" else "\n")
                                Text(
                                    text = cellResult.annotatedString,
                                    inlineContent = cellResult.inlineContent,
                                    onTextLayout = { cellFeed?.onTextLayout?.invoke(it) },
                                    modifier = Modifier.fillMaxWidth().then(
                                        if (talkBackOn) Modifier.semantics {
                                            collectionItemInfo = CollectionItemInfo(rowIndex = rowIdx + 1, rowSpan = 1, columnIndex = colIdx, columnSpan = 1)
                                        } else Modifier
                                    ).then(cellFeed?.modifier ?: Modifier),
                                    style = (LocalChatType.current?.table ?: TextStyle(fontSize = 13.sp, lineHeight = 19.sp)).copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = textAlign
                                    )
                                )
                            }
                        }
                    }

                    if (rowIdx < cachedRows.size - 1) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    }
                }
            }
        }
    }
}

// Intrinsic measurement keeps placeholders, link spans, font fallback and accessibility
// scaling in sync with Text. All cells share a scroll position and their original feed parts.
@Composable
private fun ChatTable(
    headers: List<String>, rows: List<List<String>>, alignments: List<TableAlignment>,
    ink: MessageInk, talkBack: Boolean, modifier: Modifier
) {
    val columns = headers.size
    val style = LocalChatType.current!!.table
    val cells = remember(headers, rows) { listOf(headers) + rows }
    val density = LocalDensity.current
    val handler = LocalFileLinkHandler.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        Box(Modifier.horizontalScroll(rememberScrollState())) {
            Layout(
                modifier = Modifier.squircleBorder(width = .5.dp, color = ink.border, cornerRadius = 12.dp)
                    .squircleClip(cornerRadius = 12.dp)
                    .then(if (talkBack) Modifier.semantics {
                        collectionInfo = CollectionInfo(cells.size, columns)
                    } else Modifier),
                content = {
                    cells.forEachIndexed { r, row ->
                        row.forEachIndexed { c, cell ->
                            val formatted = remember(cell, density, handler, ink, ThemeManager.colors) {
                                MarkdownTextCache.styled(cell, false, ink.dark, density, handler, ink)
                            }
                            val part = r.toLong() * (columns + 1L) + c
                            val feed = rememberFeedText(part, join = if (c == 0) "\n" else "\t")
                            val reveal = rememberAnswerReveal(formatted.annotatedString, part)
                            Text(
                                text = formatted.annotatedString, inlineContent = formatted.inlineContent,
                                style = style.copy(
                                    color = if (r == 0) ink.strong else ink.body,
                                    fontWeight = if (r == 0) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = when (alignments.getOrNull(c)) {
                                        TableAlignment.CENTER -> TextAlign.Center
                                        TableAlignment.RIGHT -> TextAlign.End
                                        else -> TextAlign.Start
                                    }
                                ),
                                onTextLayout = {
                                    feed?.onTextLayout?.invoke(it)
                                    reveal?.layout(it)
                                },
                                modifier = Modifier
                                    .drawBehind {
                                        val stroke = .5.dp.toPx()
                                        if (r == 0) drawRect(ink.tableHeader)
                                        if (r != 0) drawRect(ink.border, size = Size(size.width, stroke))
                                        if (c != 0) {
                                            val x = if (layoutDirection == LayoutDirection.Rtl) size.width - stroke else 0f
                                            drawRect(ink.border, Offset(x, 0f), Size(stroke, size.height))
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .then(if (talkBack) Modifier.semantics {
                                        if (r == 0) heading()
                                        collectionItemInfo = CollectionItemInfo(r, 1, c, 1)
                                    } else Modifier)
                                    .then(reveal?.modifier ?: Modifier)
                                    .then(feed?.modifier ?: Modifier)
                            )
                        }
                    }
                }
            ) { children, _ ->
                val min = 72.dp.roundToPx()
                val max = 260.dp.roundToPx()
                val widths = IntArray(columns) { c ->
                    cells.indices.maxOf { r -> children[r * columns + c].maxIntrinsicWidth(Constraints.Infinity) }
                        .coerceIn(min, max)
                }
                val natural = widths.sum()
                if (natural in 1 until available && available != Constraints.Infinity) {
                    var extra = available - natural
                    for (c in widths.indices) {
                        val share = if (c == columns - 1) extra else
                            ((available - natural).toLong() * widths[c] / natural).toInt()
                        val add = share.coerceAtMost(max - widths[c])
                        widths[c] += add
                        extra -= add
                    }
                }
                val heights = IntArray(cells.size) { r ->
                    widths.indices.maxOf { c -> children[r * columns + c].minIntrinsicHeight(widths[c]) }
                }
                val measured = children.mapIndexed { index, child ->
                    child.measure(Constraints.fixed(widths[index % columns], heights[index / columns]))
                }
                layout(widths.sum(), heights.sum()) {
                    var y = 0
                    for (r in heights.indices) {
                        var x = 0
                        for (c in widths.indices) {
                            measured[r * columns + c].placeRelative(x, y)
                            x += widths[c]
                        }
                        y += heights[r]
                    }
                }
            }
        }
    }
}

data class FormattedInlineResult(
    val annotatedString: AnnotatedString,
    val inlineContent: Map<String, InlineTextContent>
)

object MarkdownTextCache {
    /** Room for formatted text, in estimated bytes: thousands of normal paragraphs, few giant ones. */
    private const val MAX_BYTES = 8 * 1024 * 1024

    /** The exact text and style flags (not a hash: two texts whose hashes collide never share a result). */
    private data class Key(
        val text: String, val isDark: Boolean, val isStrikethrough: Boolean,
        val colors: ai.antigem.theme.ThemeColors, val density: Density?, val ink: MessageInk?
    )

    private val cache = object : android.util.LruCache<Key, FormattedInlineResult>(MAX_BYTES) {
        override fun sizeOf(key: Key, value: FormattedInlineResult): Int {
            val str = value.annotatedString
            val chars = key.text.length.toLong() + str.length
            val spans = str.spanStyles.size.toLong() + str.paragraphStyles.size + value.inlineContent.size * 4
            return (chars * 2 + spans * 48 + 64).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
    }

    /** Drops part of the cache (Android is short of memory): [fraction] of the room is kept. */
    fun trim(fraction: Float) {
        cache.trimToSize((MAX_BYTES * fraction).toInt())
    }

    fun prewarm(text: String, isDark: Boolean = true) {
        val colors = ThemeManager.colors
        styled(text, false, isDark, null, null, MessageInk(colors.codeText.copy(alpha = 1f), colors.primary, isDark, false))
    }

    fun getOrCompute(
        text: String,
        isStrikethrough: Boolean = false,
        isDark: Boolean = false,
        density: Density? = null,
        fileLinkHandler: FileLinkHandler? = null
    ): FormattedInlineResult = styled(text, isStrikethrough, isDark, density, fileLinkHandler, null)

    internal fun styled(
        text: String, isStrikethrough: Boolean, isDark: Boolean, density: Density?,
        fileLinkHandler: FileLinkHandler?, ink: MessageInk?
    ): FormattedInlineResult {
        // Fast path for plain text without markdown tokens
        if (!text.contains('*') && !text.contains('_') && !text.contains('`') &&
            !text.contains('[') && !text.contains('<') && !text.contains('$') &&
            !text.contains('\\') && !text.contains('~') && !text.contains("://")
        ) {
            val clean = if (text.contains("<br", ignoreCase = true)) text.replace(BR_REGEX, "\n") else text
            val str = if (isStrikethrough) {
                AnnotatedString(clean, spanStyles = listOf(AnnotatedString.Range(SpanStyle(textDecoration = TextDecoration.LineThrough, color = Color.Gray), 0, clean.length)))
            } else {
                AnnotatedString(clean)
            }
            return FormattedInlineResult(str, emptyMap())
        }

        // Only inline math embeds pixel sizes. Preserve prewarmed entries for ordinary Markdown.
        val mathDensity = if ('$' in text || "\\(" in text) density else null
        // A chat-specific file callback must not escape into the process-wide cache.
        if (fileLinkHandler != null && fileLinkHandler !== ActiveFileLinkHandlerHolder.current &&
            ("](" in text || "file://" in text || "conversation://" in text || "<a " in text)) {
            return buildRichAnnotatedString(text, isStrikethrough, isDark, density, fileLinkHandler, ink = ink)
        }
        val cacheKey = Key(text, isDark, isStrikethrough, ThemeManager.colors, mathDensity, ink)
        return cache.get(cacheKey) ?: run {
            val res = buildRichAnnotatedString(text, isStrikethrough, isDark, density, null, ink = ink)
            cache.put(cacheKey, res)
            res
        }
    }
}

@Composable
private fun inlineBodyStyle(): TextStyle {
    val ink = MaterialTheme.colorScheme.onSurface
    val type = LocalChatType.current
    return if (type != null) type.body.copy(color = messageInk()?.body ?: ink)
    else TextStyle(
        fontSize = 14.sp, lineHeight = 21.sp, color = ink,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    )
}

@Composable
fun FormattedInlineText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = inlineBodyStyle(),
    isStrikethrough: Boolean = false,
    // the chat's text selection: this text's part number in its block (-1 = takes no part) and what goes before it
    // when copied after the block's previous text (see rememberFeedText)
    feedPart: Long = -1L,
    feedJoin: String = "\n"
) {
    val isDark = isAppInDarkTheme()
    val density = LocalDensity.current
    val fileLinkHandler = LocalFileLinkHandler.current
    val feedText = if (feedPart >= 0L) rememberFeedText(feedPart, feedJoin) else null

    val ink = messageInk()
    val result = remember(text, isStrikethrough, isDark, density, fileLinkHandler, ThemeManager.colors, ink) {
        MarkdownTextCache.styled(text, isStrikethrough, isDark, density, fileLinkHandler, ink)
    }
    val reveal = rememberAnswerReveal(result.annotatedString, feedPart)

    Text(
        text = result.annotatedString,
        inlineContent = result.inlineContent,
        style = style,
        onTextLayout = {
            feedText?.onTextLayout?.invoke(it)
            reveal?.layout(it)
        },
        modifier = modifier.then(reveal?.modifier ?: Modifier).then(feedText?.modifier ?: Modifier)
    )
}

private fun appendFormattedContent(
    builder: AnnotatedString.Builder,
    content: String,
    isDark: Boolean,
    density: Density?,
    fileLinkHandler: FileLinkHandler?,
    inlineContentMap: MutableMap<String, InlineTextContent>,
    depth: Int, ink: MessageInk?
) {
    if (depth >= 3 || (!content.contains('[') && !content.contains('<') && !content.contains('`') &&
        !content.contains('$') && !content.contains('*') && !content.contains('_') &&
        !content.contains("://"))) {
        builder.append(content)
        return
    }

    val nested = buildRichAnnotatedString(
        text = content,
        globalStrikethrough = false,
        isDark = isDark,
        density = density,
        fileLinkHandler = fileLinkHandler,
        depth = depth + 1, ink = ink
    )
    builder.append(nested.annotatedString)
    inlineContentMap.putAll(nested.inlineContent)
}

// Give the link itself an explicit style so Material's default underline
// cannot override the chat span. Other Markdown surfaces keep their styling.
private fun AnnotatedString.Builder.appendFileLink(
    path: String,
    label: String,
    fileLinkHandler: FileLinkHandler?,
    ink: MessageInk?
) {
    val style = SpanStyle(
        color = ink?.primary ?: ClaudeTerracotta,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.Monospace,
        background = if (ink == null) ClaudeTerracotta.copy(alpha = .12f) else Color.Transparent,
        textDecoration = if (ink == null) null else TextDecoration.None
    )
    pushLink(
        LinkAnnotation.Clickable(
            tag = path,
            styles = if (ink == null) null else TextLinkStyles(style = style),
            linkInteractionListener = {
                val handler = fileLinkHandler ?: ActiveFileLinkHandlerHolder.current
                handler?.onOpenFile?.invoke(path)
            }
        )
    )
    withStyle(style) { append(" $label ") }
    pop()
}

private fun buildRichAnnotatedString(
    text: String,
    globalStrikethrough: Boolean = false,
    isDark: Boolean = false,
    density: Density? = null,
    fileLinkHandler: FileLinkHandler? = null,
    depth: Int = 0, ink: MessageInk? = null
): FormattedInlineResult {
    val t0 = System.nanoTime()
    val builder = AnnotatedString.Builder()
    val inlineContentMap = mutableMapOf<String, InlineTextContent>()

    if (globalStrikethrough) {
        builder.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = Color.Gray))
    }

    // Pre-process <br> tags to newlines
    val cleanText = if (text.contains("<br", ignoreCase = true)) text.replace(BR_REGEX, "\n") else text

    val matcher = INLINE_MARKDOWN_PATTERN.matcher(cleanText)
    var lastEnd = 0

    while (matcher.find()) {
        val start = matcher.start()
        val end = matcher.end()

        if (start > lastEnd) {
            builder.append(cleanText.substring(lastEnd, start))
        }

        val fullMatch = matcher.group()

        if (fullMatch.startsWith("[") && fullMatch.contains("](")) {
            // Markdown Link [title](url)
            val linkTitle = fullMatch.substringAfter("[").substringBefore("](")
            val linkUrl = fullMatch.substringAfter("](").substringBeforeLast(")")
            val isConversation = linkUrl.startsWith("conversation://", ignoreCase = true)
            // a relative path (no scheme) is a file in the chat's project folder; the link handler resolves it
            val isRelativeFile = !linkUrl.contains("://") && !linkUrl.startsWith("/")
            val isFile = linkUrl.startsWith("file://", ignoreCase = true) || linkUrl.startsWith("/") || isRelativeFile

            if (isConversation) {
                val convId = linkUrl.removePrefix("conversation://").substringBefore("#").substringBefore("/").trim()
                val displayLabel = if (linkTitle.isNotBlank() && !linkTitle.startsWith("conversation://", ignoreCase = true)) {
                    linkTitle
                } else {
                    "Chat #${convId.take(8)}"
                }

                builder.pushLink(
                    LinkAnnotation.Clickable(
                        tag = linkUrl,
                        linkInteractionListener = {
                            val handler = fileLinkHandler ?: ActiveFileLinkHandlerHolder.current
                            handler?.onOpenConversation?.invoke(convId)
                        }
                    )
                )
                builder.pushStyle(
                    SpanStyle(
                        color = ink?.primary ?: ai.antigem.theme.AppColors.accentAlt,
                        fontWeight = FontWeight.SemiBold,
                        background = (ink?.primary ?: ai.antigem.theme.AppColors.accentAlt).copy(alpha = 0.12f)
                    )
                )
                builder.append(" 💬 $displayLabel ")
                builder.pop()
                builder.pop()
            } else if (isFile) {
                val cleanPath = linkUrl.removePrefix("file://").substringBefore("#")
                val fileName = java.io.File(cleanPath).name.ifBlank { cleanPath }
                // the AI picks the title: the real place is always shown next to a title that isn't the file's name, so
                // a link called "report.pdf" can't hide that it opens ~/.ssh/id_ed25519
                val shortPath = cleanPath.trimEnd('/').split('/').filter { it.isNotEmpty() }.takeLast(2).joinToString("/").ifBlank { cleanPath }
                val displayLabel = if (linkTitle.isBlank() || linkTitle.startsWith("file://", ignoreCase = true) || linkTitle.startsWith("/")) {
                    fileName
                } else if (linkTitle == fileName) {
                    linkTitle
                } else {
                    "$linkTitle · $shortPath"
                }

                builder.appendFileLink(linkUrl, displayLabel, fileLinkHandler, ink)
            } else {
                builder.pushLink(LinkAnnotation.Url(url = linkUrl))
                builder.pushStyle(
                    SpanStyle(
                        color = ink?.primary ?: GeminiBlue,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
                builder.append(linkTitle)
                builder.pop()
                builder.pop()
            }
        } else if (fullMatch.startsWith("<a", ignoreCase = true)) {
            // HTML Link <a href="url">title</a>
            val linkUrl = matcher.group(5) ?: ""
            val linkTitle = matcher.group(6) ?: ""
            val isConversation = linkUrl.startsWith("conversation://", ignoreCase = true)
            val isFile = linkUrl.startsWith("file://", ignoreCase = true) || linkUrl.startsWith("/")

            if (isConversation) {
                val convId = linkUrl.removePrefix("conversation://").substringBefore("#").substringBefore("/").trim()
                val displayLabel = if (linkTitle.isNotBlank() && !linkTitle.startsWith("conversation://", ignoreCase = true)) {
                    linkTitle
                } else {
                    "Chat #${convId.take(8)}"
                }

                builder.pushLink(
                    LinkAnnotation.Clickable(
                        tag = linkUrl,
                        linkInteractionListener = {
                            val handler = fileLinkHandler ?: ActiveFileLinkHandlerHolder.current
                            handler?.onOpenConversation?.invoke(convId)
                        }
                    )
                )
                builder.pushStyle(
                    SpanStyle(
                        color = ink?.primary ?: ai.antigem.theme.AppColors.accentAlt,
                        fontWeight = FontWeight.SemiBold,
                        background = (ink?.primary ?: ai.antigem.theme.AppColors.accentAlt).copy(alpha = 0.12f)
                    )
                )
                builder.append(" 💬 $displayLabel ")
                builder.pop()
                builder.pop()
            } else if (isFile) {
                val cleanPath = linkUrl.removePrefix("file://").substringBefore("#")
                val fileName = java.io.File(cleanPath).name.ifBlank { cleanPath }
                val displayLabel = if (linkTitle.isBlank() || linkTitle.startsWith("file://", ignoreCase = true) || linkTitle.startsWith("/")) fileName else linkTitle
                builder.appendFileLink(linkUrl, displayLabel, fileLinkHandler, ink)
            } else {
                builder.pushLink(LinkAnnotation.Url(url = linkUrl))
                builder.pushStyle(
                    SpanStyle(
                        color = ink?.primary ?: GeminiBlue,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
                builder.append(linkTitle)
                builder.pop()
                builder.pop()
            }
        } else if (fullMatch.startsWith("conversation://", ignoreCase = true)) {
            // Bare conversation link
            val convId = fullMatch.removePrefix("conversation://").substringBefore("#").substringBefore("/").trim()
            val displayLabel = "Chat #${convId.take(8)}"
            builder.pushLink(
                LinkAnnotation.Clickable(
                    tag = fullMatch,
                    linkInteractionListener = {
                        val handler = fileLinkHandler ?: ActiveFileLinkHandlerHolder.current
                        handler?.onOpenConversation?.invoke(convId)
                    }
                )
            )
            builder.pushStyle(
                SpanStyle(
                    color = ink?.primary ?: ai.antigem.theme.AppColors.accentAlt,
                    fontWeight = FontWeight.SemiBold,
                    background = (ink?.primary ?: ai.antigem.theme.AppColors.accentAlt).copy(alpha = 0.12f)
                )
            )
            builder.append(" 💬 $displayLabel ")
            builder.pop()
            builder.pop()
        } else if (fullMatch.startsWith("file:///", ignoreCase = true)) {
            // Bare file link
            val cleanPath = fullMatch.removePrefix("file://").substringBefore("#")
            val fileName = java.io.File(cleanPath).name.ifBlank { cleanPath }
            builder.appendFileLink(fullMatch, fileName, fileLinkHandler, ink)
        } else if (fullMatch.startsWith("http://", ignoreCase = true) || fullMatch.startsWith("https://", ignoreCase = true)) {
            // Bare http(s) URL: trim trailing sentence punctuation and unmatched brackets without regex backtracking
            val (cleanUrl, tail) = splitBareUrlTrailing(fullMatch)
            if (cleanUrl.substringAfter("://", "").isNotEmpty()) {
                builder.pushLink(LinkAnnotation.Url(url = cleanUrl))
                builder.pushStyle(
                    SpanStyle(
                        color = ink?.primary ?: GeminiBlue,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                )
                builder.append(cleanUrl)
                builder.pop()
                builder.pop()
                if (tail.isNotEmpty()) builder.append(tail)
            } else {
                builder.append(fullMatch)
            }
        } else if ((fullMatch.startsWith("`") && fullMatch.endsWith("`")) || fullMatch.startsWith("<code", ignoreCase = true)) {
            // Inline code `...` or <code>...</code> with Color Swatch preview support
            val codeContent = if (fullMatch.startsWith("`")) fullMatch.removeSurrounding("`") else fullMatch.replace(INLINE_TAG_STRIP_REGEX, "")
            val parsedColor = parseHexOrRgbColor(codeContent)
            if (parsedColor != null) {
                val swatchId = "color_swatch_${inlineContentMap.size}"
                builder.appendInlineContent(swatchId, alternateText = "● ")
                inlineContentMap[swatchId] = InlineTextContent(
                    placeholder = Placeholder(
                        width = 14.sp,
                        height = 14.sp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(parsedColor)
                            .border(1.dp, if (isDark) Color.White.copy(alpha = 0.5f) else Color.Black.copy(alpha = 0.25f), androidx.compose.foundation.shape.CircleShape)
                    )
                }
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = if (ink == null) FontFamily.Monospace else ChatMono,
                        background = parsedColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                        fontWeight = FontWeight.Bold,
                        color = ai.antigem.theme.AppColors.onBackground,
                        fontSize = if (ink == null) 12.5.sp else .87.em
                    )
                )
                builder.append(" $codeContent ")
                builder.pop()
            } else {
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = if (ink == null) FontFamily.Monospace else ChatMono,
                        background = ink?.inlineFill ?: ai.antigem.theme.AppColors.warning.copy(alpha = 0.14f),
                        fontWeight = if (ink == null) FontWeight.SemiBold else FontWeight.Normal,
                        color = ink?.inlineText ?: ClaudeTerracotta,
                        fontSize = if (ink == null) 12.5.sp else .87.em
                    )
                )
                builder.append(" $codeContent ")
                builder.pop()
            }
        } else if ((fullMatch.startsWith("$") && fullMatch.endsWith("$") && fullMatch.length > 2) || (fullMatch.startsWith("\\(") && fullMatch.endsWith("\\)"))) {
            // Native JLatexMath Inline Math
            val mathContent = if (fullMatch.startsWith("$")) fullMatch.removePrefix("$").removeSuffix("$").removePrefix("$").removeSuffix("$").trim()
            else fullMatch.removePrefix("\\(").removeSuffix("\\)").trim()

            // Compose requires non-empty alternate text for inline content.
            if (mathContent.isBlank()) {
                builder.append(fullMatch)
                lastEnd = end
                continue
            }

            val mathId = "inline_math_${inlineContentMap.size}"
            val textSizePx = if (density != null) with(density) { 14.5.sp.toPx() } else 38f
            val baseColor = if (isDark) android.graphics.Color.parseColor("#F59E0B") else android.graphics.Color.parseColor("#C2410C")

            // \ce{...} / \pu{...} chemistry rewritten into plain LaTeX (Settings → STEM & diagrams), kept one colour
            val texMath = if (ai.antigem.data.render.RenderBundle.isActive(ai.antigem.data.render.RenderComponent.CHEM))
                ai.antigem.data.render.ChemNotation.expand(mathContent) else mathContent
            val colorizedMath = if (texMath != mathContent) texMath else colorizeLatexEquation(mathContent, isDark)
            // Throwable: a recursive \newcommand overflows the stack (an Error), see above
            val drawable = if (latexTooHeavy(texMath)) null else try {
                JLatexMathDrawable.builder(colorizedMath)
                    .textSize(textSizePx)
                    .color(baseColor)
                    .background(android.graphics.Color.TRANSPARENT)
                    .build()
            } catch (_: Throwable) {
                try {
                    JLatexMathDrawable.builder(texMath)
                        .textSize(textSizePx)
                        .color(baseColor)
                        .background(android.graphics.Color.TRANSPARENT)
                        .build()
                } catch (_: Throwable) {
                    null
                }
            }

            if (drawable != null && density != null && drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                val widthSp = with(density) { drawable.intrinsicWidth.toSp() }
                val heightSp = with(density) { drawable.intrinsicHeight.toSp() }

                builder.appendInlineContent(mathId, alternateText = mathContent)
                inlineContentMap[mathId] = InlineTextContent(
                    placeholder = Placeholder(
                        width = widthSp,
                        height = heightSp,
                        placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                    )
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
                            drawable.draw(canvas.nativeCanvas)
                        }
                    }
                }
            } else {
                val formatted = formatLatexToNativeMath(mathContent)
                builder.pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        color = ClaudeTerracotta,
                        fontWeight = FontWeight.Medium
                    )
                )
                builder.append(formatted)
                builder.pop()
            }
        } else if (fullMatch.startsWith("***") && fullMatch.endsWith("***") && fullMatch.length >= 6) {
            // Bold Italic ***...***
            val content = fullMatch.removeSurrounding("***")
            builder.pushStyle(SpanStyle(color = ink?.strong ?: Color.Unspecified, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("___") && fullMatch.endsWith("___") && fullMatch.length >= 6) {
            // Bold Italic ___...___
            val content = fullMatch.removeSurrounding("___")
            builder.pushStyle(SpanStyle(color = ink?.strong ?: Color.Unspecified, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("**") && fullMatch.endsWith("**") && fullMatch.length >= 4) {
            // Bold **...**
            val content = fullMatch.removeSurrounding("**")
            builder.pushStyle(SpanStyle(color = ink?.strong ?: Color.Unspecified, fontWeight = FontWeight.Bold))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("__") && fullMatch.endsWith("__") && fullMatch.length >= 4) {
            // Bold __...__
            val content = fullMatch.removeSurrounding("__")
            builder.pushStyle(SpanStyle(color = ink?.strong ?: Color.Unspecified, fontWeight = FontWeight.Bold))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("<b", ignoreCase = true) || fullMatch.startsWith("<strong", ignoreCase = true)) {
            // HTML Bold <b>...</b> or <strong>...</strong>
            val content = fullMatch.replace(INLINE_TAG_STRIP_REGEX, "")
            builder.pushStyle(SpanStyle(color = ink?.strong ?: Color.Unspecified, fontWeight = FontWeight.Bold))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("~~") && fullMatch.endsWith("~~") && fullMatch.length >= 4) {
            // Strikethrough ~~...~~
            val content = fullMatch.removeSurrounding("~~")
            builder.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = Color.Gray))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("<u", ignoreCase = true)) {
            // HTML Underline <u>...</u>
            val content = fullMatch.replace(INLINE_TAG_STRIP_REGEX, "")
            builder.pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("*") && fullMatch.endsWith("*") && fullMatch.length >= 2) {
            // Italic *...*
            val content = fullMatch.removeSurrounding("*")
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("_") && fullMatch.endsWith("_") && fullMatch.length >= 2) {
            // Italic _..._
            val content = fullMatch.removeSurrounding("_")
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("<i", ignoreCase = true) || fullMatch.startsWith("<em", ignoreCase = true)) {
            // HTML Italic <i>...</i> or <em>...</em>
            val content = fullMatch.replace(INLINE_TAG_STRIP_REGEX, "")
            builder.pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("<s", ignoreCase = true) || fullMatch.startsWith("<del", ignoreCase = true) || fullMatch.startsWith("<strike", ignoreCase = true)) {
            // HTML Strikethrough <s>, <del>, <strike>
            val content = fullMatch.replace(INLINE_TAG_STRIP_REGEX, "")
            builder.pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = Color.Gray))
            appendFormattedContent(builder, content, isDark, density, fileLinkHandler, inlineContentMap, depth, ink)
            builder.pop()
        } else if (fullMatch.startsWith("<kbd", ignoreCase = true)) {
            // HTML Keyboard Key <kbd>key</kbd>
            val content = fullMatch.replace(INLINE_TAG_STRIP_REGEX, "").trim()
            builder.pushStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    background = ai.antigem.theme.AppColors.fill,
                    color = ai.antigem.theme.AppColors.onBackground
                )
            )
            builder.append(" $content ")
            builder.pop()
        } else {
            builder.append(fullMatch)
        }

        lastEnd = end
    }

    if (lastEnd < cleanText.length) {
        builder.append(cleanText.substring(lastEnd))
    }

    if (globalStrikethrough) {
        builder.pop()
    }

    return FormattedInlineResult(builder.toAnnotatedString(), inlineContentMap)
}
