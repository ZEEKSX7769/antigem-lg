@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ai.antigem.ui.settings

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import ai.antigem.ui.settings.search.LocalSettingsSearchNav
import ai.antigem.ui.settings.search.searchDependency

import ai.antigem.ui.settings.components.*
import ai.antigem.ui.components.bouncyVerticalScroll
import ai.antigem.ui.components.mergedIntoRow
import ai.antigem.ui.components.toggleRowSemantics
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import ai.antigem.data.adb.AdbConnectManager
import ai.antigem.data.adb.AdbConnectManager.Pairing
import ai.antigem.data.adb.DeviceAccess
import ai.antigem.data.adb.RootShell
import ai.antigem.data.adb.ShizukuShell
import ai.antigem.theme.QuotaGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ai.antigem.i18n.L
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchableSetting

internal val Amber: androidx.compose.ui.graphics.Color get() = ai.antigem.theme.AppColors.warning

@Composable
fun AdbConnectScreen(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    var initialized by remember { mutableStateOf(false) }
    if (setupForeground()) LaunchedEffect(context) {
        AdbConnectManager.init(context)
        DeviceAccess.init(context)
        AdbConnectManager.reconcileAccess()
        initialized = true
    }
    val mode by DeviceAccess.mode.collectAsState()
    if (!initialized) {
        SettingsStatus(SettingsState.Busy, L.common.loading)
        return
    }
    val target = LocalSettingsSearchNav.current?.target?.row
    val required = when (target) {
        null, "settings.adbConnect.howAntigemReachesThisPhone" -> null
        "settings.adbConnect.allowAntigemRoot" -> DeviceAccess.Mode.ROOT
        "settings.adbConnect.installShizuku", "settings.adbConnect.startShizuku",
        "settings.adbConnect.allowAntigem" -> DeviceAccess.Mode.SHIZUKU
        else -> DeviceAccess.Mode.ADB
    }
    searchDependency(required != null && required != mode, "settings.adbConnect.howAntigemReachesThisPhone",
        L.settings.adbConnect.howAntigemReachesThisPhone) { true }
    Column(
        Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ModePicker(mode)
        when (mode) {
            DeviceAccess.Mode.ADB -> AdbSection(cardBg, cardBorder)
            DeviceAccess.Mode.SHIZUKU -> ShizukuSection(cardBg, cardBorder)
            DeviceAccess.Mode.ROOT -> RootSection(cardBg, cardBorder)
        }
    }
}

/** ADB, Shizuku or root: what Android Automation uses. In chat, any of them that is set up can be asked for. */
@Composable
private fun ModePicker(mode: DeviceAccess.Mode) {
    val adb by AdbConnectManager.state.collectAsState()
    val shizuku by ShizukuShell.status.collectAsState()
    val root by RootShell.state.collectAsState()
    SettingsCardRow {
        Column(Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.howAntigemReachesThisPhone,
            keywords = "adb connect shizuku root mode access").selectableGroup()) {
            Text(L.settings.adbConnect.howAntigemReachesThisPhone, Modifier.padding(16.dp),
                fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
            DeviceAccess.Mode.entries.forEach { method ->
                val (label, hint, ready) = when (method) {
                    DeviceAccess.Mode.ADB -> Triple(L.settings.setup.wireless, L.settings.setup.adbNeeds, adb.connectedDevice != null)
                    DeviceAccess.Mode.SHIZUKU -> Triple(method.label, L.settings.setup.shizukuNeeds, shizuku.ready)
                    DeviceAccess.Mode.ROOT -> Triple(L.common.root, L.settings.setup.rootNeeds, root.check == RootShell.Check.GRANTED)
                }
                SettingsRule()
                Row(Modifier.fillMaxWidth().settingsFocusRing().selectable(mode == method, role = Role.RadioButton) {
                    if (mode != method) DeviceAccess.setMode(method)
                }.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(label, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                        Hint(if (ready) L.common.ready else hint)
                    }
                    RadioButton(selected = mode == method, onClick = null)
                }
            }
            HintInCard(L.settings.setup.methodScope)
        }
    }
}

@Composable
private fun HintInCard(text: String) {
    Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { Hint(text) }
}

