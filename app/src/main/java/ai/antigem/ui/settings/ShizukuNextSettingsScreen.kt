package ai.antigem.ui.settings

import ai.antigem.data.adb.DeviceAccess
import ai.antigem.data.adb.ShizukuShell
import ai.antigem.i18n.L
import ai.antigem.theme.QuotaGreen
import ai.antigem.ui.settings.components.SettingsCardRow
import ai.antigem.ui.settings.components.SettingsGap
import ai.antigem.ui.settings.components.SettingsDetailRow
import ai.antigem.ui.settings.components.settingsScroll
import ai.antigem.ui.settings.search.SearchableSetting
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class ShizukuHeader(val icon: ImageVector, val tint: Color, val title: String, val subtitle: String)

private fun outcomeMessage(outcome: ShizukuShell.InstallOutcome): Pair<String?, Boolean> = when (outcome) {
    ShizukuShell.InstallOutcome.InstallerOpened -> L.settings.shizukuNext.installStarted to true
    ShizukuShell.InstallOutcome.NeedsUnknownSources -> L.settings.shizukuNext.unknownSources to false
    ShizukuShell.InstallOutcome.BundledMissing -> L.settings.shizukuNext.bundledMissing to false
    ShizukuShell.InstallOutcome.AppOpened, ShizukuShell.InstallOutcome.AppInfoOpened -> null to true
    is ShizukuShell.InstallOutcome.Failed -> L.settings.shizukuNext.installError(outcome.message) to false
}

