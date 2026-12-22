package ai.antigem.ui.components

import ai.antigem.AppViewMode
import ai.antigem.data.preferences.BottomNavigation
import ai.antigem.data.preferences.NavigationSize
import ai.antigem.i18n.L
import ai.antigem.theme.isAppInDarkTheme
import ai.antigem.theme.LocalUiSurfaceConfig
import ai.antigem.ui.foundation.LocalReducedMotion
import ai.antigem.ui.navigation.LocalBranchActive
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassShape
import kotlin.math.abs

/** Extra clearance only. Each page continues to own its system and keyboard insets. */
internal val LocalBottomSpace = compositionLocalOf { 0.dp }
internal val LocalBottomBar = compositionLocalOf<BottomBarLayout?> { null }

// All three hosts place the same tab track relative to the window's safe edges.
internal val BottomBarSidePadding = 12.dp
internal val BottomBarVerticalPadding = 8.dp
private val TabInset = 4.dp
private val DividerHeight = 5.dp

// Allow for the chat column's 820 dp cap even with all ten destinations pinned.
private fun navigationPanelWidth(count: Int) =
    minOf(80.dp * count + TabInset * 2, 820.dp - BottomBarSidePadding * 2)

/** Only the main window's chat and browser panes host their own tabs. */
internal class EmbeddedNavigation(
    val tabHeight: Dp,
    val pins: List<String>,
    val haptics: Boolean,
    val onOpen: (String) -> Unit,
    val onOverview: () -> Unit
) {
    val panelWidth = navigationPanelWidth(pins.size)
    val height = tabHeight + DividerHeight
}

internal val LocalEmbeddedNavigation = compositionLocalOf<EmbeddedNavigation?> { null }

@Composable
internal fun embeddedTabHeight(): Dp = LocalEmbeddedNavigation.current?.height ?: 0.dp

@Composable
internal fun embeddedTabClearance(): Dp {
    val height = embeddedTabHeight()
    return if (height > 0.dp) height + BottomBarVerticalPadding else 0.dp
}

/** The host supplies the surface and rim. Only chat has a backdrop for the lens. */
@Composable
internal fun EmbeddedTabs(active: AppViewMode, modifier: Modifier = Modifier) {
    val nav = LocalEmbeddedNavigation.current ?: return
    val page = if (active == AppViewMode.CHAT) LocalChatPage.current else null
    val pages = nav.pins.mapNotNull(::overviewPage)
    val colors = MaterialTheme.colorScheme
    val line = colors.onSurface.copy(alpha = .14f)
    val clear = line.copy(alpha = 0f)
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(DividerHeight)) {
            Spacer(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(
                0f to clear, .12f to line, .88f to line, 1f to clear
            )))
        }
        Box(Modifier.widthIn(max = nav.panelWidth).fillMaxWidth().height(nav.tabHeight)
            .padding(horizontal = TabInset).clip(RoundedCornerShape(16.dp))) {
            NavigationTabs(pages, active, nav.haptics, page,
                colors.onSurface, colors.primary, nav.onOpen, nav.onOverview)
        }
    }
}

internal class BottomBarLayout(
    val height: Dp,
    val space: Dp,
    val scroll: ScrollState,
    val owner: View,
    val ime: WindowInsets,
    val covers: MutableIntState,
    val terminalPanes: MutableMap<AppViewMode, Unit>
)

// IDE and Run stay composed while offscreen. Track each independently and only
// use the terminal palette while the terminal actually occupies the lower edge.
@Composable
internal fun TerminalBottomEdge(pane: AppViewMode) {
    val panes = LocalBottomBar.current?.terminalPanes ?: return
    DisposableEffect(panes, pane) {
        panes[pane] = Unit
        onDispose { panes.remove(pane) }
    }
}

// A dialog inherits the page's composition locals but has its own window and keyboard.
@Composable
private fun bottomBarIme(): WindowInsets? {
    val bar = LocalBottomBar.current ?: return null
    return if (LocalView.current === bar.owner) bar.ime else null
}

// Chat and terminal already use the destination height in windows without a bar.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun pageImeTarget(): WindowInsets = bottomBarIme() ?: WindowInsets.imeAnimationTarget

@Composable
internal fun Modifier.pageImePadding(): Modifier =
    windowInsetsPadding(bottomBarIme() ?: WindowInsets.ime)

@Composable
internal fun pageDrawingInsets(): WindowInsets {
    val ime = bottomBarIme() ?: return WindowInsets.safeDrawing
    return WindowInsets.systemBars.union(WindowInsets.displayCutout).union(ime)
}

