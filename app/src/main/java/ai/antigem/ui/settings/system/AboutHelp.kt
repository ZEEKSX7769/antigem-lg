package ai.antigem.ui.settings

import ai.antigem.i18n.L
import ai.antigem.ui.settings.components.*
import ai.antigem.ui.settings.connections.ConnectionCard
import ai.antigem.ui.settings.connections.ConnectionColumn
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchableSetting
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ai.antigem.ui.settings.home.SettingsHomeIcons
import ai.antigem.ui.settings.home.homeAccents
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ai.antigem.BuildConfig
import ai.antigem.R
import ai.antigem.data.remote.BridgeInfo
import ai.antigem.ui.settings.home.DirectoryLinks
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource

@Composable
internal fun AboutHelp(support: Boolean, open: (SettingsSection) -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    // Developer options: the version tapped 7 times (a toast counts down from the 3rd tap)
    var versionTaps by remember { mutableStateOf(0) }
    var lastVersionTap by remember { mutableStateOf(0L) }
    val tapToast = remember { arrayOfNulls<android.widget.Toast>(1) }
    fun toast(text: String) {
        tapToast[0]?.cancel()
        tapToast[0] = android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).also { it.show() }
    }
    fun onVersionTap() {
        val options = ai.antigem.data.debug.DeveloperOptions
        if (options.isOn(context)) {
            toast(L.settings.developer.alreadyOn)
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        // a pause of a few seconds starts the count again
        versionTaps = if (now - lastVersionTap > 3000) 1 else versionTaps + 1
        lastVersionTap = now
        val left = options.TAPS_TO_UNLOCK - versionTaps
        when {
            left <= 0 -> {
                versionTaps = 0
                coroutineScope.launch {
                    val inspectorBack = options.unlock(context)
                    toast(if (inspectorBack) "${L.settings.developer.unlocked}\n${L.settings.developer.inspectorBack}" else L.settings.developer.unlocked)
                }
            }
            versionTaps >= 3 -> toast(L.settings.developer.tapsLeft(left))
        }
    }
    // the easter egg: the icon tapped 5 times (it spins, gems rain, a message)
    var iconTaps by remember { mutableStateOf(0) }
    var lastIconTap by remember { mutableStateOf(0L) }
    var eggOn by remember { mutableStateOf(false) }
    // after the egg: the Gem Vault game, full screen
    var vaultOpen by rememberSaveable { mutableStateOf(false) }
    val iconSpin = remember { androidx.compose.animation.core.Animatable(0f) }

    Box(Modifier.fillMaxSize()) {
        ConnectionColumn {
            SettingsCardRow {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    val appName = stringResource(R.string.app_name)
                    ai.antigem.ui.components.AppIconImage(
                        contentDescription = appName,
                        modifier = Modifier
                            .size(52.dp)
                            .graphicsLayer { rotationZ = iconSpin.value }
                            .clip(RoundedCornerShape(16.dp))
                            // plain taps, not a button: the easter egg stays hidden (also from TalkBack)
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    iconTaps = if (now - lastIconTap > 1500) 1 else iconTaps + 1
                                    lastIconTap = now
                                    if (iconTaps >= 5 && !eggOn && !vaultOpen) {
                                        iconTaps = 0
                                        eggOn = true
                                        if (!animationsOff(context)) coroutineScope.launch {
                                            iconSpin.snapTo(0f)
                                            iconSpin.animateTo(720f, androidx.compose.animation.core.tween(1100))
                                            iconSpin.snapTo(0f)
                                        }
                                    }
                                }
                            }
                    )
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(appName, style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = ::onVersionTap) {
                            Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        }
                    }
                }
            }
            DirectoryLinks(
                SettingsSection.UPDATES to Icons.Outlined.SystemUpdateAlt,
                SettingsSection.CHANGELOG to Icons.Outlined.History,
                SettingsSection.TROUBLESHOOT to Icons.Outlined.HealthAndSafety,
                open = open
            )
            val links = buildList {
                add(SettingsSection.ABOUT to Icons.Outlined.Info)
                if (support) add(SettingsSection.DONATE to Icons.Outlined.FavoriteBorder)
            }
            DirectoryLinks(*links.toTypedArray(), open = open)
        }
        if (LocalSettingsPresented.current) {
            if (eggOn) GemRainEasterEgg(onDone = { eggOn = false; vaultOpen = true })
            if (vaultOpen) GemVaultGame(onClose = { vaultOpen = false })
        }
    }
}