/** Settings → Shizuku-Next: its own status, bundled installer, open/allow controls and a shell test. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShizukuNextSettingsScreen(cardBg: Color, cardBorder: BorderStroke) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by ShizukuShell.status.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<String?>(null) }
    var outcomeOk by remember { mutableStateOf(false) }
    var testRunning by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    val hasBundled = remember(context) { ShizukuShell.hasBundledApk(context) }

    if (setupForeground()) LaunchedEffect(context) {
        ShizukuShell.init(context)
        while (true) {
            ShizukuShell.refresh()
            delay(1500)
        }
    }

    fun report(result: ShizukuShell.InstallOutcome) {
        val (message, ok) = outcomeMessage(result)
        outcome = message
        outcomeOk = ok
    }

    val header = when {
        !status.installed && !status.running ->
            ShizukuHeader(Icons.Outlined.Download, Amber, L.settings.shizukuNext.statusMissing, L.settings.shizukuNext.statusMissingHint)
        status.appOff ->
            ShizukuHeader(Icons.Outlined.PowerSettingsNew, Amber, L.settings.shizukuNext.statusAppOff, L.settings.shizukuNext.statusAppOffHint)
        !status.running ->
            ShizukuHeader(Icons.Outlined.PowerSettingsNew, Amber, L.settings.shizukuNext.statusStopped, L.settings.shizukuNext.statusStoppedHint)
        status.tooOld ->
            ShizukuHeader(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.shizukuNext.statusTooOld, L.settings.shizukuNext.statusTooOldHint)
        status.isNext && !status.nextSupported ->
            ShizukuHeader(Icons.Outlined.ErrorOutline, MaterialTheme.colorScheme.error, L.settings.shizukuNext.statusUpdate, L.settings.shizukuNext.statusUpdateHint)
        !status.granted ->
            ShizukuHeader(Icons.Outlined.Lock, Amber, L.settings.shizukuNext.statusPermission, L.settings.shizukuNext.statusPermissionHint)
        else ->
            ShizukuHeader(Icons.Outlined.PhonelinkSetup, QuotaGreen, L.settings.shizukuNext.statusReady,
                L.settings.shizukuNext.statusReadyHint(status.userLabel, status.versionName.ifBlank { ShizukuShell.NEXT_VERSION_NAME }))
    }

    Column(
        Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = SettingsGap),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsCardRow {
            SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.statusTitle,
                hint = L.settings.shizukuNext.statusHint, keywords = "shizuku next status installed version service") {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(header.icon, null, tint = header.tint, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(header.title, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(header.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        }
                        IconButton(onClick = { ShizukuShell.refresh() }) {
                            Icon(Icons.Outlined.Refresh, L.settings.shizukuNext.refresh)
                        }
                    }
                    SettingsDetailRow(L.settings.shizukuNext.installed,
                        if (status.installed) status.versionName.ifBlank { L.settings.shizukuNext.missingValue } else L.settings.shizukuNext.notInstalled)
                    SettingsDetailRow(L.settings.shizukuNext.version, status.versionName.ifBlank { L.settings.shizukuNext.missingValue })
                    SettingsDetailRow(L.settings.shizukuNext.bundledVersion, ShizukuShell.NEXT_VERSION_NAME)
                    SettingsDetailRow(L.settings.shizukuNext.service,
                        if (status.running) L.settings.shizukuNext.running else L.settings.shizukuNext.notRunning)
                    SettingsDetailRow(L.settings.shizukuNext.permission,
                        if (status.granted) L.settings.shizukuNext.granted else L.settings.shizukuNext.notGranted)
                    if (status.running && !status.tooOld) {
                        SettingsDetailRow(L.settings.shizukuNext.user, status.userLabel)
                        SettingsDetailRow(L.settings.shizukuNext.apiLevel, status.version.toString())
                    }
                }
            }
        }

        SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.installTitle,
            hint = L.settings.shizukuNext.installHint, keywords = "shizuku next install bundled apk update") {
            StepCard(1, L.settings.shizukuNext.installTitle,
                if (status.installed && (!status.isNext || status.nextSupported)) L.common.installed else null,
                cardBg, cardBorder) {
                Hint(L.settings.shizukuNext.installHint)
                SettingsDetailRow(L.settings.shizukuNext.bundledVersion, ShizukuShell.NEXT_VERSION_NAME)
                if (!hasBundled) {
                    Text(L.settings.shizukuNext.bundledMissing, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
                }
                if (status.installed && status.isNext && !status.nextSupported) {
                    Text(L.settings.shizukuNext.updateRequired(status.versionName, ShizukuShell.NEXT_VERSION_NAME),
                        fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
                }
                if (status.installed && status.isNext && status.versionCode > ShizukuShell.NEXT_VERSION_CODE) {
                    Hint(L.settings.shizukuNext.newerInstalled(status.versionName, ShizukuShell.NEXT_VERSION_NAME))
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = {
                        busy = true
                        outcome = null
                        scope.launch {
                            report(ShizukuShell.installBundled(context))
                            busy = false
                            ShizukuShell.refresh()
                        }
                    }) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (status.installed) L.settings.shizukuNext.openInstaller else L.settings.shizukuNext.installBundled)
                    }
                }
            }
        }

        SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.openApp,
            hint = L.settings.shizukuNext.openAppHint, keywords = "shizuku next open app info") {
            StepCard(2, L.settings.shizukuNext.openApp,
                if (status.installed && status.running) L.settings.shizukuNext.running else null, cardBg, cardBorder) {
                Hint(L.settings.shizukuNext.openAppHint)
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    outcome = null
                    scope.launch {
                        report(ShizukuShell.openShizuku(context))
                        busy = false
                        ShizukuShell.refresh()
                    }
                }) { Text(L.settings.shizukuNext.openApp) }
            }
        }

        SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.allowTitle,
            hint = L.settings.shizukuNext.allowHint, keywords = "shizuku next permission grant allow") {
            StepCard(3, L.settings.shizukuNext.allowTitle,
                if (status.granted) L.common.allowed else null, cardBg, cardBorder) {
                Hint(L.settings.shizukuNext.allowHint)
                if (status.denied) {
                    Text(L.settings.shizukuNext.allowDenied, fontSize = 12.5.sp, color = MaterialTheme.colorScheme.error)
                }
                if (!status.granted) {
                    if (!status.running) Hint(L.settings.shizukuNext.allowUnavailable)
                    Button(enabled = status.running && !status.tooOld, onClick = {
                        ShizukuShell.requestPermission()
                        ShizukuShell.refresh()
                    }) { Text(L.settings.shizukuNext.allow) }
                }
            }
        }

        if (outcome != null) {
            val color = if (outcomeOk) QuotaGreen else MaterialTheme.colorScheme.error
            Surface(shape = RoundedCornerShape(10.dp), color = color.copy(alpha = 0.10f)) {
                Text(outcome.orEmpty(), Modifier.fillMaxWidth().padding(10.dp), fontSize = 12.5.sp, color = color)
            }
        }

        if (status.ready) {
            SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.test,
                hint = L.settings.shizukuNext.testHint, keywords = "shizuku next test shell id") {
                SettingsCardRow {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(L.settings.shizukuNext.test, fontSize = 14.5.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f))
                            OutlinedButton(enabled = !testRunning, onClick = {
                                testRunning = true
                                testResult = null
                                scope.launch {
                                    val result = DeviceAccess.shell("id", 20, DeviceAccess.Mode.SHIZUKU)
                                    testResult = result.output.trim().ifBlank { L.settings.shell.exitCode(result.exitCode) }
                                    testRunning = false
                                }
                            }) {
                                Text(if (testRunning) L.settings.shizukuNext.testing else L.settings.shizukuNext.runTest)
                            }
                        }
                        Hint(L.settings.shizukuNext.testHint)
                        testResult?.let { Mono(it) }
                    }
                }
            }
        }

        SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.howTitle,
            hint = L.settings.shizukuNext.how, keywords = "shizuku next setup reboot guide") {
            SettingsCardRow {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L.settings.shizukuNext.howTitle, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Hint(L.settings.shizukuNext.how)
                }
            }
        }

        SearchableSetting(SettingsSection.SHIZUKU_NEXT, L.settings.shizukuNext.releasePage,
            hint = L.settings.shizukuNext.releaseHint, keywords = "shizuku next github release download") {
            SettingsCardRow {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L.settings.shizukuNext.releasePage, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    Hint(L.settings.shizukuNext.releaseHint)
                    OutlinedButton(onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ShizukuShell.NEXT_RELEASE_URL))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) {
                        Icon(Icons.Outlined.OpenInNew, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(L.settings.shizukuNext.releasePage)
                    }
                }
            }
        }
    }
}