/** ADB mode: the terminal's adb, connected to this phone over Wireless debugging. */
@Composable
private fun AdbSection(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val state by AdbConnectManager.state.collectAsState()

    // System settings can change while the user is away in Developer options; keep them live
    var checks by remember { mutableStateOf<Triple<Boolean, Boolean, Boolean>?>(null) }
    if (setupForeground()) LaunchedEffect(context) {
        AdbConnectManager.reconcileAccess()
        while (true) {
            checks = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Triple(AdbConnectManager.isDeveloperOptionsOn(context),
                    AdbConnectManager.isWirelessDebuggingOn(context),
                    NotificationManagerCompat.from(context).areNotificationsEnabled())
            }
            delay(1500)
            val current = AdbConnectManager.state.value
            if (current.connectedDevice != null && current.busy == null && !current.installing && !current.refreshing) {
                AdbConnectManager.refreshConnectedDevices()
            }
        }
    }

    val (devOptionsOn, wirelessOn, notificationsOn) = checks ?: run {
        SettingsStatus(SettingsState.Busy, L.common.loading)
        return
    }
    val installed = state.adbInstalled == true
    val connected = state.connectedDevice

    run {
        StatusCard(state, cardBg, cardBorder)
        SettingsCardRow {
            HintInCard(when {
                ai.antigem.data.preferences.AuthPreferences.currentRemoteMode -> L.settings.setup.serverAdb
                AdbConnectManager.inChroot -> L.settings.setup.deviceChroot
                else -> L.settings.setup.deviceTerminal
            })
        }

        state.message?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = (if (state.isError) MaterialTheme.colorScheme.error else QuotaGreen).copy(alpha = 0.1f)
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, fontSize = 12.5.sp, color = if (state.isError) MaterialTheme.colorScheme.error else QuotaGreen, modifier = Modifier.weight(1f))
                    IconButton(onClick = AdbConnectManager::clearMessage) { Icon(Icons.Default.Close, L.common.dismiss, Modifier.size(18.dp)) }
                }
            }
        }

        searchDependency(state.adbInstalled != null, "settings.adbConnect.installAdb", L.settings.adbConnect.installAdb) {
            it == "settings.setup.checkAdb"
        }
        val target = LocalSettingsSearchNav.current?.target?.row
        var guide by rememberSaveable(connected?.serial) { mutableStateOf(false) }
        if (connected != null) {
            SetupDisclosure(L.settings.setup.wirelessGuide, guide, { guide = it },
                Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.setup.wirelessGuide))
            if (target in listOf("settings.setup.checkAdb", "settings.adbConnect.installAdb", "settings.adbConnect.turnOnWirelessDebugging",
                    "settings.adbConnect.pairThisDevice", "settings.adbConnect.pairManuallyInstead", "common.connect")) SideEffect { guide = true }
        } else {
            searchDependency(true, "settings.adbConnect.installAdb", L.settings.adbConnect.installAdb) {
                it == "settings.setup.wirelessGuide"
            }
        }
        if (connected == null || guide || state.installing) {
            // Step 1: adb in the terminal
            SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.installAdb, keywords = "platform tools terminal") {
                StepCard(1, L.settings.adbConnect.installAdb, if (installed) L.common.installed else if (state.adbBroken != null) L.settings.adbConnect.broken else null, cardBg, cardBorder,
                    badgeColor = if (installed) QuotaGreen else MaterialTheme.colorScheme.error) {
                    when {
                        state.adbInstalled == null -> {
                            Hint(L.settings.setup.checkAdbHint)
                            Button(enabled = !state.refreshing, onClick = { AdbConnectManager.refresh() },
                                modifier = Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.setup.checkAdb)) {
                                Text(if (state.refreshing) L.common.checking else L.settings.setup.checkAdb)
                            }
                        }
                        installed && !state.installing -> Mono(state.adbVersion ?: "adb")
                        state.adbBroken != null && !state.installing -> {
                            Text(L.settings.shell.adbStart, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                            Mono(state.adbBroken!!)
                            Hint(L.settings.adbConnect.usuallyALibraryItNeedsSuch)
                            Button(onClick = AdbConnectManager::installAdb) {
                                Icon(Icons.Outlined.Build, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(L.settings.adbConnect.repairAdb)
                            }
                        }
                        !state.installing && AdbConnectManager.inChroot -> {
                            // the Ubuntu chroot is the phone's runtime: its agents use Ubuntu's adb
                            Hint(L.settings.shell.adbUbuntu)
                            Button(onClick = AdbConnectManager::installAdb) {
                                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(L.settings.adbConnect.installAdbAndFastboot)
                            }
                        }
                        !state.installing -> {
                            Hint(L.settings.shell.adbTerminal)
                            Button(onClick = AdbConnectManager::installAdb) {
                                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(L.settings.adbConnect.installAndroidTools)
                            }
                        }
                    }
                    if (state.installing) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
                        Hint(state.installLog.lastOrNull { !it.startsWith("$") } ?: L.common.starting)
                    }
                    if (state.installLog.isNotEmpty()) InstallationLog(state.installLog, state.installRun, state.installing)
                    state.installError?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
                }
            }

            // Step 2: Wireless debugging
            val wirelessReady = devOptionsOn && wirelessOn
            SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.turnOnWirelessDebugging, keywords = "developer options adb") {
                StepCard(2, L.settings.adbConnect.turnOnWirelessDebugging, if (wirelessReady) L.common.on else null, cardBg, cardBorder) {
                    if (!AdbConnectManager.isWirelessDebuggingSupported()) {
                        Hint(L.settings.adbConnect.wirelessDebuggingNeedsAndroid11Or)
                        return@StepCard
                    }
                    CheckRow(L.settings.adbConnect.developerOptions, devOptionsOn)
                    CheckRow(L.settings.adbConnect.wirelessDebugging, wirelessOn)
                    Hint(
                        when {
                            !devOptionsOn -> L.settings.adbConnect.openAboutPhoneAndTapBuild
                            !wirelessOn -> L.settings.adbConnect.inDeveloperOptionsTurnOnWireless
                            else -> L.settings.adbConnect.readyWirelessDebuggingUsesANew
                        }
                    )
                    if (!wirelessReady) OutlinedButton(onClick = { AdbConnectManager.openWirelessDebuggingSettings(context) }) {
                        Text(if (devOptionsOn) L.settings.adbConnect.openWirelessDebugging else L.settings.adbConnect.openAboutPhone)
                    }
                }
            }

            // Step 3: one-time pairing through the notification
            SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.pairThisDevice, keywords = "pairing code adb") {
                StepCard(3, L.settings.adbConnect.pairThisDevice, if (state.pairedOnce) L.settings.adbConnect.paired else L.settings.adbConnect.once, cardBg, cardBorder, badgeColor = if (state.pairedOnce) QuotaGreen else Amber) {
                    if (state.pairedOnce) Hint(L.settings.setup.pairedHint)
                    PairingSteps()
                    if (!notificationsOn) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Amber.copy(alpha = 0.12f)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(L.settings.adbConnect.notificationsAreOffForAntigemThe, fontSize = 12.sp)
                                TextButton(onClick = {
                                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", context.packageName, null))
                                    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }, contentPadding = PaddingValues(0.dp)) { Text(L.settings.adbConnect.allowNotifications) }
                            }
                        }
                    }
                    PairingStatus(state.pairing, state.host)
                    val pairingActive = state.pairing !is Pairing.Idle && state.pairing !is Pairing.Paired && state.pairing !is Pairing.Failed
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (pairingActive) {
                            OutlinedButton(onClick = { AdbConnectManager.stopPairing() }) { Text(L.common.stop) }
                            Button(onClick = { AdbConnectManager.openWirelessDebuggingSettings(context) }) { Text(L.settings.adbConnect.openWirelessDebugging) }
                        } else {
                            Button(
                                enabled = installed && wirelessReady && notificationsOn,
                                onClick = {
                                    if (AdbConnectManager.startPairing(context)) {
                                        AdbConnectManager.openWirelessDebuggingSettings(context)
                                    }
                                }
                            ) { Text(if (state.pairedOnce || state.pairing is Pairing.Failed) L.settings.adbConnect.pairAgain else L.settings.adbConnect.startPairing) }
                        }
                    }
                    if (!installed || !wirelessReady) Hint(L.settings.adbConnect.finishTheStepsAboveFirst)
                    ManualPairing(enabled = installed && state.pairing !is Pairing.InProgress)
                }
            }

            // Step 4: connect
            SearchableSetting(SettingsSection.ADB_CONNECT, L.common.connect, keywords = "adb ip port host") {
                StepCard(4, L.common.connect, if (connected != null) L.settings.adbConnect.connected else null, cardBg, cardBorder) {
                    var host by rememberSaveable(state.host) { mutableStateOf(state.host) }
                    var port by rememberSaveable { mutableStateOf("") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host, onValueChange = { host = it.trim() }, label = { Text(L.settings.adbConnect.ip) }, singleLine = true,
                            modifier = Modifier.weight(1.4f)
                        )
                        OutlinedTextField(
                            value = port, onValueChange = { port = it.filter(Char::isDigit).take(5) }, label = { Text(L.settings.setup.connectionPort) },
                            placeholder = { Text(L.common.auto) }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    Hint(L.settings.setup.portHint)
                    Hint(L.settings.adbConnect.leaveThePortEmptyToFind)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            enabled = installed && state.busy == null && (port.isEmpty() || (port.toIntOrNull() ?: 0) in 1..65535),
                            onClick = { AdbConnectManager.setHost(host); AdbConnectManager.connect(port.toIntOrNull()) }
                        ) { Text(L.common.connect) }
                        if (state.busy != null) {
                            OutlinedButton(onClick = AdbConnectManager::cancelConnect) { Text(L.common.cancel) }
                        } else if (connected != null) {
                            OutlinedButton(onClick = AdbConnectManager::disconnectAll) { Text(L.common.disconnect) }
                        }
                        if (state.busy != null) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(state.busy!!, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        if (connected != null && !guide) {
            SettingsCardRow {
                TextButton(onClick = AdbConnectManager::disconnectAll, modifier = Modifier.fillMaxWidth()
                    .searchableSetting(SettingsSection.ADB_CONNECT, L.common.disconnect)) {
                    Text(L.common.disconnect)
                }
            }
        }
        searchDependency(connected == null || guide, "common.connect", L.common.connect) {
            it == "common.disconnect"
        }
        searchDependency(!AdbConnectManager.isWirelessDebuggingSupported(),
            "settings.adbConnect.turnOnWirelessDebugging", L.settings.adbConnect.turnOnWirelessDebugging) {
            it == "settings.adbConnect.turnWirelessDebuggingOnByItself" || it == "settings.adbConnect.turnItOffWhenUnused"
        }
        if (AdbConnectManager.isWirelessDebuggingSupported()) {
            searchDependency(!state.autoWireless || !state.secureSettings,
                "settings.adbConnect.turnWirelessDebuggingOnByItself", L.settings.adbConnect.turnWirelessDebuggingOnByItself) {
                it == "settings.adbConnect.turnItOffWhenUnused"
            }
        }
        SettingsCardRow {
            SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.reconnectAutomatically,
                hint = L.settings.adbConnect.whenWirelessDebuggingTurnsOnAgain, keywords = "auto connect adb") {
                SettingsSwitch(L.settings.adbConnect.reconnectAutomatically, state.autoReconnect,
                    AdbConnectManager::setAutoReconnect, hint = L.settings.adbConnect.whenWirelessDebuggingTurnsOnAgain)
            }
            if (AdbConnectManager.isWirelessDebuggingSupported()) {
                SettingsRule()
                SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.turnWirelessDebuggingOnByItself,
                    hint = L.settings.adbConnect.afterARebootOrWhenWi, keywords = "auto wireless debugging reboot") {
                    SettingsSwitch(L.settings.adbConnect.turnWirelessDebuggingOnByItself,
                        state.autoWireless && state.secureSettings, { AdbConnectManager.setAutoWireless(it) },
                        enabled = !state.grantingSecureSettings, hint = L.settings.adbConnect.afterARebootOrWhenWi)
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (state.grantingSecureSettings) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Hint(if (state.secureSettings) L.settings.setup.permissionGranted else L.settings.setup.permissionMissing)
                    if (state.autoWireless && !state.secureSettings) {
                        Text(L.settings.adbConnect.thePermissionIsGoneItIs, color = MaterialTheme.colorScheme.error)
                    }
                    if (state.autoWireless && state.secureSettings) WirelessIdleOffChoice(state.wirelessIdleOffMin)
                }
            }
        }
        searchDependency(state.devices.isEmpty(), "common.connect", L.common.connect) { it == "settings.adbConnect.devices" }
        if (state.devices.isNotEmpty()) {
            SettingsCardRow {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L.settings.adbConnect.devices, modifier = Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.devices), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    state.devices.forEach { device ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(device.serial, fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                            Pill(device.state, if (device.state == "device") QuotaGreen else Amber)
                            IconButton(onClick = { AdbConnectManager.disconnect(device.serial) }) {
                                Icon(Icons.Outlined.LinkOff, L.common.disconnect, Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        if (connected != null) {
            SettingsCardRow {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L.settings.adbConnect.useItInTheTerminal, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Mono("adb devices\nadb shell\nadb install app.apk")
                }
            }
        }
    }
}

/** Shizuku mode: commands go through the Shizuku app, as the shell user (or root when Shizuku runs as root). */
@Composable
private fun ShizukuSection(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by ShizukuShell.status.collectAsState()
    // Shizuku can be started, stopped or allowed while the user is away in its app
    if (setupForeground()) LaunchedEffect(Unit) {
        while (true) {
            ShizukuShell.refresh()
            delay(1500)
        }
    }
    // a Shizuku service started by another app (e.g. FolkPatch's built-in one) works without the Shizuku app
    val serviceWithoutApp = !status.installed && status.running
    val (icon, tint, title, subtitle) = when {
        !status.installed && !status.running -> Quad(Icons.Outlined.Download, Amber, L.settings.adbConnect.shizukuNotInstalled, L.settings.adbConnect.installItBelowToGetStarted)
        status.appOff -> Quad(Icons.Outlined.PowerSettingsNew, Amber, L.settings.adbConnect.shizukuAppOff, L.settings.adbConnect.shizukuAppOffHint)
        !status.running -> Quad(Icons.Outlined.PowerSettingsNew, Amber, L.settings.adbConnect.shizukuNotRunning, L.settings.adbConnect.startItInTheShizukuApp)
        status.tooOld -> Quad(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.adbConnect.shizukuTooOld, L.settings.adbConnect.updateShizukuV11OrNewer)
        status.isNext && !status.nextSupported -> Quad(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.adbConnect.shizukuNextOld, L.settings.adbConnect.updateBundledShizukuNext)
        !status.granted -> Quad(Icons.Outlined.Lock, Amber, L.settings.adbConnect.permissionNeeded, L.settings.adbConnect.allowAntigemBelow)
        else -> Quad(Icons.Outlined.PhonelinkSetup, QuotaGreen, L.common.ready, L.settings.adbConnect.commandsRunAsUserlabelShizukuVersion(status.userLabel, status.version))
    }
    HeaderCard(icon, tint, title, subtitle, cardBg, cardBorder) { ShizukuShell.refresh() }

    SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.installShizuku, keywords = "shizuku app") {
        val badge = when {
            status.installed -> L.common.installed
            serviceWithoutApp -> L.settings.adbConnect.notNeeded
            else -> null
        }
        StepCard(1, L.settings.adbConnect.installShizuku, badge, cardBg, cardBorder) {
            Hint(L.settings.adbConnect.shizukuIsAFreeAppThat)
            if (serviceWithoutApp) Hint(L.settings.adbConnect.shizukuServiceWithoutApp)
            else if (!status.installed || (status.isNext && !status.nextSupported)) Button(onClick = { scope.launch { ShizukuShell.openShizuku(context) } }) {
                Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text(if (!status.installed) L.settings.adbConnect.getShizuku else L.settings.adbConnect.updateBundledShizukuNext)
            }
        }
    }
    SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.startShizuku, keywords = "shizuku service") {
        StepCard(2, L.settings.adbConnect.startShizuku, if (status.running) L.common.running else null, cardBg, cardBorder) {
            Hint(L.settings.adbConnect.inTheShizukuAppStartIt)
            if (status.installed && !status.running) OutlinedButton(onClick = { scope.launch { ShizukuShell.openShizuku(context) } }) {
                Text(if (status.appOff) L.settings.adbConnect.openShizukuAppInfo else L.settings.adbConnect.openShizuku)
            }
        }
    }
    SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.allowAntigem, keywords = "shizuku permission grant") {
        StepCard(3, L.settings.adbConnect.allowAntigem, if (status.granted) L.common.allowed else null, cardBg, cardBorder) {
            Hint(L.settings.adbConnect.shizukuAsksYouOnceWhetherAntigem)
            if (serviceWithoutApp && !status.granted) Hint(L.settings.adbConnect.allowInServiceApp)
            if (status.denied) Text(L.settings.adbConnect.deniedTapAllowAgainOrAllow, fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error)
            if (!status.granted) Button(enabled = status.running && !status.tooOld, onClick = { ShizukuShell.requestPermission() }) {
                Text(L.settings.adbConnect.allowAntigem)
            }
        }
    }
    if (status.ready) TestCard(DeviceAccess.Mode.SHIZUKU, cardBg, cardBorder)
    TerminalCard(
        "rish -c 'pm list packages'\nrish dumpsys battery\nrish",
        L.settings.shell.rish(
            if (status.uid == 0) L.common.root else L.settings.shell.shellUser,
            if (AdbConnectManager.inChroot) L.settings.adbConnect.itWorksTheSameInThe else L.settings.adbConnect.itsAlsoInstalledInTheUbuntu
        ),
        cardBg, cardBorder
    )
}

