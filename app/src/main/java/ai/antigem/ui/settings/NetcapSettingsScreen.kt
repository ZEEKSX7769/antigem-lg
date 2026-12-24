@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ai.antigem.ui.settings

import ai.antigem.ui.settings.components.*
import ai.antigem.ui.settings.search.LocalSettingsSearchNav
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchDependency
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items

import ai.antigem.data.netcap.InterceptorLauncher
import ai.antigem.data.netcap.NetcapFeature
import ai.antigem.data.netcap.NetcapManager
import ai.antigem.data.netcap.NetcapRootCapture
import ai.antigem.data.netcap.NetcapVpnService
import ai.antigem.data.adb.RootShell
import ai.antigem.data.clipboard.SafeClipboard
import ai.antigem.ui.netcap.CertMissingDialog
import ai.antigem.ui.netcap.NetFloating
import ai.antigem.ui.netcap.NetSettingsJump
import ai.antigem.ui.netcap.certWarningNeeded
import androidx.compose.foundation.relocation.bringIntoViewRequester
import ai.antigem.i18n.L
import ai.antigem.ui.settings.search.searchableSetting
import ai.antigem.theme.QuotaGreen
import ai.antigem.ui.components.bouncyVerticalScroll
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import ai.antigem.ui.components.mergedIntoRow
import ai.antigem.ui.components.toggleRowSemantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable

private data class NetcapApp(val pkg: String, val label: String)

private fun loadNetcapApps(context: Context, includeSystem: Boolean): List<NetcapApp> {
    val pm = context.packageManager
    val own = context.packageName
    val pkgs: Collection<String> = if (includeSystem) {
        @Suppress("DEPRECATION")
        pm.getInstalledApplications(0).map { it.packageName }
    } else {
        @Suppress("DEPRECATION")
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.toSet()
    }
    return pkgs.filter { it != own }.map { pkg ->
        val label = runCatching {
            @Suppress("DEPRECATION")
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        }.getOrDefault(pkg)
        NetcapApp(pkg, label)
    }.sortedBy { it.label.lowercase() }
}

/**
 * Settings → Network Interceptor: the feature's on/off switch (off by default; nothing downloads or shows elsewhere
 * until it is on and the engine was downloaded), then capture apps' traffic for AI agents (network_mcp) and the user,
 * the small window, the home-screen icon and the certificate.
 */
