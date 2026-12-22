package ai.antigem.ui.settings

import ai.antigem.ui.settings.components.settingsScroll
import ai.antigem.ui.settings.search.searchTarget
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import ai.antigem.data.context.GlobalContext
import ai.antigem.ui.components.bouncyVerticalScroll
import ai.antigem.ui.components.mergedIntoRow
import ai.antigem.ui.components.toggleRowSemantics
import ai.antigem.i18n.L
import ai.antigem.ui.settings.search.searchableSetting
import androidx.compose.ui.semantics.contentDescription

/**
 * Settings → Agents → Global context: the app's built-in context (read-only, can be turned off) and the user's own
 * entries, each sent in the first message of a chat or with every message, and to Jarvis only when allowed.
 */
@Composable
fun GlobalContextScreen() {
    val builtInOn by GlobalContext.builtInEnabled.collectAsState()
    val entries by GlobalContext.entries.collectAsState()
    var showBuiltIn by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<GlobalContext.Entry?>(null) }
    val place = GlobalContext.runPlace
    val builtIn = remember(place) { GlobalContext.builtInText() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(16.dp)) {
        ai.antigem.ui.settings.agents.AgentCard {
            var expanded by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
            Text(L.settings.globalContext.addedHiddenInFrontOfYour, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.searchableSetting(
                SettingsSection.GLOBAL_CONTEXT, L.settings.alpha.preview, keywords = "prompt first every message"
            )) { Text(L.settings.alpha.preview) }
            if (expanded) {
                if (ai.antigem.data.context.PromptVariables.config.collectAsState().value.enabled) {
                    Text(L.settings.contextVariables.previewHint, style = MaterialTheme.typography.bodySmall, color = muted)
                }
                val first = remember(entries, builtInOn, place) { GlobalContext.firstMessageBody() }
                val every = remember(entries) { GlobalContext.everyMessageBody() }
                if (first == null && every == null) Text(L.settings.agents.empty)
                listOf(L.settings.agents.first to first, L.settings.agents.every to every).forEach { (scope, body) ->
                    if (body != null) {
                        Text(scope, style = MaterialTheme.typography.titleSmall)
                        SelectionContainer { Text(body, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ContextVariablesCard()
        Spacer(Modifier.height(12.dp))

        // ----- built-in -----
        Surface(shape = RoundedCornerShape(16.dp), color = ai.antigem.ui.settings.components.settingsCardColor(), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(Modifier.searchableSetting(
                    SettingsSection.GLOBAL_CONTEXT, L.settings.globalContext.builtInContext, hint = L.settings.globalContext.byAntigemReadOnlyFirstMessage, keywords = "system prompt environment"
                ).toggleRowSemantics(builtInOn, { GlobalContext.setBuiltInEnabled(it) }), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(L.settings.globalContext.builtInContext, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Lock, null, tint = muted, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(L.settings.globalContext.byAntigemReadOnlyFirstMessage, fontSize = 12.sp, color = muted)
                        }
                    }
                    Switch(checked = builtInOn, onCheckedChange = { GlobalContext.setBuiltInEnabled(it) }, modifier = Modifier.mergedIntoRow())
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    L.settings.globalContext.tellsTheAgentWhereItRuns(when (place) {
                        GlobalContext.RunPlace.ANTIGEM -> L.settings.globalContext.antigemsBuiltInEnvironmentOnThis
                        GlobalContext.RunPlace.CHROOT -> L.settings.globalContext.theUbuntuChrootOnThisPhone
                        GlobalContext.RunPlace.SERVER -> L.settings.globalContext.yourServer
                        GlobalContext.RunPlace.PC -> L.settings.globalContext.yourComputerThroughConnectToPc
                    }),
                    fontSize = 13.sp, lineHeight = 18.sp
                )
                Spacer(Modifier.height(4.dp))
                Text(L.settings.globalContext.theWhereYouRunPartFollows, fontSize = 11.5.sp, color = muted)
                TextButton(modifier = Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.globalContext.showExactlyWhatIsSent),
                    onClick = { showBuiltIn = !showBuiltIn }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(if (showBuiltIn) L.settings.globalContext.hideTheText else L.settings.globalContext.showExactlyWhatIsSent)
                }
                if (showBuiltIn) {
                    SelectionContainer {
                        Text(
                            builtIn,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .padding(10.dp)
                        )
                    }
                }
            }
        }

        // ----- the user's own -----
        Spacer(Modifier.height(12.dp))
        ai.antigem.ui.settings.agents.AgentCard {
            Row(Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.globalContext.yourContext, hint = L.settings.globalContext.yourOwnInstructionsForEveryChat, keywords = "instructions prompt rules add"),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(L.settings.globalContext.yourContext, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(L.settings.globalContext.yourOwnInstructionsForEveryChat, fontSize = 12.sp, color = muted)
                }
                FilledTonalButton(
                    modifier = Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.common.add, keywords = "instructions")
                        .searchTarget(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.insert)
                        .searchTarget(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.previewDraft),
                    onClick = { editing = GlobalContext.Entry(title = "", text = "") }
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(L.common.add)
                }
            }
            Spacer(Modifier.height(10.dp))
            if (entries.isEmpty()) {
                Text(
                    L.settings.globalContext.nothingYetExamplesReplyInHindi,
                    fontSize = 12.5.sp, color = muted, modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        entries.forEach { e ->
            EntryCard(e, onToggle = { GlobalContext.upsert(e.copy(enabled = it)) }, onClick = { editing = e })
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(24.dp))
    }

    editing?.let { e ->
        EntryEditor(
            entry = e,
            isNew = entries.none { it.id == e.id },
            onSave = { GlobalContext.upsert(it); editing = null },
            onDelete = { GlobalContext.delete(e.id); editing = null },
            onDismiss = { editing = null }
        )
    }
}

@Composable
private fun EntryCard(e: GlobalContext.Entry, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = ai.antigem.ui.settings.components.settingsCardColor(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.title.ifBlank { L.common.untitled }, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    e.text.trim(), fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip(if (e.everyMessage) L.settings.globalContext.everyMessage else L.settings.globalContext.firstMessage, highlight = e.everyMessage)
                    if (e.forJarvis) Chip(L.settings.globalContext.jarvisToo, highlight = false)
                }
            }
            // the card itself opens the entry: TalkBack names the switch after it
            Switch(checked = e.enabled, onCheckedChange = onToggle, modifier = Modifier.semantics { contentDescription = e.title.ifBlank { L.common.untitled } })
        }
    }
}