@Composable
internal fun CoverBottomBar(covered: Boolean) {
    val covers = LocalBottomBar.current?.covers ?: return
    if (covered) DisposableEffect(covers) {
        covers.intValue++
        onDispose { covers.intValue-- }
    }
}

private fun BottomNavigation.barHeight(): Dp = when (size) {
    NavigationSize.COMPACT -> 48.dp
    NavigationSize.DEFAULT -> 56.dp
    NavigationSize.LARGE -> 64.dp
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun rememberBottomBar(
    config: BottomNavigation,
    terminalPanes: MutableMap<AppViewMode, Unit>
): BottomBarLayout? {
    if (!config.enabled) return null
    val density = LocalDensity.current
    val height = config.barHeight()
    val keyboard = WindowInsets.imeAnimationTarget.getBottom(density)
    val bottom = WindowInsets.systemBars.getBottom(density)
    val remaining = LocalWindowInfo.current.containerSize.height - maxOf(keyboard, bottom) -
        WindowInsets.statusBars.getTop(density)
    val show = keyboard <= bottom || (!config.hideWithKeyboard &&
        remaining >= with(density) { (height + 180.dp).roundToPx() })
    val owner = LocalView.current
    val scroll = rememberScrollState()
    val covers = remember { mutableIntStateOf(0) }
    // Insets can change between composition and measure. Freeze the same pixel
    // value that chose the tab visibility so a frame never uses both heights.
    return remember(height, show, scroll, owner, keyboard, terminalPanes) {
        BottomBarLayout(height, if (show) height + BottomBarVerticalPadding * 2 else 0.dp,
            scroll, owner, WindowInsets(bottom = keyboard), covers, terminalPanes)
    }
}

@Composable
internal fun BoxScope.BottomNavigationBar(
    config: BottomNavigation,
    pins: List<String>,
    active: AppViewMode?,
    covered: Boolean,
    surface: Color,
    onOpen: (String) -> Unit,
    onOverview: () -> Unit
) {
    val bar = LocalBottomBar.current ?: return
    if (covered || bar.covers.intValue > 0 || bar.space == 0.dp) return
    val page = when (active) {
        // These pages end above the bar. Their sources still serve the side pills.
        AppViewMode.RUN, AppViewMode.NETWORK -> null
        else -> LocalNavigationGlass.current?.backdrop
    }
    val insets = pageDrawingInsets()
    // Only Notes and Files scroll unmasked rows under the capsule.
    val fade = if (active != AppViewMode.NOTES && active != AppViewMode.FILES) Modifier else remember(surface) {
        Modifier.background(Brush.verticalGradient(
            0f to surface.copy(alpha = 0f), .38f to surface.copy(alpha = .26f),
            1f to surface.copy(alpha = .86f)
        ))
    }
    // Remove the surface in the same frame as its space, including on Back.
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .windowInsetsPadding(insets.only(WindowInsetsSides.Bottom))
            .then(fade)
            .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = BottomBarSidePadding, vertical = BottomBarVerticalPadding),
        contentAlignment = Alignment.Center
    ) {
        val customPalette = active == AppViewMode.IDE || active == AppViewMode.TERMINAL || active == AppViewMode.RUN
        NavigationCapsule(config, pins, active, bar.height, page, surface, onOpen, onOverview, customPalette)
    }
}

/** A preview owns only its highlighted tab, never the app's navigation or haptics. */
@Composable
internal fun BottomNavigationPreview(config: BottomNavigation, pins: List<String>, page: ChatBackdrop?) {
    var current by remember(pins) { mutableStateOf(pins.first()) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        NavigationCapsule(config.copy(haptics = false), pins, overviewPage(current)?.mode,
            config.barHeight(), page,
            surface = if (page == null) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface,
            onOpen = { current = it }, onOverview = null)
    }
}

// Miuix's stock bar clamps a missing selection to index zero and disables shading.
// Share its material with the rest of AntiGem's liquid panels, including the optional lens.
@Composable
private fun Modifier.navigationSurface(page: ChatBackdrop?, surface: Color, ink: Color): Modifier {
    if (page == null) {
        val rim = Brush.verticalGradient(listOf(ink.copy(alpha = .26f), ink.copy(alpha = .08f), ink.copy(alpha = .15f)))
        val light = Brush.verticalGradient(listOf(ink.copy(alpha = .09f), ink.copy(alpha = .035f)))
        return background(surface, CircleShape)
            .background(light, CircleShape)
            .border(.8.dp, rim, CircleShape)
    }
    val corner = CircleShape.topStart
    return appGlassPanel(
        backdrop = page,
        shape = remember { GlassShape(corner, corner, corner, corner, smoothing = 0f) },
        style = GlassDefaults.style(isAppInDarkTheme()),
        material = GlassNavigationBarDefaults.material(),
        stroke = GlassNavigationBarDefaults.stroke(),
        shadow = null
    ).background(surface.copy(alpha = .24f), CircleShape)
}