@Composable
internal fun NetcapSettingsScreen(cardBg: Color, cardBorder: BorderStroke) {
    val T = L.netcap.screen
    val S = L.netcap.settings
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val st by NetcapManager.state.collectAsState()
    remember { NetcapFeature.init(context) }
    val featureOn by NetcapFeature.on.collectAsState()
    val active by NetcapFeature.active.collectAsState()
    // a downloaded build fetches the engine only when asked (the Download button below)
    var installed by remember { mutableStateOf(NetcapManager.engineInstalled(context)) }
    LaunchedEffect(st.engine) { installed = NetcapManager.engineInstalled(context) }
    val foreground = setupForeground()
    val target = LocalSettingsSearchNav.current?.target?.row
    val needsDownload = !active || (!installed && st.engine != NetcapManager.Engine.RUNNING)
    searchDependency(!featureOn, "netcap.preset.title", L.netcap.preset.title) { true }
    if (featureOn) {
        searchDependency(needsDownload, "netcap.settings.downloadTitle", S.downloadTitle) { it != "netcap.preset.title" }
        searchDependency(!needsDownload, "netcap.preset.title", L.netcap.preset.title) { it == "netcap.settings.downloadTitle" }
    }
    val mb = { bytes: Long -> L.settings.setup.mb("%.1f".format(bytes / 1_000_000.0)) }
    // permissions and the certificate can change in the phone's Settings: read them again when coming back
    var resumed by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumed++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val previous = remember(context) { NetcapManager.Prefs.lastApps(context).distinct().toTypedArray() }
    val selected = rememberSetupChoices(*previous)
    var picking by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    if (target in listOf("netcap.settings.overlayPermission", "netcap.ui.floatingWhenLeave", "netcap.settings.homeIcon",
            "netcap.screen.devServers", "netcap.screen.proxyPort")) SideEffect { advanced = true }
    if (featureOn && !needsDownload && foreground && target == "netcap.screen.showSystemApps") SideEffect { picking = true }
    if (featureOn && !needsDownload && picking && LocalSettingsPresented.current) {
        CaptureApps(selected, onDismiss = { picking = false }) { result ->
            selected.clear()
            selected.addAll(result)
            picking = false
        }
    }
    var captureBusy by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }
    var askCert by remember { mutableStateOf(false) }
    // capture method: VPN (default) or root iptables, offered only when root is there
    var mode by remember { mutableStateOf(NetcapRootCapture.mode(context)) }
    val rootOffered = remember(resumed, active) { active && NetcapRootCapture.rootOffered(context) }
    var modeBusy by remember { mutableStateOf(false) }
    var modeError by remember { mutableStateOf<String?>(null) }
    var rootCommands by remember { mutableStateOf<String?>(null) }

    var agentsMayStart by remember(resumed) { mutableStateOf(NetcapManager.Prefs.agentsMayStart(context)) }
    var showSecrets by remember(resumed) { mutableStateOf(NetcapManager.Prefs.showSecrets(context)) }
    var devServers by remember { mutableStateOf(NetcapManager.Prefs.devServers(context).joinToString(", ")) }
    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val scroll = rememberScrollState()
    val certAnchor = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }

    Column(
        Modifier.fillMaxSize().settingsScroll(scroll).padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsCardRow {
            SearchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.preset.title, hint = L.netcap.settings.switchOnHint, keywords = "engine enable") {
                SettingsSwitch(L.netcap.preset.title, featureOn, { NetcapFeature.setOn(context, it) },
                    hint = if (featureOn) S.switchOnHint else S.switchOffHint)
            }
            if (!featureOn && !installed) {
                Text(S.downloadWhat(mb(NetcapManager.downloadSize)), Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    fontSize = 13.sp, color = dim)
            }
        }
        if (!featureOn) return@Column

        // on, but the engine isn't on the phone yet: the download (only when the user presses it)
        if (needsDownload) {
            SettingsCardRow {
                Column(Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.settings.downloadTitle, keywords = "engine install")
                    .fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(S.downloadTitle, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Text(S.downloadWhat(mb(NetcapManager.downloadSize)), fontSize = 12.5.sp, color = dim)
                    when (st.engine) {
                        NetcapManager.Engine.DOWNLOADING -> {
                            Text(T.downloading(mb(st.downloaded), mb(st.downloadTotal)), fontSize = 13.sp)
                            LinearProgressIndicator(
                                progress = { if (st.downloadTotal > 0) (st.downloaded.toFloat() / st.downloadTotal).coerceIn(0f, 1f) else 0f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        NetcapManager.Engine.STARTING -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(T.starting, fontSize = 13.sp)
                        }
                        else -> {
                            if (st.engine == NetcapManager.Engine.DOWNLOAD_FAILED || st.engine == NetcapManager.Engine.ERROR) {
                                Text(
                                    if (st.engine == NetcapManager.Engine.DOWNLOAD_FAILED) T.downloadFailed(st.error ?: "?") else T.engineError(st.error ?: "?"),
                                    fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error
                                )
                            }
                            Button(onClick = { scope.launch { NetcapManager.ensureStarted(context) } }) {
                                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(T.downloadButton(mb(NetcapManager.downloadSize)))
                            }
                        }
                    }
                }
            }
            return@Column
        }

        searchDependency(st.engine != NetcapManager.Engine.STOPPED, "netcap.preset.title", L.netcap.preset.title) {
            it == "settings.setup.startEngine"
        }
        searchDependency(!st.capturing, "netcap.screen.appsToCapture", T.appsToCapture) { it == "netcap.screen.stopCapture" }
        // status
        val (tint, title) = when {
            st.engine == NetcapManager.Engine.STARTING -> MaterialTheme.colorScheme.primary to T.starting
            st.engine == NetcapManager.Engine.ERROR -> MaterialTheme.colorScheme.error to T.engineError(st.error ?: "?")
            st.capturing -> QuotaGreen to T.capturingApps(st.apps.joinToString(", "))
            else -> dim to T.notCapturing
        }
        SettingsCardRow {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(tint))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    if (st.engine == NetcapManager.Engine.STOPPED) {
                        Text(L.settings.setup.engineReady, color = dim)
                        TextButton(modifier = Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.settings.setup.startEngine),
                            onClick = { scope.launch { NetcapManager.ensureStarted(context) } }) { Text(L.settings.setup.startEngine) }
                    }
                    if (st.capturing) {
                        Button(onClick = { NetcapVpnService.stop() },
                            modifier = Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.stopCapture)) {
                            Text(T.stopCapture)
                        }
                    }
                    if (st.engine == NetcapManager.Engine.RUNNING && st.session.isNotEmpty()) {
                        Text(T.requestsRecorded(st.flows, st.session), fontSize = 12.sp, color = dim)
                    }
                    if (st.engine == NetcapManager.Engine.ERROR) {
                        TextButton(onClick = { scope.launch { NetcapManager.ensureStarted(context) } }) { Text(T.retry) }
                    }
                }
            }
        }

        // capture
        SettingsCardRow {
            Column(Modifier.searchableSetting(
                SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.appsToCapture, hint = L.netcap.screen.pickAppsHint, keywords = "select apps vpn traffic"
            ).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(T.appsToCapture, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text(T.pickAppsHint, fontSize = 13.sp, color = dim)
                Text(L.settings.setup.selectedApps(selected.size))
                var showSelected by rememberSaveable { mutableStateOf(false) }
                if (selected.isNotEmpty()) {
                    Mono((if (showSelected) selected else selected.take(3)).joinToString("\n"))
                    if (selected.size > 3) TextButton(onClick = { showSelected = !showSelected }) {
                        Text(if (showSelected) L.common.hide else L.common.more)
                    }
                }
                OutlinedButton(enabled = !captureBusy, onClick = { picking = true }) { Text(T.appsToCapture) }
                if (foreground) searchDependency(!rootOffered, "netcap.screen.appsToCapture", T.appsToCapture) {
                    it == "netcap.settings.modeTitle"
                }
                if (rootOffered) {
                    Text(S.modeTitle, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.settings.modeTitle, keywords = "root vpn iptables"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = mode == NetcapRootCapture.Mode.VPN, enabled = !st.capturing && !modeBusy,
                            onClick = {
                                modeError = null
                                mode = NetcapRootCapture.Mode.VPN
                                NetcapRootCapture.setMode(context, mode)
                            },
                            label = { Text(S.modeVpn) }
                        )
                        FilterChip(
                            selected = mode == NetcapRootCapture.Mode.ROOT, enabled = !st.capturing && !modeBusy,
                            onClick = {
                                if (mode != NetcapRootCapture.Mode.ROOT) {
                                    // asks for root once (the root app's prompt), so a start doesn't fail on it later
                                    modeBusy = true
                                    modeError = null
                                    scope.launch {
                                        RootShell.init(context)
                                        if (RootShell.check() == RootShell.Check.GRANTED) {
                                            mode = NetcapRootCapture.Mode.ROOT
                                            NetcapRootCapture.setMode(context, mode)
                                        } else modeError = S.modeRootDenied(RootShell.state.value.message.orEmpty())
                                        modeBusy = false
                                    }
                                }
                            },
                            label = { Text(if (modeBusy) T.working else S.modeRoot) }
                        )
                    }
                    Text(if (mode == NetcapRootCapture.Mode.ROOT) S.modeRootHint else T.vpnNote, fontSize = 12.sp, color = dim)
                    if (st.capturing) Text(S.modeLocked, fontSize = 12.sp, color = dim)
                    modeError?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                    // rules a root capture left behind (AntiGem and its watchdog were both killed): the user clears them
                    val clear by NetcapRootCapture.clear.collectAsState()
                    val leftover = remember(resumed, clear, st.capturing) { NetcapRootCapture.mayBeLeft(context) }
                    if (leftover && !clear.running) {
                        Text(S.rootLeftover, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                    if (mode == NetcapRootCapture.Mode.ROOT || leftover) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (mode == NetcapRootCapture.Mode.ROOT) {
                                TextButton(onClick = { rootCommands = NetcapRootCapture.startPreview(context, selected.toList()) }) {
                                    Text(L.netcap.cert.showCommands)
                                }
                            }
                            if (!st.capturing) {
                                TextButton(enabled = !clear.running, onClick = { NetcapRootCapture.clearNow(context) }) {
                                    Text(if (clear.running) T.working else S.rootClear)
                                }
                            }
                        }
                    }
                    clear.ok?.let { ok ->
                        Text(if (ok) S.rootCleared else S.rootClearFailed(clear.message.orEmpty()), fontSize = 12.sp,
                            color = if (ok) dim else MaterialTheme.colorScheme.error)
                    }
                } else Text(T.vpnNote, fontSize = 12.sp, color = dim)
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f)) {
                    Row(Modifier.padding(10.dp)) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(T.bankingWarning, fontSize = 12.sp)
                    }
                }
                if (mode == NetcapRootCapture.Mode.VPN) Hint(L.settings.setup.startNotice)
                captureError?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val start = {
                        captureBusy = true
                        captureError = null
                        val apps = selected.toList()
                        scope.launch {
                            captureError = NetcapVpnService.startCapture(context, apps).exceptionOrNull()?.message
                            captureBusy = false
                        }
                    }
                    Button(
                        enabled = selected.isNotEmpty() && !captureBusy && !modeBusy && st.engine != NetcapManager.Engine.STARTING,
                        modifier = Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.startCapture),
                        onClick = { if (certWarningNeeded(context)) askCert = true else start() }
                    ) { Text(if (captureBusy) T.working else T.startCapture) }
                    if (askCert && LocalSettingsPresented.current) {
                        CertMissingDialog(
                            onInstall = {
                                askCert = false
                                scope.launch { certAnchor.bringIntoView() }
                            },
                            onStartAnyway = { askCert = false; start() },
                            onDismiss = { askCert = false }
                        )
                    }
                }
                if (selected.isEmpty()) Text(T.pickAtLeastOne, fontSize = 12.sp, color = dim)
            }
        }

        if (LocalSettingsPresented.current) rootCommands?.let { script ->
            AlertDialog(
                onDismissRequest = { rootCommands = null },
                title = { Text(S.rootCommandsTitle) },
                text = {
                    Column {
                        Text(S.rootCommandsHint, fontSize = 12.5.sp, color = dim)
                        Spacer(Modifier.height(8.dp))
                        androidx.compose.foundation.text.selection.SelectionContainer(
                            Modifier.heightIn(max = 380.dp).clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                        ) {
                            Text(
                                script, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, lineHeight = 14.sp,
                                modifier = Modifier.verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(8.dp)
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { rootCommands = null }) { Text(L.common.close) } },
                dismissButton = {
                    Row {
                        val stop = NetcapRootCapture.stopPreview()
                        TextButton(onClick = {
                            rootCommands = if (script == stop) NetcapRootCapture.startPreview(context, selected.toList()) else stop
                        }) { Text(if (script == stop) S.rootStartCommands else S.rootStopCommands) }
                        TextButton(onClick = { SafeClipboard.copy(context, S.rootCommandsTitle, script) }) { Text(L.common.copy) }
                    }
                }
            )
        }

        // certificate: what it is, where it stands, every way to install it
        Box(Modifier.bringIntoViewRequester(certAnchor)) {
            NetcapCertSection(cardBg, cardBorder, resumed)
        }
        val jumpToCert by NetSettingsJump.cert.collectAsState()
        if (foreground) LaunchedEffect(jumpToCert) {
            if (jumpToCert) {
                withFrameNanos { }
                certAnchor.bringIntoView()
                NetSettingsJump.consume()
            }
        }

        SettingsCardRow {
            SettingsGroupLabel(T.agents)
            SearchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.allowAgentsStart, hint = L.netcap.screen.allowAgentsStartHint, keywords = "ai mcp capture") {
                SettingsSwitch(T.allowAgentsStart, agentsMayStart, {
                    agentsMayStart = it
                    NetcapManager.Prefs.setAgentsMayStart(context, it)
                }, hint = T.allowAgentsStartHint)
            }
            SettingsRule()
            SearchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.showSecrets, hint = L.netcap.screen.showSecretsHint, keywords = "tokens passwords headers ai") {
                SettingsSwitch(T.showSecrets, showSecrets, {
                    showSecrets = it
                    NetcapManager.Prefs.setShowSecrets(context, it)
                }, hint = T.showSecretsHint)
            }
            Text(T.mcpHint, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), fontSize = 13.sp, color = dim)
        }

        SetupDisclosure(L.settings.setup.advanced, advanced, { advanced = it },
            Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.settings.setup.advanced))
        if (!advanced) return@Column
        // the small window when leaving the app
        val overlay = remember(resumed) { NetFloating.canOverlay(context) }
        val pip = remember(resumed) { NetFloating.pipAllowed(context) }
        var floatingOn by remember(resumed) { mutableStateOf(NetFloating.isEnabled(context)) }
        SettingsCardRow {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(S.floatingTitle, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                SearchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.ui.floatingWhenLeave, hint = L.netcap.settings.floatingHint, keywords = "bubble pip window") {
                    SettingsSwitch(L.netcap.ui.floatingWhenLeave, floatingOn, {
                        floatingOn = it
                        NetFloating.setEnabled(context, it)
                    }, hint = S.floatingHint)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Row(Modifier.searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.settings.overlayPermission, keywords = "draw overlay permission"),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(S.overlayPermission, fontSize = 14.sp)
                        Text(
                            if (overlay) S.overlayAllowed else S.overlayNotAllowed,
                            fontSize = 12.sp, color = if (overlay) QuotaGreen else dim
                        )
                    }
                    if (overlay) OutlinedButton(onClick = { NetFloating.openOverlaySettings(context) }) { Text(S.change) }
                    else Button(onClick = { NetFloating.openOverlaySettings(context) }) { Text(S.allow) }
                }
                Text(
                    when {
                        overlay -> S.kindBubbleHint
                        pip -> S.kindPipHint
                        else -> S.kindNoneHint
                    },
                    fontSize = 12.sp, color = dim
                )
            }
        }

        // the separate "Interceptor" icon on the home screen
        var iconOn by remember(resumed) { mutableStateOf(InterceptorLauncher.isEnabled(context)) }
        SettingsCardRow {
            SearchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.settings.homeIcon, hint = L.netcap.settings.homeIconHint, keywords = "launcher shortcut") {
                SettingsSwitch(S.homeIcon, iconOn, {
                    iconOn = it
                    InterceptorLauncher.setEnabled(context, it)
                }, hint = S.homeIconHint)
            }
        }

        // the user's own test servers with self-signed certificates
        SettingsCardRow {
            Column(Modifier.searchableSetting(
                SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.devServers, hint = L.netcap.screen.devServersHint, keywords = "trust certificate local"
            ).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(T.devServers, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text(T.devServersHint, fontSize = 12.sp, color = dim)
                OutlinedTextField(
                    value = devServers, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(L.settings.setup.serverExample, fontFamily = FontFamily.Monospace, fontSize = 12.sp) },
                    onValueChange = { devServers = it; NetcapManager.Prefs.setDevServers(context, it) }
                )
            }
        }

        // proxy port for terminal tools
        val proxyCmd = "export HTTP_PROXY=http://127.0.0.1:${NetcapManager.proxyPort} HTTPS_PROXY=http://127.0.0.1:${NetcapManager.proxyPort}"
        SettingsCardRow {
            Column(Modifier.searchableSetting(
                SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.proxyPort, hint = L.netcap.screen.proxyHint, keywords = "http proxy terminal curl"
            ).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(T.proxyPort, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                Text(T.proxyHint, fontSize = 12.sp, color = dim)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(proxyCmd, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                    IconButton(onClick = { clipboard.setText(AnnotatedString(proxyCmd)) }) {
                        Icon(Icons.Outlined.ContentCopy, L.common.copy)
                    }
                }
            }
        }
    }
}

