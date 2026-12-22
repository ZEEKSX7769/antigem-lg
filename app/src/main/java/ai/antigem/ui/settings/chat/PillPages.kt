package ai.antigem.ui.settings.chat

import ai.antigem.data.preferences.AuthPreferences
import ai.antigem.data.preferences.PillMode
import ai.antigem.ui.components.PageOverviewPillIcon
import ai.antigem.ui.components.navigationPillGlass
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import ai.antigem.data.preferences.SwitcherAppearance
import ai.antigem.data.preferences.EdgeExpansion
import ai.antigem.ui.components.EdgeGrip
import ai.antigem.ui.components.EdgeDock
import ai.antigem.ui.components.FloatingSwitcherItemButton
import ai.antigem.i18n.L
import ai.antigem.ui.components.floatingSwitcherHandleIcon
import ai.antigem.ui.settings.*
import ai.antigem.ui.settings.SettingsSection.*
import ai.antigem.ui.settings.components.*
import ai.antigem.ui.settings.home.DirectoryLinks
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchTarget
import ai.antigem.ui.settings.search.searchableSetting
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
internal fun FloatingPillsSubScreen(
    floatingSwitcherOrientation: String,
    floatingSwitcherItems: List<String>,
    floatingSwitcherAutoCollapseSec: Int,
    floatingSwitcherHandleIcon: String,
    section: SettingsSection,
    open: (SettingsSection) -> Unit,
    onSetFloatingSwitcherOrientation: (String) -> Unit,
    onSetFloatingSwitcherHandleIcon: (String) -> Unit,
    onSetFloatingSwitcherItems: (List<String>) -> Unit,
    onSetFloatingSwitcherAutoCollapseSec: (Int) -> Unit,
    onResetFloatingSwitcherPosition: () -> Unit
) {
    val mode = rememberPageOverviewMode()
    val isEdgeHandle = rememberFloatingSwitcherStyle().equals("RIGHT_EDGE", ignoreCase = true)

    val netcapOn by ai.antigem.data.netcap.NetcapFeature.active.collectAsState()
    ai.antigem.ui.settings.search.searchDependency(section == PILL_PAGES && !netcapOn,
        "settings.dialog.customizeIconsOrder", L.settings.dialog.customizeIconsOrder) { it == "netcap.ui.switcherLabel" }
    val visible = floatingSwitcherItems.filter { it != "network" || netcapOn }
    var resetCount by remember { mutableIntStateOf(0) }
    var draft by remember(section, mode) { mutableStateOf<Float?>(null) }
    var styleDraft by remember(section, isEdgeHandle, mode) { mutableStateOf<SwitcherAppearance?>(null) }
    Column(Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)) {
        when (section) {
            PILL_HANDLE -> {
                val saved = rememberSwitcherAppearance()
                val style = styleDraft ?: saved
                SwitcherStyleAndSizeOptions(floatingSwitcherHandleIcon, isEdgeHandle, mode.hasPanel, style,
                    setDraft = { styleDraft = it },
                    symbol = {
                        SearchableSetting(SettingsSection.PILL_HANDLE, L.settings.dialog.collapsedIcon,
                            hint = L.settings.dialog.theIconOnTheSmallHandle, keywords = "switcher handle pill symbol") {
                            Column {
                                SettingsGroupLabel(L.settings.dialog.collapsedIcon)
                                SymbolPicker(floatingSwitcherHandleIcon, onSetFloatingSwitcherHandleIcon)
                            }
                        }
                    },
                    behavior = {
                        SearchableSetting(SettingsSection.PILL_HANDLE, L.settings.dialog.layoutOrientation,
                            keywords = "switcher vertical horizontal direction") {
                            SettingsChoice(L.settings.dialog.layoutOrientation, floatingSwitcherOrientation.uppercase(),
                                listOf("VERTICAL" to L.settings.dialog.vertical, "HORIZONTAL" to L.settings.dialog.horizontal),
                                onSetFloatingSwitcherOrientation)
                        }
                        SettingsRule()
                        SearchableSetting(SettingsSection.PILL_HANDLE, L.settings.dialog.autoCollapseTimeout,
                            hint = L.settings.dialog.automaticallyCollapsesIntoASmallHandle, keywords = "timeout never") {
                            SettingsChoice(L.settings.dialog.autoCollapseTimeout, floatingSwitcherAutoCollapseSec,
                                listOf(0, 3, 5, 10, 15).map {
                                    it to if (it == 0) L.common.never else L.settings.chrootSettingsScreens.ageSeconds(it)
                                }, onSetFloatingSwitcherAutoCollapseSec)
                        }
                    }
                ) {
                    SettingsPreview {
                        PillExample(section, floatingSwitcherHandleIcon, visible, isEdgeHandle,
                            floatingSwitcherOrientation, appearance = style, mode = mode)
                        if (!mode.hasPanel) Text(L.settings.personal.panel, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!mode.hasPanel) Box(Modifier.searchTarget(SettingsSection.PILL_HANDLE, L.settings.personal.pillAction)) {
                        DirectoryLinks(PILL_OVERVIEW to Icons.Outlined.TouchApp, open = open)
                    }
                }
                if (!mode.hasPanel) {
                    ai.antigem.ui.settings.search.searchDependency(true, "settings.personal.pillAction",
                        L.settings.personal.pillAction) {
                        it == "settings.personal.pageIcons" ||
                            it == "settings.dialog.layoutOrientation" || it == "settings.dialog.autoCollapseTimeout" ||
                            it == "settings.switcherOverviewSettings.iconSize" ||
                            (isEdgeHandle && (it == "settings.switcherOverviewSettings.expansionLayout" ||
                                it == "settings.switcherOverviewSettings.tryHandle"))
                    }
                }
            }
            PILL_OVERVIEW -> SwitcherPageOverviewOptions(mode, draft, { draft = it }) {
                SettingsPreview {
                    PillExample(section, floatingSwitcherHandleIcon, visible, isEdgeHandle,
                        floatingSwitcherOrientation, draft, mode = mode)
                }
            }
            PILL_POSITION -> {
                key(resetCount) { PositionTrial(floatingSwitcherHandleIcon, isEdgeHandle, mode.separateOverview) }
                SwitcherBehaviorAndLockOptions(mode.hasPanel)
                SettingsCardRow {
                    TextButton({
                        resetCount++
                        onResetFloatingSwitcherPosition()
                    }, Modifier.searchableSetting(SettingsSection.PILL_POSITION,
                        L.settings.dialog.resetScreenPositionToRightCenter, keywords = "switcher pill move back").fillMaxWidth()) {
                        Text(L.settings.dialog.resetScreenPositionToRightCenter)
                    }
                }
                if (!mode.separateOverview) {
                    ai.antigem.ui.settings.search.searchDependency(true, "settings.personal.pillAction",
                        L.settings.personal.pillAction) { it == "settings.personal.trialPill" }
                    Box(Modifier.searchTarget(SettingsSection.PILL_POSITION, L.settings.personal.pillAction)) {
                        DirectoryLinks(PILL_OVERVIEW to Icons.Outlined.TouchApp, open = open)
                    }
                }
            }
            PILL_PAGES -> {
                SettingsPreview {
                    PillExample(section, floatingSwitcherHandleIcon, visible, isEdgeHandle, floatingSwitcherOrientation, mode = mode)
                }
                Column(Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.settings.dialog.customizeIconsOrder,
                    keywords = "switcher reorder hide pages items")) {
                    SettingsGroupLabel(L.settings.dialog.customizeIconsOrder)
                    // Network only while the Network Interceptor is on (Settings → Network Interceptor)
                    val allAvailable = ai.antigem.data.preferences.BottomNavigation.pages
                        .filter { it != "network" || netcapOn }
                    fun save(updated: List<String>) {
                        val next = updated.toMutableList()
                        // An unavailable page retains its saved slot while the rest are edited.
                        if (!netcapOn && "network" in floatingSwitcherItems) {
                            next.add(floatingSwitcherItems.indexOf("network").coerceAtMost(next.size), "network")
                        }
                        onSetFloatingSwitcherItems(next)
                    }
                    OrderGroups(visible, allAvailable, minShown = 1, save = ::save) { itemId ->
                        val itemLabel = pillPageTitle(itemId)
                        val target = when (itemId) {
                            "chat" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.common.chat)
                            "ide" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.settings.dialog.ideCodeEditor)
                            "terminal" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.common.terminal)
                            "browser" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.settings.dialog.webBrowser)
                            "notes" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.common.notesToDos)
                            "files" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.settings.dialog.filesFileExplorer)
                            "run" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.settings.dialog.runBuildRunCommands)
                            "private" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.privateSpace.settings.switcherLabel)
                            "network" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.netcap.ui.switcherLabel)
                            "teams" -> Modifier.searchableSetting(SettingsSection.PILL_PAGES, L.common.teams)
                            else -> Modifier
                        }
                        OrderItem(itemLabel, pillPageIcon(itemId), target)
                    }
                }
            }
            else -> Unit
        }
    }
}

