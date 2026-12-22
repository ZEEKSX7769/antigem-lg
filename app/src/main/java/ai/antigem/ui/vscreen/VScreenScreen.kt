package ai.antigem.ui.vscreen

import ai.antigem.theme.AppColors
import ai.antigem.ui.components.AppModalBottomSheet
import ai.antigem.ui.components.LocalChatPage
import ai.antigem.ui.components.capturePage
import ai.antigem.ui.components.rememberPane
import ai.antigem.ui.components.uiSurfacePanel
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import ai.antigem.data.automation.AndroidAutomation
import ai.antigem.data.vscreen.VScreen
import ai.antigem.i18n.L
import ai.antigem.theme.QuotaGreen
import ai.antigem.ui.components.AppToastHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The live preview, shared by the standalone activity and the in-app overlay. */
@Composable
fun VScreenScreen(
    onClose: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
    inOverlay: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by VScreen.state.collectAsState()
    if (inOverlay && !state.running) return
    var starting by remember { mutableStateOf(false) }
    var startError by remember { mutableStateOf<String?>(null) }
    var showApps by remember { mutableStateOf(false) }
    var confirmStop by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var aiActive by remember { mutableStateOf(false) }
    var tasks by remember { mutableStateOf<List<VScreen.Task>>(emptyList()) }
    var resumed by remember { mutableStateOf(false) }
    val previewOwner = remember { Any() }

    LifecycleResumeEffect(previewOwner) {
        VScreen.setPreviewVisible(previewOwner, true)
        resumed = true
        onPauseOrDispose {
            resumed = false
            VScreen.setPreviewVisible(previewOwner, false)
        }
    }

    suspend fun start() {
        starting = true
        startError = null
        VScreen.ensureRunning(context).onFailure { startError = it.message }
        starting = false
    }
    if (!inOverlay) LaunchedEffect(Unit) { if (!VScreen.state.value.running) start() }
    // the status dot and which apps are where, while this is shown
    LaunchedEffect(resumed, state.displayId) {
        while (resumed && state.running) {
            aiActive = System.currentTimeMillis() - VScreen.aiUsedAt < 5_000
            tasks = runCatching { VScreen.tasks() }.getOrDefault(emptyList())
            delay(1_500)
        }
    }
    val here = tasks.filter { it.displayId == state.displayId && state.running }
    val front = here.firstOrNull()?.pkg

    // Apple-style Liquid Glass surface: the captured scene supplies the live backdrop for floating controls.
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.background
    val glassPage = rememberPane(surface)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        disabledBorderColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        disabledContainerColor = Color.Transparent
    )
    val windowPadding = if (inOverlay) Modifier else Modifier.systemBarsPadding().imePadding()
    Surface(modifier.fillMaxSize(), color = surface) {
        CompositionLocalProvider(LocalChatPage provides glassPage) {
            Box(Modifier.fillMaxSize().then(windowPadding)) {
                // Scene captured by the glass controls: rounded device frame over the page surface.
                Column(Modifier.fillMaxSize().capturePage(glassPage)) {
                    Spacer(Modifier.height(76.dp))
                    Box(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(Color.Black)
                            .border(1.dp, ink.copy(alpha = 0.14f), RoundedCornerShape(28.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.running) {
                            if (resumed) AndroidView(factory = { VScreenView(it) }, modifier = Modifier.fillMaxSize())
                        } else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                            if (starting) {
                                CircularProgressIndicator(Modifier.size(28.dp), color = Color.White)
                                Spacer(Modifier.height(12.dp))
                                Text(L.vscreen.screen.starting, color = Color.White, fontSize = 13.sp)
                            } else {
                                Text(L.vscreen.screen.off, color = Color.White, fontSize = 14.sp)
                                (startError ?: state.message)?.let {
                                    Spacer(Modifier.height(8.dp))
                                    Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp)
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { scope.launch { start() } }) { Text(L.common.start) }
                            }
                        }
                    }
                    Spacer(Modifier.height(if (state.running) 152.dp else 16.dp))
                }

                // Floating glass top bar: back or minimize, title, AI activity and the app in front.
                Row(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .uiSurfacePanel(RoundedCornerShape(26.dp), opacity = 0.84f)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = if (inOverlay) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (inOverlay) L.vscreen.screen.minimize else L.common.back
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(L.vscreen.screen.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        if (state.running) Text(
                            front?.let { appLabel(context, it) } ?: L.vscreen.screen.nothingOpen,
                            fontSize = 11.5.sp, color = ink.copy(alpha = 0.62f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.running) {
                        Row(
                            Modifier.clip(RoundedCornerShape(50)).background(ink.copy(alpha = 0.07f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (aiActive) QuotaGreen else ink.copy(alpha = 0.3f)))
                            Spacer(Modifier.width(6.dp))
                            Text(if (aiActive) L.vscreen.screen.aiActive else L.vscreen.screen.idle, fontSize = 11.5.sp)
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                }

                // Floating glass composer and iOS-style dock.
                if (state.running) {
                    Column(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // The virtual screen has no keyboard: text goes into its focused field.
                        Row(
                            Modifier.fillMaxWidth().uiSurfacePanel(RoundedCornerShape(28.dp), opacity = 0.88f)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = typed, onValueChange = { typed = it }, singleLine = true,
                                placeholder = { Text(L.vscreen.screen.typeHint, fontSize = 13.sp) },
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            GlassCircleButton(
                                icon = Icons.AutoMirrored.Filled.Send,
                                contentDescription = L.vscreen.screen.type,
                                enabled = typed.isNotEmpty()
                            ) {
                                when (AndroidAutomation.typeOnVirtual(typed)) {
                                    AndroidAutomation.TypeResult.OK -> typed = ""
                                    AndroidAutomation.TypeResult.NO_FIELD -> AppToastHelper.showToast(L.vscreen.screen.tapAFieldFirst)
                                    AndroidAutomation.TypeResult.NO_SERVICE -> AppToastHelper.showToast(L.vscreen.screen.noAccessibility)
                                    AndroidAutomation.TypeResult.REFUSED -> AppToastHelper.showToast(L.vscreen.screen.fieldRefused)
                                    AndroidAutomation.TypeResult.NOT_RUNNING -> Unit
                                }
                            }
                            Spacer(Modifier.width(4.dp))
                            GlassCircleButton(
                                icon = Icons.Outlined.KeyboardArrowRight,
                                contentDescription = L.vscreen.screen.enter
                            ) { scope.launch { runCatching { VScreen.key(KeyEvent.KEYCODE_ENTER) } } }
                        }
                        Row(
                            Modifier.fillMaxWidth().uiSurfacePanel(RoundedCornerShape(28.dp), opacity = 0.86f)
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            GlassDockButton(Icons.AutoMirrored.Outlined.Undo, L.common.back) {
                                scope.launch { runCatching { VScreen.key(KeyEvent.KEYCODE_BACK) } }
                            }
                            GlassDockButton(Icons.Outlined.Apps, L.vscreen.screen.apps) { showApps = true }
                            GlassDockButton(Icons.Outlined.PhoneAndroid, L.vscreen.screen.toMyScreen) {
                                val task = here.firstOrNull()
                                if (task == null) AppToastHelper.showToast(L.vscreen.screen.nothingOpen)
                                else scope.launch {
                                    if (VScreen.moveTask(task.taskId, android.view.Display.DEFAULT_DISPLAY)) onLeave()
                                    else AppToastHelper.showToast(L.vscreen.screen.moveFailed)
                                }
                            }
                            GlassDockButton(Icons.Outlined.Stop, L.common.stop) {
                                if (inOverlay || here.isNotEmpty()) confirmStop = true else scope.launch { VScreen.stop(); onClose() }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showApps) AppsSheet(
        context = context,
        onYourScreen = tasks.filter { it.displayId == android.view.Display.DEFAULT_DISPLAY },
        onDismiss = { showApps = false },
        onOpen = { pkg, intent ->
            showApps = false
            scope.launch {
                runCatching {
                    VScreen.pullOver(pkg)
                    VScreen.launch(intent)
                    delay(600)
                    if (!VScreen.keepOnVirtual(pkg)) AppToastHelper.showToast(L.vscreen.screen.refusesVirtual)
                }.onFailure { AppToastHelper.showToast(it.message ?: L.vscreen.screen.moveFailed) }
            }
        },
        onBringHere = { task ->
            showApps = false
            scope.launch { if (!VScreen.moveTask(task.taskId, state.displayId)) AppToastHelper.showToast(L.vscreen.screen.moveFailed) }
        }
    )

    if (confirmStop) AlertDialog(
        onDismissRequest = { confirmStop = false },
        title = { Text(L.vscreen.screen.stopTitle) },
        text = { Text(L.vscreen.screen.stopText) },
        confirmButton = {
            TextButton(onClick = { confirmStop = false; scope.launch { VScreen.stop(); onClose() } }) { Text(L.common.stop) }
        },
        dismissButton = { TextButton(onClick = { confirmStop = false }) { Text(L.common.cancel) } }
    )
}

@Composable
private fun GlassCircleButton(icon: ImageVector, contentDescription: String, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(ink.copy(alpha = if (enabled) 0.08f else 0.03f))
            .uiSurfacePanel(CircleShape, opacity = 0.9f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(18.dp),
            tint = if (enabled) ink else ink.copy(alpha = 0.35f))
    }
}

@Composable
private fun GlassDockButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    Column(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape)
                .background(ink.copy(alpha = 0.07f))
                .uiSurfacePanel(CircleShape, opacity = 0.9f),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun appLabel(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

/** Apps: open one on the virtual screen, or bring one that runs on the user's screen over. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppsSheet(
    context: Context,
    onYourScreen: List<VScreen.Task>,
    onDismiss: () -> Unit,
    onOpen: (String, Intent) -> Unit,
    onBringHere: (VScreen.Task) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val apps by produceState(initialValue = emptyList<Pair<String, String>>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.loadLabel(pm).toString() to it.activityInfo.packageName }
                .filter { !VScreen.isOwnPackage(it.second) }
                .distinctBy { it.second }
                .sortedBy { it.first.lowercase() }
        }
    }
    val home = remember {
        @Suppress("DEPRECATION")
        context.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName
    }
    val movable = onYourScreen.filter { it.pkg.isNotEmpty() && !VScreen.isOwnPackage(it.pkg) && it.pkg != home && it.pkg != "com.android.systemui" }
        .distinctBy { it.pkg }
    val shown = apps.filter { query.isBlank() || it.first.contains(query, true) || it.second.contains(query, true) }

    AppModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = AppColors.card.copy(alpha = 0.96f)
    ) {
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (movable.isNotEmpty() && query.isBlank()) {
                item { Text(L.vscreen.screen.runningOnYourScreen, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 8.dp)) }
                items(movable, key = { "t${it.taskId}" }) { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(appLabel(context, t.pkg), fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { onBringHere(t) }) { Text(L.vscreen.screen.bringHere) }
                    }
                }
                item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
            }
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text(L.vscreen.screen.searchApps) },
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                )
            }
            items(shown, key = { "a${it.second}" }) { (label, pkg) ->
                Text(label, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable {
                        context.packageManager.getLaunchIntentForPackage(pkg)?.let { onOpen(pkg, it) }
                    }.padding(vertical = 12.dp))
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