/** Root mode: commands go through the phone's su. */
@Composable
private fun RootSection(cardBg: Color, cardBorder: BorderStroke) {
    val scope = rememberCoroutineScope()
    val state by RootShell.state.collectAsState()
    val (icon, tint, title, subtitle) = when (state.check) {
        RootShell.Check.GRANTED -> Quad(Icons.Outlined.PhonelinkSetup, QuotaGreen, L.settings.adbConnect.rootGranted, L.settings.adbConnect.commandsRunAsRootThroughSu)
        RootShell.Check.CHECKING -> Quad(Icons.Outlined.Sync, MaterialTheme.colorScheme.primary, L.common.checking, L.settings.adbConnect.answerYourRootManagersPrompt)
        RootShell.Check.DENIED -> Quad(Icons.Outlined.Block, MaterialTheme.colorScheme.error, L.settings.adbConnect.rootDenied, L.settings.adbConnect.allowAntigemInYourRootManager)
        RootShell.Check.NO_SU -> Quad(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.adbConnect.noSu, L.settings.adbConnect.thisPhoneIsntRooted)
        RootShell.Check.UNKNOWN -> Quad(Icons.Outlined.Lock, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), L.settings.adbConnect.notChecked, L.settings.adbConnect.checkRootBelow)
    }
    HeaderCard(icon, tint, title, subtitle, cardBg, cardBorder, refreshing = state.check == RootShell.Check.CHECKING, onRefresh = null)

    SettingsCardRow {
        Row(Modifier.padding(14.dp)) {
            Icon(Icons.Outlined.WarningAmber, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(L.settings.adbConnect.rootGivesTheAgentsFullControl,
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f))
        }
    }

    SearchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.allowAntigemRoot, keywords = "su magisk superuser") {
        StepCard(1, L.settings.adbConnect.allowAntigemRoot, if (state.check == RootShell.Check.GRANTED) L.settings.adbConnect.granted else null, cardBg, cardBorder) {
            Hint(L.settings.adbConnect.tapCheckRootYourRootManager)
            state.message?.let { Text(it, fontSize = 12.sp, color = if (state.check == RootShell.Check.GRANTED) QuotaGreen else MaterialTheme.colorScheme.error) }
            Button(enabled = state.check != RootShell.Check.CHECKING, onClick = { scope.launch { RootShell.check() } }) {
                Text(if (state.check == RootShell.Check.GRANTED) L.common.checkAgain else L.settings.adbConnect.checkRoot)
            }
        }
    }
    if (state.check == RootShell.Check.GRANTED) TestCard(DeviceAccess.Mode.ROOT, cardBg, cardBorder)
    if (AdbConnectManager.inChroot) {
        TerminalCard(
            "android-su -c 'pm list packages'\nandroid-su            # interactive",
            L.settings.adbConnect.inTheUbuntuChrootSuAnd,
            cardBg, cardBorder
        )
    } else {
        TerminalCard("su -c 'pm list packages'\nsu", L.settings.adbConnect.theTerminalUsesThePhonesOwn, cardBg, cardBorder)
    }
}

