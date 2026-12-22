// Adapted from Mangi-11/Eta 0fbbd4b, AgentAppShell.kt and AgentModelPicker.kt,
// 2026-12-17, GPL-3.0. Keep Teams navigation and its swipeable pages.
package ai.antigem.ui.teams

import ai.antigem.i18n.L
import ai.antigem.theme.ChatType
import ai.antigem.ui.chat.chatDrawingInsets
import ai.antigem.ui.chat.headerLayout
import ai.antigem.ui.components.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter

@Composable
internal fun TeamsHeader(
    title: String,
    onNavigate: () -> Unit,
    moreLabel: String,
    drawer: Boolean = false,
    onNewChat: (() -> Unit)? = null,
    onTitle: (() -> Unit)? = null,
    subtitle: (@Composable () -> Unit)? = null,
    tabs: (@Composable () -> Unit)? = null,
    actions: @Composable (dismiss: () -> Unit) -> Unit
) {
    val anchor = rememberChatAnchor()
    var open by remember(anchor) { mutableStateOf(false) }
    ChatHeaderBand { backdrop ->
        Column(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(chatDrawingInsets().only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(horizontal = GlassTopAppBarDefaults.HorizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
                val center = with(LocalDensity.current) { 112.sp.toDp().coerceAtLeast(112.dp) }
                val direct = onNewChat != null && "newchat" in headerLayout(
                    listOf("newchat"), false, false, maxWidth, center, LocalTalkBackOn.current
                ).visible
                Box(Modifier.align(Alignment.CenterStart)) {
                    if (drawer) ChatDrawerButton(L.chat.screen.openDrawer, onNavigate, backdrop)
                    else ChatSymbolButton(MiuixIcons.Symbol.ChevronBackward, L.teams.screen.back, onNavigate, backdrop)
                }
                val margin = ChatActionSlot * (if (direct) 2 else 1) + ChatTitleGap
                Column(
                    Modifier.padding(horizontal = margin).heightIn(min = 48.dp)
                        .then(if (onTitle == null) Modifier else Modifier.clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button, onClickLabel = L.teams.teamChat.membersHere, onClick = onTitle))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(title, style = ChatType.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() })
                    if (subtitle != null) {
                        Spacer(Modifier.height(1.dp))
                        subtitle()
                    }
                }
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                    if (direct && onNewChat != null) NewChatButton(onNewChat, backdrop)
                    ChatSymbolButton(MiuixIcons.Symbol.More, moreLabel, { open = true }, backdrop, anchor = anchor)
                }
                ChatDropdownMenu(anchor, open, { open = false }, visual = {
                    Icon(rememberSymbolPainter(MiuixIcons.Symbol.More), null, Modifier.size(ChatActionIcon))
                }) {
                    if (!direct && onNewChat != null) ChatMenuRow(L.chat.screen.newChat, NewChatIcon) {
                        open = false
                        onNewChat()
                    }
                    actions { open = false }
                }
            }
            tabs?.invoke()
        }
    }
}

@Composable
internal fun TeamsPager(
    pager: PagerState,
    labels: List<String>,
    title: String,
    onBack: () -> Unit,
    moreLabel: String,
    actions: @Composable (dismiss: () -> Unit) -> Unit,
    chatFirst: Boolean = false,
    expanded: Boolean = false,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable (page: Int, bars: PaddingValues) -> Unit
) {
    val scope = rememberCoroutineScope()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (!expanded) TeamsHeader(title, onBack, moreLabel, actions = actions, tabs = {
                BoxWithConstraints(Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(bottom = 6.dp)) {
                    val tabWidth = maxWidth / labels.size
                    Row(Modifier.horizontalScroll(rememberScrollState()).selectableGroup()) {
                        labels.forEachIndexed { index, label ->
                            val selected = index == pager.currentPage
                            val requester = remember { BringIntoViewRequester() }
                            LaunchedEffect(selected, tabWidth) { if (selected) requester.bringIntoView() }
                            val colors = MaterialTheme.colorScheme
                            Box(
                                Modifier.widthIn(min = tabWidth).heightIn(min = 48.dp)
                                    .bringIntoViewRequester(requester).clip(RoundedCornerShape(24.dp))
                                    .selectable(selected, role = Role.Tab) {
                                        scope.launch { pager.animateScrollToPage(index) }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label, style = ChatType.section, maxLines = 1,
                                    color = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                                    modifier = Modifier.background(
                                        if (selected) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                        RoundedCornerShape(20.dp)
                                    ).padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            })
        },
        bottomBar = {
            // Team chat reserves the navigation space inside ChatFrame. Its sibling
            // tabs use the same clearance as lazy content padding.
            if (chatFirst) Spacer(Modifier.height(LocalBottomSpace.current)) else bottomBar()
        }
    ) { bars ->
        // The header and New stay fixed. Capture the whole viewport once so a swipe
        // never transfers their backdrop between two partially visible pages.
        val page = LocalChatPage.current.takeUnless { expanded }
        val surface = MaterialTheme.colorScheme.surface
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize().capturePage(page).background(surface),
            userScrollEnabled = !chatFirst || pager.currentPage != 0
        ) { index ->
            // Only the embedded chat needs another source. Its composer and jump
            // button sample the message list before those controls are drawn.
            val messages = if (chatFirst && index == 0 && page != null) rememberPane(surface, page) else null
            CompositionLocalProvider(LocalChatPage provides messages) {
                if (chatFirst && index == 0) {
                    content(index, bars)
                } else {
                    // Home's floating New row already reserves the bottom system inset.
                    val sides = if (chatFirst) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                        else WindowInsetsSides.Horizontal
                    Box(Modifier.fillMaxSize()
                        .windowInsetsPadding(chatDrawingInsets().only(sides)),
                        contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 820.dp).fillMaxSize()) { content(index, bars) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TeamsList(
    bars: PaddingValues,
    introduction: @Composable () -> Unit,
    content: LazyListScope.() -> Unit
) {
    val state = rememberLazyListState()
    val bounce = rememberBouncyLazyScroll(state)
    LazyColumn(
        Modifier.fillMaxSize().then(bounce.modifier), state = state,
        userScrollEnabled = bounce.userScrollEnabled, overscrollEffect = bounce.overscrollEffect,
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = bars.calculateTopPadding() + 10.dp,
            bottom = bars.calculateBottomPadding() + 14.dp
        )
    ) {
        item("intro") { introduction() }
        content()
    }
}

@Composable
internal fun TeamsRow(first: Boolean = true, last: Boolean = true, content: @Composable () -> Unit) {
    val top = if (first) 18.dp else 4.dp
    val bottom = if (last) 18.dp else 4.dp
    Box(Modifier.fillMaxWidth().padding(bottom = if (last) 12.dp else 2.dp)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(MaterialTheme.colorScheme.surfaceContainer)) {
        content()
    }
}

@Composable
internal fun TeamsEmpty(message: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TeamsEmblemIcon(40.dp, MaterialTheme.colorScheme.primary)
        Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium)
        action?.invoke()
    }
}
