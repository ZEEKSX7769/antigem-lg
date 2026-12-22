package ai.antigem.ui.settings.chat

import ai.antigem.data.preferences.AuthPreferences
import ai.antigem.data.preferences.BottomNavigation
import ai.antigem.data.preferences.NavigationSize
import ai.antigem.data.preferences.NavigationStyle
import ai.antigem.data.netcap.NetcapFeature
import ai.antigem.i18n.L
import ai.antigem.theme.LocalUiSurfaceConfig
import ai.antigem.ui.components.BottomNavigationPreview
import ai.antigem.ui.components.capturePage
import ai.antigem.ui.components.rememberPane
import ai.antigem.ui.settings.LocalSettingsPresented
import ai.antigem.ui.settings.appearance.sunset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import ai.antigem.ui.settings.SettingsSection
import ai.antigem.ui.settings.components.*
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchDependency
import ai.antigem.ui.settings.search.searchableSetting
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

@Composable
internal fun BottomNavigationPage(prefs: AuthPreferences) {
    val config by prefs.bottomNavigation.collectAsState(initial = remember(prefs) { prefs.bottomNavigationSync() })
    val network by NetcapFeature.active.collectAsState()
    val pins = config.visiblePins(network)
    val scope = LocalLifecycleOwner.current.lifecycleScope
    fun edit(update: (BottomNavigation) -> BottomNavigation) {
        scope.launch { prefs.editBottomNavigation(update) }
    }
    val t = L.settings.bottomNav
    searchDependency(!network, "settings.bottomNav.pins", t.pins) { it == "netcap.ui.switcherLabel" }
    Column(
        Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)
    ) {
        SettingsCardRow {
            SearchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.style,
                keywords = "enable disable floating pills bottom bar both dock") {
                SettingsChoice(t.style, config.style, listOf(NavigationStyle.PILLS to t.pills,
                    NavigationStyle.BOTTOM to t.bar, NavigationStyle.BOTH to t.both)) { style ->
                    edit { it.copy(style = style) }
                }
            }
        }
        SearchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.preview, keywords = "drag slide tabs") {
            SettingsPreview(label = t.preview) {
                val page = if (LocalSettingsPresented.current && LocalUiSurfaceConfig.current.live)
                    rememberPane(MaterialTheme.colorScheme.surface) else null
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))) {
                    Spacer(Modifier.matchParentSize().capturePage(page).drawBehind { sunset(size.width, size.height) })
                    Box(Modifier.padding(horizontal = 8.dp, vertical = 16.dp)) {
                        BottomNavigationPreview(config, pins, page)
                    }
                }
            }
        }
        SettingsCardRow {
            SearchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.size,
                keywords = "compact default large height") {
                SettingsChoice(t.size, config.size, listOf(NavigationSize.COMPACT to L.settings.modern.compact,
                    NavigationSize.DEFAULT to L.settings.dialog.defaultMode, NavigationSize.LARGE to L.settings.dialog.large)) { size ->
                    edit { it.copy(size = size) }
                }
            }
            SettingsRule()
            SearchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.keyboard, keywords = "typing ime") {
                SettingsSwitch(t.keyboard, config.hideWithKeyboard, { value -> edit { it.copy(hideWithKeyboard = value) } })
            }
            SettingsRule()
            SearchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.haptics, keywords = "vibrate touch") {
                SettingsSwitch(t.haptics, config.haptics, { value -> edit { it.copy(haptics = value) } })
            }
        }
        Column(Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.bottomNav.pins,
            hint = L.settings.bottomNav.limit, keywords = "favorites favourites reorder destinations tabs")) {
            SettingsCardRow {
                SettingsGroupLabel(t.pins)
                Text(t.limit, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OrderGroups(pins, BottomNavigation.pages.filter { network || it != "network" },
                minShown = BottomNavigation.minPins,
                save = { order -> edit { it.withVisiblePins(order, network) } },
                maxShown = BottomNavigation.maxPins) { id ->
                val target = when (id) {
                    "chat" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.common.chat)
                    "ide" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.dialog.ideCodeEditor)
                    "terminal" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.common.terminal)
                    "browser" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.dialog.webBrowser)
                    "notes" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.common.notesToDos)
                    "files" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.dialog.filesFileExplorer)
                    "run" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.settings.dialog.runBuildRunCommands)
                    "private" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.privateSpace.settings.switcherLabel)
                    "teams" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.common.teams)
                    "network" -> Modifier.searchableSetting(SettingsSection.BOTTOM_NAVIGATION, L.netcap.ui.switcherLabel)
                    else -> Modifier
                }
                OrderItem(pillPageTitle(id), pillPageIcon(id), target)
            }
        }
    }
}