/** Runs `id` through [mode], to see it work. */
@Composable
private fun TestCard(mode: DeviceAccess.Mode, cardBg: Color, cardBorder: BorderStroke) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    SettingsCardRow {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L.settings.adbConnect.test, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                OutlinedButton(enabled = !running, onClick = {
                    running = true
                    scope.launch {
                        val r = DeviceAccess.shell("id", 20, mode)
                        result = r.output.trim().ifBlank { L.settings.shell.exitCode(r.exitCode) }
                        running = false
                    }
                }) { Text(if (running) L.settings.adbConnect.running else L.settings.adbConnect.runId) }
            }
            result?.let { Mono(it) }
        }
    }
}

@Composable
private fun TerminalCard(commands: String, hint: String, cardBg: Color, cardBorder: BorderStroke) {
    SettingsCardRow {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(L.settings.adbConnect.useItInTheTerminal, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Mono(commands)
            Hint(hint)
        }
    }
}

@Composable
private fun HeaderCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    cardBg: Color,
    cardBorder: BorderStroke,
    refreshing: Boolean = false,
    onRefresh: (() -> Unit)?
) {
    SettingsCardRow {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            if (refreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            else if (onRefresh != null) IconButton(onClick = onRefresh) { Icon(Icons.Outlined.Refresh, L.common.refresh) }
        }
    }
}