/** Only the picker enumerates packages. Cancel discards its draft, including hidden system apps. */
@Composable
internal fun CaptureApps(selected: List<String>, onDismiss: () -> Unit, apply: (List<String>) -> Unit) {
    val context = LocalContext.current
    val draft = rememberSetupChoices(*selected.toTypedArray())
    var query by rememberSaveable { mutableStateOf("") }
    var system by rememberSaveable { mutableStateOf(false) }
    var apps by remember(system) { mutableStateOf<List<NetcapApp>?>(null) }
    var failed by remember(system) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    if (setupForeground()) LaunchedEffect(system, attempt) {
        failed = false
        apps = withContext(Dispatchers.IO) { runCatching { loadNetcapApps(context, system) }.getOrNull() }
        failed = apps == null
    }
    val T = L.netcap.screen
    val shown = remember(apps, query, system) {
        val available = apps.orEmpty().associateBy { it.pkg }
        val all = selected.distinct().map { available[it] ?: NetcapApp(it, it) } + apps.orEmpty().filter { it.pkg !in selected }
        val q = query.trim()
        all.filter { it.label.contains(q, true) || it.pkg.contains(q, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(T.appsToCapture) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
                item {
                    OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(T.searchApps) },
                        modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .searchableSetting(SettingsSection.NETWORK_INTERCEPTOR, L.netcap.screen.showSystemApps)
                        .toggleable(system, role = Role.Checkbox) { system = it },
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(system, onCheckedChange = null)
                        Text(T.showSystemApps, Modifier.padding(start = 12.dp))
                    }
                    when {
                        failed -> TextButton(onClick = { attempt++ }) { Text(L.common.retry) }
                        apps == null -> Text(L.common.loading)
                        shown.isEmpty() -> Text(L.settings.setup.noApps)
                    }
                }
                items(shown, key = { it.pkg }) { app ->
                    val chosen = app.pkg in draft
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .toggleable(chosen, role = Role.Checkbox) { on ->
                            if (on) draft.add(app.pkg) else draft.remove(app.pkg)
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(chosen, onCheckedChange = null)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(app.label)
                            if (app.label != app.pkg) Hint(app.pkg)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { apply(draft.toList()) }) { Text(L.settings.setup.useApps(draft.size)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.common.cancel) } }
    )
}