@Composable
private fun NavigationCapsule(
    config: BottomNavigation,
    pins: List<String>,
    active: AppViewMode?,
    height: Dp,
    page: ChatBackdrop?,
    surface: Color,
    onOpen: (String) -> Unit,
    onOverview: (() -> Unit)?,
    customPalette: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val pages = pins.mapNotNull(::overviewPage)
    if (pages.isEmpty()) return
    // Editor and terminal palettes can be independent of the app's day/night mode.
    val ink = when {
        !customPalette -> colors.onSurface
        surface.luminance() > .18f -> Color.Black
        else -> Color.White
    }
    val accent = if (customPalette) lerp(colors.primary, ink, .55f) else colors.primary
    Box(Modifier.widthIn(max = navigationPanelWidth(pages.size)).fillMaxWidth().height(height)
        .navigationSurface(page, surface, ink).clip(CircleShape).padding(horizontal = TabInset)) {
        NavigationTabs(pages, active, config.haptics, page, ink, accent, onOpen, onOverview)
    }
}

/** Keep the whole group in a single row. A quick swipe scrolls overflowing tabs,
 * while a stationary hold before dragging always moves the lens. */
@Composable
private fun NavigationTabs(
    pages: List<OverviewPage>,
    active: AppViewMode?,
    haptics: Boolean,
    page: ChatBackdrop?,
    ink: Color,
    accent: Color,
    onOpen: (String) -> Unit,
    onOverview: (() -> Unit)?
) {
    if (pages.isEmpty()) return
    val index = pages.indexOfFirst { it.mode == active }
    // Retained panes share the visible range. Only the foreground pane may
    // scroll a newly selected tab into view. The Settings preview stays local.
    val scroll = LocalBottomBar.current?.scroll ?: rememberScrollState()
    val foreground = LocalBranchActive.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val count = pages.size
        val track = maxOf(maxWidth, 48.dp * count)
        val overflow = track > maxWidth
        val viewport = constraints.maxWidth
        val trackPx = with(LocalDensity.current) { track.roundToPx() }
        // Scroll only when the active icon would otherwise be clipped. Logical
        // scroll offsets count from the start in both layout directions.
        LaunchedEffect(foreground, index, count, trackPx, viewport) {
            if (!foreground || index < 0 || !overflow) return@LaunchedEffect
            val left = index * trackPx / count
            val right = (index + 1) * trackPx / count
            if (left < scroll.value || right > scroll.value + viewport) {
                val centered = (left + right - viewport) / 2
                scroll.animateScrollTo(centered.coerceIn(0, trackPx - viewport))
            }
        }
        Box(Modifier.fillMaxSize().horizontalScroll(scroll, enabled = overflow)) {
            Box(Modifier.width(track).fillMaxHeight()) {
                SlidingTabs(pages, index, scroll.takeIf { overflow }, haptics, page, ink, accent, onOpen, onOverview)
            }
        }
    }
}

