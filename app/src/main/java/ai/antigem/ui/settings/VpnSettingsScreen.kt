@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ai.antigem.ui.settings

import ai.antigem.data.netcap.NetcapFeature
import ai.antigem.data.netcap.NetcapManager
import ai.antigem.data.netcap.NetcapVpnService
import ai.antigem.i18n.L
import ai.antigem.theme.QuotaGreen
import ai.antigem.ui.settings.components.SettingsCardRow
import ai.antigem.ui.settings.components.SettingsGap
import ai.antigem.ui.settings.components.SettingsDetailRow
import ai.antigem.ui.settings.components.settingsScroll
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchableSetting
import ai.antigem.ui.netcap.CertMissingDialog
import ai.antigem.ui.netcap.certWarningNeeded
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Settings → VPN: starts and stops the built-in VPN tunnel for apps, with engine download progress. */
@Composable
internal fun VpnSettingsScreen(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { NetcapFeature.init(context) }
    val st by NetcapManager.state.collectAsState()
    val featureOn by NetcapFeature.on.collectAsState()
    val foreground = setupForeground()
    // permissions, the tunnel and the certificate can change in the phone's Settings: read them again on return
    var resumed by remember { mutableIntStateOf(0) }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumed++ }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    if (foreground) LaunchedEffect(context) {
        while (true) {
            NetcapFeature.refresh(context)
            delay(1500)
        }
    }

    val previous = remember(context) {
        NetcapManager.Prefs.lastApps(context).distinct().filter { it != context.packageName }.toTypedArray()
    }
    val selected = rememberSetupChoices(*previous)
    var picking by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageError by remember { mutableStateOf(false) }
    var askCert by remember { mutableStateOf(false) }
    val certAnchor = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }

    val dim = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
    val errorColor = MaterialTheme.colorScheme.error
    val mb = { bytes: Long -> L.settings.setup.mb("%.1f".format(bytes / 1_000_000.0)) }

    if (picking && LocalSettingsPresented.current) {
        CaptureApps(selected, onDismiss = { picking = false }) { result ->
            selected.clear()
            selected.addAll(result)
            picking = false
        }
    }

    val startVpn: () -> Unit = {
        val apps = selected.distinct().toList()
        if (apps.isEmpty()) {
            message = L.settings.vpn.needApps
            messageError = true
        } else {
            busy = true
            message = null
            scope.launch {
                if (!NetcapFeature.isOn(context)) NetcapFeature.setOn(context, true)
                val err = NetcapVpnService.startCapture(context, apps).exceptionOrNull()
                when {
                    err == null -> {
                        message = L.settings.vpn.startedMessage
                        messageError = false
                    }
                    err.message == L.netcap.service.vpnDenied -> {
                        message = L.settings.vpn.vpnDenied
                        messageError = true
                    }
                    else -> {
                        message = L.settings.vpn.startError(err.message ?: err.javaClass.simpleName)
                        messageError = true
                    }
                }
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val engineBusy = st.engine == NetcapManager.Engine.DOWNLOADING || st.engine == NetcapManager.Engine.STARTING
        val statusIcon = when {
            st.capturing -> Icons.Outlined.Lock
            st.engine == NetcapManager.Engine.ERROR || st.engine == NetcapManager.Engine.DOWNLOAD_FAILED -> Icons.Outlined.ErrorOutline
            engineBusy -> Icons.Outlined.Download
            else -> Icons.Outlined.PowerSettingsNew
        }
        val statusTint = when {
            st.capturing -> QuotaGreen
            st.engine == NetcapManager.Engine.ERROR || st.engine == NetcapManager.Engine.DOWNLOAD_FAILED -> errorColor
            engineBusy -> MaterialTheme.colorScheme.primary
            else -> dim
        }
        val engineText = when (st.engine) {
            NetcapManager.Engine.STOPPED -> L.settings.vpn.engineStopped
            NetcapManager.Engine.DOWNLOADING -> L.settings.vpn.engineDownloading
            NetcapManager.Engine.STARTING -> L.settings.vpn.engineStarting
            NetcapManager.Engine.RUNNING -> L.settings.vpn.engineRunning
            NetcapManager.Engine.ERROR -> L.settings.vpn.engineError(st.error ?: "?")
            NetcapManager.Engine.DOWNLOAD_FAILED -> L.settings.vpn.engineDownloadFailed(st.error ?: "?")
        }
        val engineError = st.engine == NetcapManager.Engine.ERROR || st.engine == NetcapManager.Engine.DOWNLOAD_FAILED

        SettingsCardRow {
            SearchableSetting(SettingsSection.VPN, L.settings.vpn.statusTitle,
                hint = L.settings.vpn.statusHint, keywords = "vpn tunnel status engine download") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(statusIcon, null, tint = statusTint, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (st.capturing) L.settings.vpn.running else L.settings.vpn.stopped,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            if (st.capturing) {
                                Text(L.settings.vpn.capturingApps(st.apps.joinToString(", ").ifBlank { "…" }),
                                    fontSize = 12.sp, color = dim)
                            }
                        }
                        if (engineBusy || busy) {
                            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                    SettingsDetailRow(L.settings.vpn.engine, engineText,
                        valueColor = if (engineError) errorColor else MaterialTheme.colorScheme.onSurface)
                    if (st.engine == NetcapManager.Engine.DOWNLOADING) {
                        val percent = if (st.downloadTotal > 0) {
                            ((st.downloaded * 100) / st.downloadTotal).coerceIn(0, 100)
                        } else 0
                        Text(
                            L.settings.vpn.engineDownloadingProgress(mb(st.downloaded), mb(st.downloadTotal), percent),
                            fontSize = 12.5.sp, color = dim
                        )
                        LinearProgressIndicator(
                            progress = {
                                if (st.downloadTotal > 0) (st.downloaded.toFloat() / st.downloadTotal).coerceIn(0f, 1f) else 0f
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (st.capturing && st.flows > 0) {
                        Text(L.settings.vpn.flows(st.flows), fontSize = 12.5.sp, color = dim)
                    }
                    Text(L.settings.vpn.engineNote, fontSize = 12.sp, color = dim)
                }
            }
        }

        SettingsCardRow {
            SearchableSetting(SettingsSection.VPN, L.settings.vpn.apps,
                hint = L.settings.vpn.appsHint, keywords = "vpn apps route select tunnel choose") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L.settings.vpn.apps, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Hint(L.settings.vpn.appsHint)
                    if (selected.isEmpty()) {
                        Text(L.settings.vpn.needApps, fontSize = 12.5.sp, color = Amber)
                    } else {
                        Text(L.settings.vpn.selectedApps(selected.size), fontSize = 12.5.sp, color = dim)
                        val shown = if (selected.size > 8) selected.take(8) else selected
                        Mono(shown.joinToString("\n") + if (selected.size > 8) "\n…" else "")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = !st.capturing && !busy, onClick = { picking = true }) {
                            Text(L.settings.vpn.chooseApps)
                        }
                    }
                }
            }
        }

        SettingsCardRow {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                message?.let { text ->
                    val color = if (messageError) errorColor else QuotaGreen
                    Surface(shape = RoundedCornerShape(10.dp), color = color.copy(alpha = 0.10f)) {
                        Text(text, Modifier.fillMaxWidth().padding(10.dp), fontSize = 12.5.sp, color = color)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (st.capturing) {
                        Button(onClick = {
                            message = null
                            NetcapVpnService.stop()
                        }, modifier = Modifier.searchableSetting(SettingsSection.VPN, L.settings.vpn.stop)) {
                            Text(L.settings.vpn.stop)
                        }
                    } else {
                        Button(
                            enabled = selected.isNotEmpty() && !busy,
                            onClick = { if (certWarningNeeded(context)) askCert = true else startVpn() },
                            modifier = Modifier.searchableSetting(SettingsSection.VPN, L.settings.vpn.start)
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text(if (st.engine == NetcapManager.Engine.DOWNLOADING) L.settings.vpn.downloading else L.settings.vpn.starting)
                            } else {
                                Text(L.settings.vpn.start)
                            }
                        }
                    }
                    if (askCert && LocalSettingsPresented.current) {
                        CertMissingDialog(
                            onInstall = {
                                askCert = false
                                scope.launch { certAnchor.bringIntoView() }
                            },
                            onStartAnyway = { askCert = false; startVpn() },
                            onDismiss = { askCert = false }
                        )
                    }
                }
                Surface(shape = RoundedCornerShape(10.dp), color = errorColor.copy(alpha = 0.08f)) {
                    Row(Modifier.fillMaxWidth().padding(10.dp)) {
                        Icon(Icons.Outlined.ErrorOutline, null, tint = errorColor, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(L.settings.vpn.bankingNote, fontSize = 12.sp)
                    }
                }
                if (!featureOn && !st.capturing && !busy) {
                    Hint(L.settings.vpn.engineNote)
                }
            }
        }

        // the engine's certificate: what HTTPS decryption needs, installed from here or the Network Interceptor page
        Box(Modifier.bringIntoViewRequester(certAnchor)) {
            NetcapCertSection(cardBg, cardBorder, resumed)
        }
    }
}