@Composable
private fun Chip(label: String, highlight: Boolean) {
    val c = if (highlight) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    Text(
        label, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = c,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = 0.13f)).padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun EntryEditor(
    entry: GlobalContext.Entry,
    isNew: Boolean,
    onSave: (GlobalContext.Entry) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(TextFieldValue(entry.title, TextRange(entry.title.length))) }
    var text by remember { mutableStateOf(TextFieldValue(entry.text, TextRange(entry.text.length))) }
    val titleFocus = remember { FocusRequester() }
    val textFocus = remember { FocusRequester() }
    var editingTitle by remember { mutableStateOf(false) }
    var everyMessage by remember { mutableStateOf(entry.everyMessage) }
    var forJarvis by remember { mutableStateOf(entry.forJarvis) }
    var confirmDelete by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val closeEditor = ai.antigem.ui.settings.agents.rememberEditorClose(
        title.text != entry.title || text.text != entry.text || everyMessage != entry.everyMessage || forJarvis != entry.forJarvis,
        false, onDismiss
    )
    AlertDialog(
        onDismissRequest = closeEditor,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 560.dp),
        title = { Text(if (isNew) L.settings.globalContext.newContext else L.settings.globalContext.editContext, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = title, onValueChange = { title = it }, singleLine = true,
                    label = { Text(L.settings.globalContext.title) }, placeholder = { Text(L.settings.globalContext.eGLanguage) },
                    modifier = Modifier.fillMaxWidth().focusRequester(titleFocus)
                        .onFocusChanged { if (it.isFocused) editingTitle = true }
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    label = { Text(L.settings.globalContext.whatTheAgentShouldKnowOr) },
                    minLines = 5, maxLines = 12,
                    modifier = Modifier.fillMaxWidth().focusRequester(textFocus)
                        .onFocusChanged { if (it.isFocused) editingTitle = false }
                )
                ContextVariableTools(
                    entry = entry.copy(title = title.text, text = text.text, forJarvis = forJarvis),
                    field = if (editingTitle) title else text,
                    onInsert = { updated ->
                        if (editingTitle) {
                            title = updated
                            titleFocus.requestFocus()
                        } else {
                            text = updated
                            textFocus.requestFocus()
                        }
                    }
                )
                Spacer(Modifier.height(14.dp))
                Text(L.settings.globalContext.whenToSend, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                WhenOption(L.settings.globalContext.firstMessageOfEachChat, L.settings.globalContext.enoughForMostThingsSentAgain, !everyMessage) { everyMessage = false }
                WhenOption(L.settings.globalContext.everyMessage, L.settings.globalContext.forRulesTheAgentMustNever, everyMessage) { everyMessage = true }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { forJarvis = !forJarvis }.semantics { role = Role.Switch; toggleableState = ToggleableState(forJarvis) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(L.settings.globalContext.alsoForJarvis, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(
                            L.settings.globalContext.jarvisHasStrictRulesOfIts,
                            fontSize = 11.5.sp, lineHeight = 15.sp, color = muted
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = forJarvis, onCheckedChange = { forJarvis = it }, modifier = Modifier.mergedIntoRow())
                }
            }
        },
        confirmButton = {
            Button(
                enabled = text.text.isNotBlank(),
                onClick = { onSave(entry.copy(title = title.text.trim(), text = text.text.trim(), everyMessage = everyMessage, forJarvis = forJarvis)) }
            ) { Text(L.common.save) }
        },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = { confirmDelete = true }) { Text(L.common.delete, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = closeEditor) { Text(L.common.cancel) }
            }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(L.settings.language.deleteTitle(entry.title.ifBlank { L.common.untitled })) },
            text = { Text(L.settings.globalContext.newMessagesWillNoLongerCarry) },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text(L.common.delete, color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(L.common.cancel) } }
        )
    }
}

@Composable
private fun WhenOption(title: String, subtitle: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = onSelect, modifier = Modifier.mergedIntoRow())
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp)
            Text(subtitle, fontSize = 11.5.sp, lineHeight = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