@Composable
private fun StatusCard(state: AdbConnectManager.State, cardBg: Color, cardBorder: BorderStroke) {
    val connected = state.connectedDevice
    val (icon, tint, title, subtitle) = when {
        state.adbInstalled == null -> Quad(Icons.Outlined.Terminal, MaterialTheme.colorScheme.primary, L.settings.adbConnect.notChecked, L.settings.setup.checkAdbHint)
        state.adbBroken != null -> Quad(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.adbConnect.adbCantStart, L.settings.adbConnect.tapRepairAdbBelow)
        state.adbInstalled == false -> Quad(Icons.Outlined.Download, Amber, L.settings.adbConnect.adbNotInstalled, L.settings.adbConnect.installItBelowToGetStarted)
        connected != null -> Quad(Icons.Outlined.PhonelinkSetup, QuotaGreen, L.settings.adbConnect.connected, connected.serial)
        state.busy != null -> Quad(Icons.Outlined.Sync, MaterialTheme.colorScheme.primary, L.common.connecting, state.busy)
        else -> Quad(Icons.Outlined.PhonelinkErase, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), L.settings.adbConnect.notConnected,
            if (state.pairedOnce) L.settings.adbConnect.turnOnWirelessDebuggingToConnect else L.settings.adbConnect.pairOnceThenConnect)
    }
    SettingsCardRow {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, fontSize = 12.sp, fontFamily = if (connected != null) FontFamily.Monospace else null,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            }
            if (state.refreshing) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
            else IconButton(onClick = { AdbConnectManager.refresh() }) { Icon(Icons.Outlined.Refresh, L.common.refresh) }
        }
    }
}