@Composable
internal fun AppInformation() {
    val context = LocalContext.current
    val bridge by BridgeInfo.version.collectAsState()
    val details = L.settings.dialog
    val colors = homeAccents()
    fun link(title: String, url: String, icon: androidx.compose.ui.graphics.vector.ImageVector) =
        SettingsRowItem(icon, colors[0], title) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                .onFailure { Toast.makeText(context, details.pageUnavailable, Toast.LENGTH_SHORT).show() }
        }
    ConnectionColumn {
        ConnectionCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ai.antigem.ui.components.AppIconImage(null, Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_name), fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
                    Text("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        fontSize = 12.5.sp, lineHeight = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = .2f), thickness = .5.dp)
            Text(details.buildPackageInformation, Modifier.searchableSetting(SettingsSection.ABOUT,
                L.settings.dialog.buildPackageInformation, keywords = "version application id architecture variant"),
                fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            SettingsDetailRow(details.applicationId, BuildConfig.APPLICATION_ID,
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.dialog.applicationId))
            SettingsDetailRow(details.buildType, BuildConfig.BUILD_TYPE.uppercase(),
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.dialog.buildType))
            val variant = when {
                BuildConfig.TARGET_ABI == "x86_64" -> "x86_64"
                BuildConfig.HAS_CHROOT -> "${details.variantChroot} · ${BuildConfig.TARGET_ABI}"
                else -> "${details.variantNormal} · ${BuildConfig.TARGET_ABI}"
            }
            SettingsDetailRow(details.variant, variant,
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.dialog.variant))
            val version = bridge
            val mismatch = version != null && BridgeInfo.compareBridgeToApp(version) != 0
            SettingsDetailRow(
                L.settings.serversSettings.ideBridge,
                when {
                    version == null -> details.notConnected
                    mismatch -> details.vBvAppIsVVersion(version, BuildConfig.VERSION_NAME)
                    else -> "v$version"
                },
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.serversSettings.ideBridge, keywords = "version compatibility"),
                valueColor = when {
                    version == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    mismatch -> colors[2]
                    else -> colors[1]
                }
            )
        }
        ConnectionCard {
            Row(Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.eta.system),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(SettingsHomeIcons.Device, null, Modifier.size(24.dp), tint = colors[0])
                Text(L.settings.eta.system, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
            }
            val device = if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL
                else "${Build.MANUFACTURER} ${Build.MODEL}"
            SettingsDetailRow(L.settings.troubleshoot.device, device,
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.troubleshoot.device, keywords = "model manufacturer phone"))
            SettingsDetailRow(details.android, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.dialog.android, keywords = "os sdk api"))
            SettingsDetailRow(details.nativeArchitecture, Build.SUPPORTED_ABIS.firstOrNull() ?: BuildConfig.TARGET_ABI,
                Modifier.searchableSetting(SettingsSection.ABOUT, L.settings.dialog.nativeArchitecture, keywords = "cpu abi"))
        }
        SearchableSetting(SettingsSection.ABOUT, L.settings.dialog.resourcesRepository, keywords = "discord github community links help") {
            Column {
                SettingsGroupLabel(details.resourcesRepository)
                SettingsRowGroup(listOf(
                    link(details.discordCommunity, stringResource(R.string.discord_invite_url), Icons.Outlined.Forum),
                    link(details.githubRepository, "https://github.com/ZEEKSX7769/antigem-lg", Icons.Outlined.Code),
                    link(details.releaseChangelogs, "https://github.com/ZEEKSX7769/antigem-lg/releases", Icons.Outlined.History)
                ))
            }
        }
    }
}
