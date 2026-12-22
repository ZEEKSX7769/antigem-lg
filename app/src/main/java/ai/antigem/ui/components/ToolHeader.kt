// Adapted from Mangi-11/Eta 0fbbd4b, AgentAppShell.kt and TopBarBackdrop.kt
// (GPL-3.0). Use the chat materials with each tool's own actions and search.
package ai.antigem.ui.components

import ai.antigem.i18n.L
import ai.antigem.theme.ChatType
import ai.antigem.theme.ModernUi
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import ai.antigem.ui.chat.chatDrawingInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.More

private val LocalToolBand = compositionLocalOf<Backdrop?> { null }

@Composable
internal fun ToolAction(onClick: () -> Unit, content: @Composable () -> Unit) {
    ChatHeaderButton(onClick, LocalToolBand.current, content = content)
}

/** Each tool window owns its menus, including Files when opened inside a picker dialog.
 * Only record the surface while a menu needs it. Private Space never supplies a scene. */
@Composable
internal fun ToolScaffold(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    allowCapture: Boolean = true,
    snackbarHost: @Composable () -> Unit = {},
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    ToolMenuLayer(modifier, visible, allowCapture) { contentModifier ->
        Scaffold(
            modifier = contentModifier,
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = snackbarHost,
            topBar = topBar,
            bottomBar = bottomBar,
            floatingActionButton = floatingActionButton,
            content = content
        )
    }
}

/** Hosts the same anchored menus for tools which supply their own scaffold and insets. */
@Composable
internal fun ToolMenuLayer(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    allowCapture: Boolean = true,
    content: @Composable (Modifier) -> Unit
) {
    val menus = remember { ChatOverlays() }
    val surface = MaterialTheme.colorScheme.surface
    val scene = if (allowCapture && visible && menus.menu != null &&
        ModernUi.effects && ModernUi.effectsAvailable(LocalView.current)
    ) rememberPane(surface) else null
    LaunchedEffect(visible) { if (!visible) menus.menu?.dismiss?.invoke() }
    CompositionLocalProvider(LocalChatOverlays provides menus) {
        Box(modifier.fillMaxSize().onSizeChanged { menus.windowSize = it }.onPreviewKeyEvent(menus::onKey)) {
            content(Modifier.fillMaxSize().capturePage(scene).hiddenWhileOffscreen(menus.menu == null))
            CoverBottomBar(visible && (menus.menu != null || menus.sheets > 0 || menus.dismissSlash != null))
            if (visible) ChatMenuHost(menus, scene)
        }
    }
}

@Composable
internal fun ToolMore(
    label: String = L.common.more,
    compactSize: Dp? = null,
    iconSize: Dp = ChatActionIcon,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    content: @Composable (dismiss: () -> Unit) -> Unit
) {
    val anchor = rememberChatAnchor()
    var open by remember(anchor) { mutableStateOf(false) }
    if (compactSize == null) {
        ChatSymbolButton(MiuixIcons.Symbol.More, label, { open = true }, LocalToolBand.current, anchor = anchor)
    } else {
        IconButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = modifier.size(compactSize).chatAnchor(anchor, compactSize / 2)
        ) {
            Icon(rememberSymbolPainter(MiuixIcons.Symbol.More), label, Modifier.size(iconSize).chatAnchorContent(anchor))
        }
    }
    ChatDropdownMenu(anchor, open && enabled, { open = false }, fitContent = true, visual = {
        Icon(rememberSymbolPainter(MiuixIcons.Symbol.More), null, Modifier.size(iconSize))
    }) {
        content { open = false }
    }
}

@Composable
internal fun ToolBack(label: String = L.common.back, onClick: () -> Unit) {
    ChatSymbolButton(MiuixIcons.Symbol.ChevronBackward, label, onClick, LocalToolBand.current)
}

@Composable
internal fun ToolHeader(
    title: String,
    onBack: () -> Unit,
    overContent: Boolean = false,
    besideBack: (@Composable () -> Unit)? = null,
    search: (@Composable () -> Unit)? = null,
    filters: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val body: @Composable (Backdrop?) -> Unit = { band ->
        CompositionLocalProvider(LocalToolBand provides band) {
            Column(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(chatDrawingInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .pointerInput(Unit) { detectTapGestures { } },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Layout(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = GlassTopAppBarDefaults.HorizontalPadding)
                        .heightIn(min = 60.dp),
                    content = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ToolBack(onClick = onBack)
                            besideBack?.invoke()
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
                        Box(Modifier.padding(horizontal = ChatTitleGap)) {
                            if (search != null) {
                                Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                    .heightIn(min = 44.dp), contentAlignment = Alignment.CenterStart) { search() }
                            } else {
                                Text(title, style = ChatType.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.semantics { heading() })
                            }
                        }
                    }
                ) { children, bounds ->
                    val loose = bounds.copy(minWidth = 0, minHeight = 0)
                    val back = children[0].measure(loose)
                    val end = children[1].measure(loose.copy(maxWidth = (bounds.maxWidth - back.width).coerceAtLeast(0)))
                    val space = bounds.maxWidth - back.width - end.width
                    val center = children[2].measure(loose.copy(maxWidth = space))
                    val height = maxOf(bounds.minHeight, back.height, end.height, center.height)
                    layout(bounds.maxWidth, height) {
                        back.placeRelative(0, (height - back.height) / 2)
                        end.placeRelative(bounds.maxWidth - end.width, (height - end.height) / 2)
                        // Long labels may use the spare space next to Back on narrow screens.
                        val x = ((bounds.maxWidth - center.width) / 2)
                            .coerceIn(back.width, back.width + space - center.width)
                        center.placeRelative(x, (height - center.height) / 2)
                    }
                }
                if (filters != null) {
                    Row(
                        Modifier.widthIn(max = 820.dp).fillMaxWidth().selectableGroup()
                            .horizontalScroll(rememberScrollState(), overscrollEffect = rememberBouncyOverscrollEffect())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp), content = filters
                    )
                }
            }
        }
    }
    // Only a header drawn over scrolling content needs the overhanging band.
    if (overContent) ChatHeaderBand(body) else body(null)
}

@Composable
internal fun ToolFilter(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant) {
            Row(
                Modifier.background(if (selected) colors.primaryContainer else colors.surfaceContainer, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                leadingIcon?.invoke()
                Text(label, style = ChatType.section, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ToolAddButton(
    label: String,
    backdrop: ChatBackdrop? = LocalChatPage.current,
    compact: Boolean = false,
    content: @Composable (dismiss: () -> Unit) -> Unit
) {
    val anchor = rememberChatAnchor()
    var open by remember(anchor) { mutableStateOf(false) }
    val size = if (compact) ChatActionCircle else 56.dp
    val iconSize = if (compact) ChatActionIcon else 26.dp
    val slot = if (compact) Modifier.size(ChatActionSlot).wrapContentSize(Alignment.Center) else Modifier
    ChatCircleButton(
        onClick = { open = true },
        modifier = slot.chatAnchor(anchor, size / 2),
        backdrop = backdrop,
        size = size
    ) {
        Icon(Icons.Outlined.Add, label, Modifier.size(iconSize).chatAnchorContent(anchor),
            tint = MaterialTheme.colorScheme.onSurface)
    }
    ChatDropdownMenu(anchor, open, { open = false }, fitContent = true, visual = {
        Icon(Icons.Outlined.Add, null, Modifier.size(iconSize))
    }) {
        content { open = false }
    }
}