private data class Quad(val icon: ImageVector, val tint: Color, val title: String, val subtitle: String)

@Composable
internal fun StepCard(
    number: Int,
    title: String,
    badge: String?,
    cardBg: Color,
    cardBorder: BorderStroke,
    badgeColor: Color = QuotaGreen,
    content: @Composable ColumnScope.() -> Unit
) {
    SettingsCardRow {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(L.settings.shell.step(number, title), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                badge?.let { Text(it, fontSize = 14.sp, color = badgeColor) }
            }
            content()
        }
    }
}

@Composable
private fun PairingSteps() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(
            L.settings.adbConnect.tapStartPairingANotificationAppears,
            L.settings.adbConnect.tapPairDeviceWithPairingCode,
            L.settings.adbConnect.pullDownTheNotificationShadeAnd,
        ).forEachIndexed { i, text -> Hint(L.settings.shell.step(i + 1, text)) }
        Text(
            L.settings.adbConnect.stayInSettingsWhileYouDo,
            fontSize = 12.sp, color = Amber, fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun PairingStatus(pairing: Pairing, host: String) {
    val (text, color) = when (pairing) {
        Pairing.Idle -> return
        Pairing.Searching -> L.settings.adbConnect.waitingForThePairingDialog to MaterialTheme.colorScheme.primary
        is Pairing.Ready -> L.settings.adbConnect.pairingDialogFoundOnPortPort(pairing.port) to MaterialTheme.colorScheme.primary
        is Pairing.InProgress -> L.settings.adbConnect.pairingWithHostPort(host, pairing.port) to MaterialTheme.colorScheme.primary
        Pairing.Paired -> L.settings.adbConnect.pairedYouWontNeedToDo to QuotaGreen
        is Pairing.Failed -> pairing.message to MaterialTheme.colorScheme.error
    }
    Surface(shape = RoundedCornerShape(10.dp), color = color.copy(alpha = 0.1f)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pairing is Pairing.Searching || pairing is Pairing.InProgress) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = color)
                Spacer(Modifier.width(10.dp))
            }
            Text(text, fontSize = 12.5.sp, color = color)
        }
    }
}