@Composable
private fun SlidingTabs(
    pages: List<OverviewPage>,
    selected: Int,
    scroll: ScrollState?,
    haptics: Boolean,
    page: ChatBackdrop?,
    ink: Color,
    accent: Color,
    onOpen: (String) -> Unit,
    onOverview: (() -> Unit)?
) {
    val feedback = LocalHapticFeedback.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val reduced = LocalReducedMotion.current
    val open by rememberUpdatedState(onOpen)
    val count = pages.size
    var pressed by remember { mutableIntStateOf(-1) }
    var held by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    val active = if (pressed >= 0) pressed else selected
    // Hold the last position while fading out for Settings or an unpinned page.
    var last by remember { mutableIntStateOf(selected.coerceAtLeast(0)) }
    if (active >= 0 && last != active) SideEffect { last = active }
    val target = when {
        pressed >= 0 && !reduced -> finger
        active >= 0 -> active.toFloat()
        else -> last.toFloat()
    }
    val center = animateFloatAsState(target, spring(.79f, if (pressed >= 0) 1150f else 500f),
        visibilityThreshold = .001f, label = "Tab position")
    val lift = animateFloatAsState(if (held) 1f else if (pressed >= 0) .55f else 0f,
        spring(.71f, 650f), label = "Tab pressure")
    val visibility = animateFloatAsState(if (active >= 0) 1f else 0f, tween(120), label = "Tab selection")
    val edge = remember(accent) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = .48f), accent.copy(alpha = .08f),
            accent.copy(alpha = .24f)))
    }
    // TalkBack reserves two-finger gestures. Offer the same overview action on
    // each real tab, without adding another destination or focus stop.
    val actions = if (onOverview == null) emptyList() else listOf(
        CustomAccessibilityAction(L.components.pageOverview.pages) { onOverview(); true }
    )
    // Only the moving lens needs a second sample. Use the existing page directly,
    // keeping the symbols above it and out of its own backdrop.
    val lens = if (page != null && pressed >= 0 && LocalUiSurfaceConfig.current.liquid != null) {
        Modifier.uiGlassPanel(page, CircleShape)
    } else Modifier
    val gloss = remember(accent, pressed >= 0) {
        val down = pressed >= 0
        Brush.verticalGradient(listOf(
            Color.White.copy(alpha = if (down) .25f else .11f),
            accent.copy(alpha = if (down) .14f else .09f),
            accent.copy(alpha = if (down) .24f else .16f)
        ))
    }
    // One pointer owner. A hold lifts the lens, crossing a slot only previews it,
    // and a cancelled or multi-touch gesture leaves history untouched.
    Box(Modifier.fillMaxSize().selectableGroup().pointerInput(pages, rtl, scroll, haptics, feedback) {
        coroutineScope {
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                // When the row overflows, leave the down event available to
                // horizontalScroll. We claim a selection on release or after a hold.
                if (scroll == null) down.consume()
                val tabs = TabDrag(count, size.width, rtl, down.position.x)
                finger = tabs.initial.toFloat()
                pressed = tabs.initial
                val timeout = viewConfiguration.longPressTimeoutMillis
                val hold = launch {
                    delay(timeout)
                    held = true
                    if (haptics) feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                var dragging = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.singleOrNull() ?: break
                        if (change.id != down.id || change.isConsumed) break
                        val x = change.position.x
                        if (!dragging) {
                            val travel = change.position - down.position
                            val slop = viewConfiguration.touchSlop
                            if (abs(travel.y) > slop && abs(travel.y) > abs(travel.x)) break
                            if (abs(travel.x) > slop) {
                                if (scroll != null && !held) break
                                dragging = true
                                hold.cancel()
                                held = true
                            }
                        }
                        if (dragging) {
                            finger = tabs.lensAt(x)
                            val next = tabs.indexAt(x)
                            if (next != pressed) {
                                pressed = next
                                if (haptics) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        if (!change.pressed) {
                            val released = change.changedToUp()
                            change.consume()
                            // Pointer coordinates are local to the full track. Releasing
                            // beyond its visible edge must not activate a hidden tab.
                            val start = when {
                                scroll == null -> 0
                                rtl -> scroll.maxValue - scroll.value
                                else -> scroll.value
                            }
                            val end = start + size.width - (scroll?.maxValue ?: 0)
                            val margin = if (scroll == null) viewConfiguration.touchSlop else 0f
                            if (released && change.position.y in (-size.height * .5f)..(size.height * 1.5f) &&
                                x in (start - margin)..(end + margin)) {
                                if (haptics && !held) feedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                                open(pages[pressed].id)
                            }
                            break
                        }
                        if (dragging) change.consume()
                    }
                } finally {
                    hold.cancel()
                    held = false
                    pressed = -1
                }
            }
        }
    }) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(1f / count).padding(vertical = 4.dp).graphicsLayer {
            val pressure = lift.value
            translationX = center.value * size.width * if (rtl) -1f else 1f
            scaleX = 1f + .06f * pressure + abs(target - center.value).coerceAtMost(.85f) * .19f
            scaleY = 1f + .14f * pressure
            alpha = visibility.value
        }.then(lens).background(gloss, CircleShape)
            .border(1.dp, edge, CircleShape))
        Row(Modifier.fillMaxSize()) {
            pages.forEachIndexed { index, tab ->
                val highlighted = active == index
                val tint = if (highlighted) accent else ink.copy(alpha = .78f)
                var focused by remember { mutableStateOf(false) }
                Box(
                    Modifier.weight(1f).fillMaxHeight().onFocusChanged { focused = it.isFocused }
                        .then(if (focused) Modifier.border(2.dp, accent, CircleShape) else Modifier)
                        .semantics { customActions = actions }
                        .selectable(selected == index, role = Role.Tab) { open(tab.id) }
                        .graphicsLayer {
                            val scale = if (highlighted) 1f + lift.value * .08f else 1f
                            scaleX = scale
                            scaleY = scale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(tab.icon, tab.label, Modifier.size(25.dp), tint)
                }
            }
        }
    }
}
