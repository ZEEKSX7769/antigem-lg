// Adapted from Mangi-11/Eta 0fbbd4b, ScaffoldPage.kt and AdaptivePageLayout.kt, GPL-3.0.
package ai.antigem.ui.settings.components

import ai.antigem.theme.ModernUi
import ai.antigem.ui.components.*
import ai.antigem.ui.navigation.BackBranch
import ai.antigem.ui.settings.LocalSettingsPresented
import ai.antigem.ui.settings.search.LocalSettingsSearchNav
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import ai.antigem.ui.settings.LocalSettingsReady
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

internal val LocalSearchInset = compositionLocalOf<() -> Float> { { 0f } }

private class PageScroll {
    var state by mutableStateOf<ScrollableState?>(null)
    fun scrollable(): Boolean = state?.let { it.canScrollBackward || it.canScrollForward } ?: true
}

private class PageInsets(val padding: PaddingValues, val scroll: PageScroll)
private val LocalPageInsets = compositionLocalOf<PageInsets?> { null }

@Composable
internal fun inSettingsPage() = LocalPageInsets.current != null

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
private fun Modifier.pageInput(active: Boolean): Modifier = hiddenWhileOffscreen(active)
    .focusProperties { onEnter = { if (!active) cancelFocusChange() } }
    .onPreviewKeyEvent { !active }
    .then(if (active) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    })

@Composable
internal fun SettingsScaffold(
    title: String,
    searchFocus: androidx.compose.ui.focus.FocusRequester,
    active: Boolean,
    settled: Boolean,
    back: () -> Unit,
    close: () -> Unit,
    search: () -> Unit,
    content: @Composable () -> Unit
) {
    val searchNav = LocalSettingsSearchNav.current
    val pending = searchNav?.target
    // A manual interaction supersedes a pending jump on a slow legacy page.
    val manual = if (searchNav == null || pending == null) Modifier else Modifier
        .pointerInput(pending.token) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                searchNav.consume(pending.token)
            }
        }.onPreviewKeyEvent { searchNav.consume(pending.token); false }
    val scroll = remember { PageScroll() }
    val state = top.yukonga.miuix.kmp.basic.rememberTopAppBarState()
    val behavior = MiuixScrollBehavior(state = state, canScroll = remember(scroll, state) {
        { state.heightOffset < 0f || scroll.scrollable() }
    })
    val scrolled by remember(scroll, state) {
        derivedStateOf { scroll.state?.canScrollBackward ?: (state.contentOffset < -1f) }
    }
    val underBar by remember(scroll, state) {
        derivedStateOf {
            scroll.state?.canScrollBackward == true || state.contentOffset < -1f || state.overscrollOffset < -1f
        }
    }
    val overlays = remember { ChatOverlays() }
    val menu = overlays.menu
    // A page remains visible during a slide after it loses input ownership. Keep
    // its header style stable, but only let the active page capture a backdrop.
    val glassEnabled = ModernUi.effects && ModernUi.effectsAvailable(LocalView.current)
    val available = active && glassEnabled
    val surface = MaterialTheme.colorScheme.surface
    val page = when {
        !available -> null
        underBar || menu != null || overlays.sheets > 0 -> rememberPane(surface)
        else -> null
    }
    val interactive = active && menu == null && overlays.sheets == 0
    LaunchedEffect(active) { if (!active) overlays.menu?.dismiss() }
    CompositionLocalProvider(
        LocalChatOverlays provides overlays,
        LocalChatLive provides available,
        LocalChatPage provides page,
        LocalChatScene provides page,
        LocalSettingsPresented provides active,
        LocalSettingsReady provides (active && settled && LocalSettingsReady.current)
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().then(manual).pageInput(active)
            .onSizeChanged { overlays.windowSize = it }.onPreviewKeyEvent(overlays::onKey)) {
            val wide = maxWidth >= 600.dp
            BackBranch(active && menu == null) {
                Scaffold(
                    modifier = Modifier.fillMaxSize().pageInput(interactive).imePadding(),
                    containerColor = surface,
                    topBar = {
                        SettingsHeader(title, wide, behavior, scrolled, glassEnabled, page.takeIf { underBar },
                            back, close, search, searchFocus)
                    }
                ) { inner ->
                    BoxWithConstraints(
                        Modifier.fillMaxSize().capturePage(page)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .scrollEndHaptic()
                            .overScrollVertical(onOffsetChanged = { state.overscrollOffset = it })
                            .nestedScroll(behavior.nestedScrollConnection)
                    ) {
                        val side = ((maxWidth - 840.dp) / 2).coerceAtLeast(0.dp)
                        // Read top padding in measurement. Collapsing the bar must not recompose the page.
                        val insets = remember(inner, side, scroll) {
                            PageInsets(object : PaddingValues by inner {
                                override fun calculateLeftPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) = side
                                override fun calculateRightPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) = side
                            }, scroll)
                        }
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val top = remember(insets, density) {
                            { with(density) { insets.padding.calculateTopPadding().toPx() } }
                        }
                        CompositionLocalProvider(LocalPageInsets provides insets, LocalSearchInset provides top, content = content)
                    }
                }
            }
            if (active) ChatMenuHost(overlays, page)
        }
    }
}

/** Compatibility boundary for bodies that still own a custom scroll surface or fixed controls. */
@Composable
internal fun LegacySettingsBody(content: @Composable () -> Unit) {
    val padding = LocalPageInsets.current?.padding ?: PaddingValues()
    Box(Modifier.fillMaxSize().padding(padding)) {
        CompositionLocalProvider(LocalSearchInset provides { 0f }, content = content)
    }
}

@Composable
internal fun settingsPadding(state: ScrollableState, gutter: Boolean, track: Boolean = true): PaddingValues {
    val scope = LocalPageInsets.current ?: return PaddingValues(if (gutter) 16.dp else 0.dp)
    if (track) DisposableEffect(scope.scroll, state) {
        scope.scroll.state = state
        onDispose { if (scope.scroll.state === state) scope.scroll.state = null }
    }
    val padding = scope.padding
    return remember(padding, gutter) {
        object : PaddingValues {
            private val extra = if (gutter) 16.dp else 0.dp
            override fun calculateLeftPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) =
                padding.calculateLeftPadding(layoutDirection) + extra
            override fun calculateRightPadding(layoutDirection: androidx.compose.ui.unit.LayoutDirection) =
                padding.calculateRightPadding(layoutDirection) + extra
            override fun calculateTopPadding() = padding.calculateTopPadding() + if (gutter) 12.dp else 0.dp
            override fun calculateBottomPadding() = padding.calculateBottomPadding() + 24.dp
        }
    }
}

@Composable
internal fun SettingsList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    spacing: androidx.compose.ui.unit.Dp = 0.dp,
    content: LazyListScope.() -> Unit
) {
    LazyColumn(
        modifier.fillMaxSize(), state = state,
        contentPadding = settingsPadding(state, true),
        verticalArrangement = Arrangement.spacedBy(spacing),
        content = content
    )
}

@Composable
internal fun Modifier.settingsScroll(state: ScrollState): Modifier =
    verticalScroll(state).padding(settingsPadding(state, false))