@Composable
private fun ManualPairing(enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    val foreground = setupForeground()
    if (!open || !foreground) {
        TextButton(onClick = { open = true }, modifier = Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.pairManuallyInstead)) { Text(L.settings.adbConnect.pairManuallyInstead) }
        return
    }
    // Never save credentials in a visit or carry them into another attempt.
    var port by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    LaunchedEffect(enabled) {
        if (!enabled) { code = ""; port = "" }
    }
    LaunchedEffect(code, port) {
        if (code.isNotEmpty() || port.isNotEmpty()) {
            delay(60_000)
            code = ""; port = ""
        }
    }
    TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp)) {
        Text(if (open) L.settings.adbConnect.hideManualPairing else L.settings.adbConnect.pairManuallyInstead, fontSize = 12.5.sp)
    }
    Hint(L.settings.adbConnect.useThisOnASplitScreen)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = port, onValueChange = { port = it.filter(Char::isDigit).take(5) }, label = { Text(L.settings.setup.pairingPort) }, singleLine = true,
            modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        OutlinedTextField(
            value = code, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), onValueChange = { code = it.filter(Char::isDigit).take(6) }, label = { Text(L.common.code) }, singleLine = true,
            modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
    }
    Button(
        enabled = enabled && (port.toIntOrNull() ?: 0) in 1..65535 && code.length == 6,
        onClick = { AdbConnectManager.pairManually(port.toInt(), code); code = ""; port = "" }
    ) { Text(L.settings.adbConnect.pair) }
}