internal fun pillPageTitle(itemId: String) = when (itemId) {
    "chat" -> L.common.chat
    "ide" -> L.settings.dialog.ideCodeEditor
    "terminal" -> L.common.terminal
    "browser" -> L.settings.dialog.webBrowser
    "notes" -> L.common.notesToDos
    "files" -> L.settings.dialog.filesFileExplorer
    "run" -> L.settings.dialog.runBuildRunCommands
    "private" -> L.privateSpace.settings.switcherLabel
    "network" -> L.netcap.ui.switcherLabel
    "teams" -> L.common.teams
    else -> itemId
}

internal fun pillPageIcon(itemId: String) = when (itemId) {
    "chat" -> Icons.Outlined.ChatBubbleOutline
    "ide" -> Icons.Outlined.Code
    "terminal" -> Icons.Outlined.Terminal
    "browser" -> Icons.Outlined.Language
    "notes" -> Icons.Outlined.EditNote
    "files" -> Icons.Outlined.FolderOpen
    "run" -> Icons.Outlined.PlayCircle
    "private" -> Icons.Outlined.Shield
    "network" -> Icons.Outlined.SwapVert
    "teams" -> Icons.Outlined.Groups
    else -> Icons.Outlined.ChatBubbleOutline
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SymbolPicker(id: String, change: (String) -> Unit) {
    val names = listOf(L.settings.alpha.spark, L.settings.alpha.grid, L.settings.alpha.apps,
        L.settings.alpha.dashboard, L.settings.alpha.widgets, L.settings.alpha.layers,
        L.settings.alpha.hub, L.settings.alpha.drag, L.settings.alpha.arrow)
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.Center) {
        ai.antigem.ui.components.FloatingSwitcherHandleIcons.forEachIndexed { i, (key, icon) ->
            val selected = id == key
            Box(Modifier.size(54.dp).settingsFocusRing().selectable(selected, role = Role.RadioButton) { change(key) },
                contentAlignment = Alignment.Center) {
                Icon(icon, names[i], Modifier.size(24.dp), tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(15.dp).align(Alignment.BottomEnd), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun pillPrefs(): AuthPreferences {
    val context = LocalContext.current
    return remember(context) { AuthPreferences(context) }
}

/** Keep the main and optional second pill in separate rows, each paired with
 * the action it actually performs. Never request a snapshot for Settings. */
@Composable
internal fun PillExample(
    section: SettingsSection, handle: String, pages: List<String>, edge: Boolean,
    orientation: String, draft: Float? = null,
    appearance: SwitcherAppearance = rememberSwitcherAppearance(),
    mode: PillMode = rememberPageOverviewMode()
) {
    val prefs = pillPrefs()
    val layout by prefs.pageOverviewLayout.collectAsState(initial = prefs.getPageOverviewLayoutSync())
    val own by prefs.overviewPillScale.collectAsState(initial = prefs.getOverviewPillScaleSync())
    val vertical = orientation.equals("VERTICAL", true)
    val handleEditor = section == PILL_HANDLE
    val pagesEditor = section == PILL_PAGES
    val overviewLabel = when (layout) {
        "FIT" -> L.settings.switcherOverviewSettings.fitScreen
        "LIST" -> L.common.list
        else -> L.settings.switcherOverviewSettings.largeCards
    }
    val panelLabel = if (vertical) L.settings.dialog.vertical else L.settings.dialog.horizontal
    val main = if (edge) L.settings.switcherOverviewSettings.pillStyleRightEdge + " · " + appearance.design.label()
        else L.settings.switcherOverviewSettings.pillStyleFloating
    when {
        pagesEditor && mode.separateOverview -> Text(L.settings.personal.bothPages, style = MaterialTheme.typography.bodyMedium)
        handleEditor && mode.separateOverview -> Text(mode.label() + " · " + L.settings.personal.mainPill,
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        else -> Text(mode.label(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
    if (handleEditor && edge && mode.hasPanel) {
        Text(listOf(appearance.design.label(), appearance.expansion.label(), panelLabel).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium)
        EdgeExample(appearance, pages, vertical)
        return
    }
    @Composable fun mapping(overview: Boolean, second: Boolean = false) {
        val source = if (second) L.settings.personal.overviewPill else main
        val target = if (overview) L.settings.dialog.pillGroupOverview else L.settings.personal.pageIcons
        val detail = when {
            overview -> overviewLabel
            edge -> appearance.expansion.label() + " · " + panelLabel
            else -> panelLabel
        }
        val description = listOf(source, target, detail, pages.joinToString { pillPageTitle(it) }).joinToString(" · ")
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!pagesEditor) {
                Box(Modifier.width(68.dp).height(if (handleEditor && edge) 132.dp else 76.dp)
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                    contentAlignment = if (!second && edge) AbsoluteAlignment.CenterRight else Alignment.Center) {
                    Handle(handle, edge && !second, if (second) draft ?: own else appearance.pillScale,
                        Modifier, own = second, appearance = if (handleEditor) appearance
                            else appearance.copy(edgeScale = appearance.edgeScale * .55f))
                }
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!pagesEditor) Text(source, style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(target + " · " + detail, style = MaterialTheme.typography.bodyMedium)
                if (overview) OverviewThumbnail(layout, pages)
                else IconStripExample(pages, vertical, appearance.iconScale)
            }
        }
    }
    mapping(overview = !mode.hasPanel)
    if (mode.separateOverview && !handleEditor) {
        SettingsRule(0.dp)
        mapping(overview = true, second = true)
    }
}

@Composable
private fun IconStripExample(pages: List<String>, vertical: Boolean, scale: Float) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        val size = 26.dp * scale
        val capacity = (((if (vertical) 108.dp else maxWidth) - 8.dp) / size).toInt().coerceAtLeast(1)
        val shown = if (pages.size > capacity) capacity - 1 else pages.size
        val symbols: @Composable () -> Unit = {
            pages.take(shown).forEach { Icon(pillPageIcon(it), null, Modifier.size(size).padding(3.dp * scale)) }
            if (shown < pages.size) Text("+" + (pages.size - shown), style = MaterialTheme.typography.labelSmall)
        }
        val strip = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(4.dp)
        if (vertical) Column(strip, horizontalAlignment = Alignment.CenterHorizontally) { symbols() }
        else Row(strip, verticalAlignment = Alignment.CenterVertically) { symbols() }
    }
}

@Composable
private fun Handle(id: String, edge: Boolean, scale: Float, modifier: Modifier, locked: Boolean = false,
    own: Boolean = false, appearance: SwitcherAppearance) {
    if (edge) {
        EdgeGrip(appearance, modifier.alpha(appearance.idleOpacity).semantics {
            contentDescription = appearance.design.label()
        }, locked = locked)
        return
    }
    Box(modifier.size(44.dp * scale).navigationPillGlass(RoundedCornerShape(50), null),
        contentAlignment = Alignment.Center) {
        Icon(if (own) PageOverviewPillIcon else floatingSwitcherHandleIcon(id),
            if (own) L.settings.personal.overviewPill else L.settings.personal.mainPill,
            Modifier.size(22.dp * scale), tint = MaterialTheme.colorScheme.onSurface)
        if (locked) Icon(Icons.Outlined.Lock, null, Modifier.align(Alignment.BottomCenter).size(12.dp * scale),
            tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
internal fun BoxScope.SavedHandle(handle: String, edge: Boolean) {
    val prefs = pillPrefs()
    val x by prefs.floatingSwitcherPosX.collectAsState(initial = prefs.getFloatingSwitcherPositionSync().first)
    val y by prefs.floatingSwitcherPosY.collectAsState(initial = prefs.getFloatingSwitcherPositionSync().second)
    val appearance = rememberSwitcherAppearance()
    Handle(handle, edge, .65f * appearance.pillScale,
        Modifier.align(AbsoluteAlignment.TopLeft).layoutSpot(if (edge) 1f else x, y),
        appearance = appearance.copy(edgeScale = .65f * appearance.edgeScale))
    if (rememberPageOverviewMode().separateOverview) {
        val ox by prefs.overviewPillPosX.collectAsState(initial = prefs.getOverviewPillPositionSync().first)
        val oy by prefs.overviewPillPosY.collectAsState(initial = prefs.getOverviewPillPositionSync().second)
        val size by prefs.overviewPillScale.collectAsState(initial = prefs.getOverviewPillScaleSync())
        Handle(handle, false, .65f * size, Modifier.align(AbsoluteAlignment.TopLeft).layoutSpot(ox, oy),
            own = true, appearance = appearance)
    }
}

private fun Modifier.layoutSpot(x: Float, y: Float) = this.layout { measurable, constraints ->
    val child = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        child.place(((constraints.maxWidth - child.width) * x.coerceIn(0f,1f)).roundToInt(),
            ((constraints.maxHeight - child.height) * y.coerceIn(0f,1f)).roundToInt())
    }
}

@Composable
private fun PositionTrial(handle: String, edgeStyle: Boolean, separate: Boolean) {
    val prefs = pillPrefs()
    val locked by prefs.floatingSwitcherLocked.collectAsState(initial = prefs.getFloatingSwitcherLockedSync())
    val above by prefs.floatingSwitcherKeepAboveInput.collectAsState(initial = prefs.getFloatingSwitcherKeepAboveInputSync())
    val appearance = rememberSwitcherAppearance()
    var own by remember(separate) { mutableStateOf(false) }
    val edge = edgeStyle && !own
    val overviewScale by prefs.overviewPillScale.collectAsState(initial = prefs.getOverviewPillScaleSync())
    val mainX by prefs.floatingSwitcherPosX.collectAsState(initial = prefs.getFloatingSwitcherPositionSync().first)
    val mainY by prefs.floatingSwitcherPosY.collectAsState(initial = prefs.getFloatingSwitcherPositionSync().second)
    val ownX by prefs.overviewPillPosX.collectAsState(initial = prefs.getOverviewPillPositionSync().first)
    val ownY by prefs.overviewPillPosY.collectAsState(initial = prefs.getOverviewPillPositionSync().second)
    val savedX = when { own -> ownX; edge -> 1f; else -> mainX }
    val savedY = if (own) ownY else mainY
    var x by remember(own, savedX, savedY, locked) { mutableFloatStateOf(savedX) }
    var y by remember(own, savedX, savedY, locked) { mutableFloatStateOf(savedY) }
    fun move(dx: Float, dy: Float) {
        if (locked) return
        if (!edge) x = (x + dx).coerceIn(0f, 1f)
        y = (y + dy).coerceIn(0f, 1f)
    }
    SettingsCardRow {
        SettingsGroupLabel(L.settings.alpha.trial)
        if (separate) {
            SearchableSetting(SettingsSection.PILL_POSITION, L.settings.personal.trialPill,
                keywords = "preview move main overview second position") {
                SettingsChoice(L.settings.personal.trialPill, own,
                    listOf(false to L.settings.personal.mainPill, true to L.settings.personal.overviewPill)) { own = it }
            }
        }
        Text(when {
            locked -> L.settings.personal.positionLocked
            separate -> L.settings.personal.positionBoth
            else -> L.settings.personal.positionFree
        }, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(144.dp)) {
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)))
            BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = if (above) 24.dp else 0.dp)) {
                val w = constraints.maxWidth
                val h = constraints.maxHeight
                val drag = if (locked) Modifier else Modifier.pointerInput(w, h, edge, own, savedX, savedY) {
                    detectDragGestures { change, delta ->
                        change.consume()
                        move(delta.x / (w - size.width).coerceAtLeast(1), delta.y / (h - size.height).coerceAtLeast(1))
                    }
                }
                val position = L.settings.shell.percent((x * 100).roundToInt()) + " · " + L.settings.shell.percent((y * 100).roundToInt())
                Handle(handle, edge, if (own) overviewScale else appearance.pillScale,
                    Modifier.layoutSpot(x,y).semantics { stateDescription = position }.then(drag), locked,
                    own = own, appearance = appearance)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            if (!edge) IconButton({ move(-.1f,0f) }, enabled = !locked) { Icon(Icons.Outlined.ArrowBack, L.settings.alpha.left) }
            IconButton({ move(0f,-.1f) }, enabled = !locked) { Icon(Icons.Outlined.ArrowUpward, L.settings.dialog.moveUp) }
            IconButton({ move(0f,.1f) }, enabled = !locked) { Icon(Icons.Outlined.ArrowDownward, L.settings.dialog.moveDown) }
            if (!edge) IconButton({ move(.1f,0f) }, enabled = !locked) { Icon(Icons.Outlined.ArrowForward, L.settings.alpha.right) }
        }
    }
}

/** Keep the idle sample visible while trying the dock. Taps change only local state. */
@Composable
private fun EdgeExample(appearance: SwitcherAppearance, pages: List<String>, vertical: Boolean) {
    var open by remember(appearance.expansion, vertical, appearance.iconScale) { mutableStateOf(true) }
    var selectedPage by remember(pages) { mutableStateOf(pages.firstOrNull()) }
    val action = if (open) L.components.floatingSwitcherWidget.collapseSwitcher
        else L.components.floatingSwitcherWidget.expandSwitcher
    val description = listOf(appearance.design.label(), L.settings.shell.percent((appearance.idleOpacity * 100).roundToInt()),
        appearance.expansion.label(), if (vertical) L.settings.dialog.vertical else L.settings.dialog.horizontal,
        pages.joinToString { pillPageTitle(it) }).joinToString(" · ")
    val scene = Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
    val density = LocalDensity.current
    Row(Modifier.fillMaxWidth().height(152.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        val tryHandle = Modifier.searchableSetting(SettingsSection.PILL_HANDLE,
            L.settings.switcherOverviewSettings.tryHandle, keywords = "sidepill preview expand collapse")
            .settingsFocusRing().clickable(role = Role.Button, onClickLabel = action) { open = !open }
        Column(Modifier.weight(.36f).fillMaxHeight().then(scene).then(tryHandle)
            .semantics { contentDescription = description }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = AbsoluteAlignment.CenterRight) {
                EdgeGrip(appearance, Modifier.alpha(appearance.idleOpacity))
            }
            Text(L.settings.switcherOverviewSettings.tryHandle, Modifier.padding(6.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        BoxWithConstraints(Modifier.weight(.64f).fillMaxHeight().then(scene),
            contentAlignment = AbsoluteAlignment.CenterRight) {
            if (!open) {
                EdgeGrip(appearance, Modifier.clickable(role = Role.Button, onClickLabel = action) { open = true }
                    .semantics { contentDescription = action }.alpha(appearance.idleOpacity))
            } else {
                val endButton = appearance.expansion == EdgeExpansion.DETACHED || appearance.expansion == EdgeExpansion.INLINE
                val side = when (appearance.expansion) {
                    EdgeExpansion.ANCHORED -> maxOf(32f, 24f * appearance.edgeScale + 8f)
                    EdgeExpansion.UNIFIED -> 24f * appearance.iconScale
                    EdgeExpansion.DETACHED -> 14f
                    EdgeExpansion.INLINE -> 0f
                }
                // Reserve room for at least one real icon and the overflow count.
                val minimumWidth = if (vertical) 44f else if (endButton) 132f else 92f
                val zoom = minOf(.78f, maxWidth.value / (side + minimumWidth * appearance.iconScale))
                    .coerceAtLeast(.1f)
                val available = if (vertical) maxHeight.value / zoom else maxWidth.value / zoom - side
                val capacity = (((available / appearance.iconScale - 10f) / 40f).toInt() -
                    if (endButton) 1 else 0).coerceAtLeast(1)
                val count = if (pages.size > capacity) capacity - 1 else pages.size
                CompositionLocalProvider(LocalDensity provides Density(density.density * zoom, density.fontScale)) {
                    EdgeDock(appearance, vertical, onClose = { open = false }) {
                        pages.take(count).forEach { id ->
                            FloatingSwitcherItemButton(
                                icon = pillPageIcon(id), contentDescription = pillPageTitle(id),
                                isSelected = id == selectedPage, onClick = { selectedPage = id }
                            )
                        }
                        if (count < pages.size) Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Text("+" + (pages.size - count), fontSize = 13.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
