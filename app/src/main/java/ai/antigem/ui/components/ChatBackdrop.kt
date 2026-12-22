package ai.antigem.ui.components

import ai.antigem.AppViewMode
import ai.antigem.ui.foundation.LocalUiWindowChrome
import ai.antigem.theme.LocalUiSurfaceConfig
import ai.antigem.theme.ModernUi
import ai.antigem.theme.isAppInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.*

/** The two floating navigation controls live above the pages. Share the
 * visible pane's source, never a capture containing either floating control. */
internal class NavigationGlass(val mode: AppViewMode?, val page: ChatBackdrop?) {
    var chat by mutableStateOf<ChatBackdrop?>(null)
    var historyVisible by mutableStateOf(false)
    val backdrop get() = if (mode == AppViewMode.CHAT) chat.takeUnless { historyVisible } else page
}

internal val LocalNavigationGlass = compositionLocalOf<NavigationGlass?> { null }

@Composable
internal fun rememberNavigationGlass(mode: AppViewMode?, covered: Boolean, surface: Color): NavigationGlass? {
    if (covered || mode == AppViewMode.PRIVATE_SPACE ||
        !ModernUi.effects || !ModernUi.effectsAvailable(LocalView.current)) return null
    // Settings has its own header capture and no app navigation layer.
    // Chat records its content. History is always solid. Native editors, terminals
    // and WebViews use a themed backing rather than sampling a different layer.
    val page = when (mode) {
        AppViewMode.CHAT, AppViewMode.IDE, AppViewMode.TERMINAL, AppViewMode.BROWSER -> null
        else -> key(mode) { rememberPane(surface) }
    }
    return remember(mode, page) { NavigationGlass(mode, page) }
}

// Button material adapted from Mangi-11/Eta 0fbbd4b, ConversationPaneChrome.kt.
// Keep the original gesture owner for drag, double-tap and position locking.
@Composable
internal fun Modifier.navigationPillGlass(shape: CornerBasedShape, page: ChatBackdrop?): Modifier {
    if (page == null) {
        val colors = MaterialTheme.colorScheme
        return background(colors.surfaceContainer, shape)
            .border(.5.dp, colors.outline.copy(alpha = .5f), shape)
    }
    val lens = remember(shape) {
        GlassShape(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart, smoothing = 0f)
    }
    return appGlassPanel(
        backdrop = page, shape = lens, style = GlassDefaults.style(isAppInDarkTheme()),
        material = GlassTopAppBarDefaults.buttonMaterial(),
        stroke = GlassTopAppBarDefaults.buttonStroke(),
        shadow = GlassShadows.Regular
    )
}

@Composable
internal fun Modifier.nativeChatContent(): Modifier {
    val pane = LocalChatPage.current ?: return this
    val slot = remember { Any() }
    DisposableEffect(pane, slot) { onDispose { pane.nativeSlots.remove(slot) } }
    return onGloballyPositioned { coordinates ->
        val rect = if (coordinates.isAttached) coordinates.boundsInWindow() else Rect.Zero
        if (rect.isEmpty) pane.nativeSlots.remove(slot) else pane.nativeSlots[slot] = rect
    }
}

@Composable
internal fun ChatWindow(
    visible: Boolean,
    pageVisible: Boolean,
    conversation: String,
    agent: ai.antigem.domain.model.AgentKind,
    content: @Composable BoxScope.() -> Unit
) {
    val overlays = remember { ChatOverlays() }
    val view = LocalView.current
    val available = ModernUi.effectsAvailable(view)
    val live = visible && ModernUi.effects && available
    val surface = MaterialTheme.colorScheme.surface
    LaunchedEffect(visible) { if (!visible) overlays.menu?.dismiss() }
    val page = if (live && pageVisible) key(conversation) { rememberPane(surface) } else null
    val navigation = LocalNavigationGlass.current
    if (navigation?.mode == AppViewMode.CHAT && page != null) {
        DisposableEffect(navigation, page) {
            navigation.chat = page
            onDispose { if (navigation.chat === page) navigation.chat = null }
        }
    }
    // Unlike an arbitrary draw observer, these consumers have an explicit lifetime. Hold the
    // scene for a short handoff between panels, with no timer while idle or effects are off.
    val demand = overlays.menu?.let { it.kind != ChatMenuKind.History } == true || overlays.sheets > 0
    val scene = if (live) {
        var retained by remember { mutableStateOf(false) }
        LaunchedEffect(demand) {
            if (!demand && retained) delay(350)
            retained = demand
        }
        if (demand || retained) rememberPane(surface, page) else null
    } else null
    CompositionLocalProvider(
        LocalUiSurfaceConfig provides ModernUi.surfaceConfig(available),
        LocalChatOverlays provides overlays,
        LocalChatLive provides live,
        LocalChatKey provides conversation,
        LocalChatPage provides page,
        LocalChatScene provides scene
    ) {
        Box(
            Modifier.fillMaxSize().background(surface).onPreviewKeyEvent(overlays::onKey)
                .onGloballyPositioned { coordinates ->
                    // The activities handle rotation in place. Read the laid-out window
                    // before safe padding, even when there isn't a menu on screen.
                    val decor = view.rootView
                    overlays.windowSize = if (decor.width > 0 && decor.height > 0)
                        IntSize(decor.width, decor.height) else coordinates.size
                }
        ) {
            Box(
                Modifier.fillMaxSize().capturePage(scene).background(surface)
                    .hiddenWhileOffscreen(overlays.menu == null)
            ) {
                ProvideComposerChoices(agent) { content() }
            }
            // Tabs in the composer belong to the page. The modal host stays
            // above them and a tap outside an open menu still dismisses it.
            if (LocalEmbeddedNavigation.current == null) {
                CoverBottomBar(visible && (overlays.menu != null || overlays.sheets > 0 || overlays.dismissSlash != null))
            }
            if (visible) {
                val chrome = LocalUiWindowChrome.current
                val clearance = if (overlays.menu?.kind == ChatMenuKind.Actions) embeddedTabClearance() else 0.dp
                val menuChrome = remember(chrome, clearance) {
                    if (clearance == 0.dp) chrome else chrome.copy(
                        safeDrawingInsets = chrome.safeDrawingInsets.add(WindowInsets(bottom = clearance))
                    )
                }
                CompositionLocalProvider(LocalUiWindowChrome provides menuChrome) {
                    ChatMenuHost(overlays, scene)
                }
            }
        }
    }
}