@Composable
internal fun CheckRow(label: String, on: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (on) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null,
            tint = if (on) QuotaGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f), modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(if (on) L.common.on else L.common.off, fontSize = 12.sp, color = if (on) QuotaGreen else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
    }
}

@Composable
internal fun Pill(text: String, color: Color) {
    Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = color)
}

@Composable
internal fun Hint(text: String) =
    Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun Mono(text: String) = Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)) {
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(10.dp))
}

/** Under "Turn Wireless debugging on by itself": how long Wireless debugging AntiGem switched on may go unused (Off: it stays on). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WirelessIdleOffChoice(minutes: Int) {
    Column(Modifier.searchableSetting(SettingsSection.ADB_CONNECT, L.settings.adbConnect.turnItOffWhenUnused, hint = L.settings.adbConnect.turnItOffWhenUnusedHint, keywords = "idle wireless debugging timeout"),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(L.settings.adbConnect.turnItOffWhenUnused, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Hint(L.settings.adbConnect.turnItOffWhenUnusedHint)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AdbConnectManager.WIRELESS_IDLE_OFF_CHOICES.forEach { m ->
                FilterChip(
                    selected = m == minutes,
                    onClick = { AdbConnectManager.setWirelessIdleOff(m) },
                    label = { Text(if (m == 0) L.common.off else L.settings.adbConnect.idleMinutes(m), fontSize = 12.5.sp) }
                )
            }
        }
    }
}
