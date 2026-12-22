package ai.antigem.ui.settings

import ai.antigem.data.context.GlobalContext
import ai.antigem.data.context.PromptVariables
import ai.antigem.i18n.L
import ai.antigem.ui.settings.components.SettingsGroupLabel
import ai.antigem.ui.settings.components.SettingsRule
import ai.antigem.ui.settings.components.SettingsSwitch
import ai.antigem.ui.settings.components.settingsFocusRing
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.settings.search.searchableSetting
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val unfinishedToken = Regex("""\{\{([a-z][a-z0-9_]{0,31})?\z""")

private val tokenEnd = Regex("""^[a-z0-9_]{0,32}\}\}""")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContextVariableTools(
    entry: GlobalContext.Entry,
    field: TextFieldValue,
    onInsert: (TextFieldValue) -> Unit
) {
    val config by PromptVariables.config.collectAsState()
    var picking by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    val labels = L.settings.contextVariables
    val start = field.selection.min
    val end = field.selection.max
    val prefix = remember(field.text, start, end) {
        if (start == end) unfinishedToken.find(field.text.substring(maxOf(0, start - 34), start))?.value
        else null
    }

    fun insert(name: String) {
        val token = "{{$name}}"
        val from = start - (prefix?.length ?: 0)
        // Completing from inside an existing placeholder also replaces its remaining name and braces.
        val suffix = if (prefix == null) null else tokenEnd.find(field.text.substring(end, minOf(end + 34, field.text.length)))
        val to = end + (suffix?.value?.length ?: 0)
        picking = false
        creating = false
        onInsert(TextFieldValue(field.text.replaceRange(from, to, token), TextRange(from + token.length)))
    }

    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(
            onClick = { picking = true },
            modifier = Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.insert,
                hint = L.settings.contextVariables.insertHint)
        ) { Text(labels.insert) }
        TextButton(
            onClick = { previewing = true }, enabled = entry.text.isNotBlank() || entry.title.isNotBlank(),
            modifier = Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.previewDraft,
                hint = L.settings.contextVariables.insertHint)
        ) { Text(labels.previewDraft) }
    }
    if (prefix != null) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (PromptVariables.builtInNames + config.variables.keys)
                .filter { it.startsWith(prefix.drop(2)) }.take(3).forEach { name ->
                    TextButton(onClick = { insert(name) }) {
                        Text("{{$name}}", fontFamily = FontFamily.Monospace)
                    }
                }
        }
    }
    if (entry.text.isEmpty() && entry.title.isEmpty()) {
        Text(labels.typeHint, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else if ("{{" in entry.title || "{{" in entry.text) {
        VariableFillSwitch(config.enabled)
    }

    if (creating) {
        VariableEditor(
            initial = PromptVariables.Variable("", ""), config = config, onDelete = null,
            onSave = {
                PromptVariables.save(null, it)
                insert(it.name)
            },
            onDismiss = { creating = false },
            insertAfterSave = true
        )
    } else if (picking) {
        VariablePicker(config, ::insert, onCreate = { creating = true }, onDismiss = { picking = false })
    }
    if (previewing) DraftPreview(entry, config) { previewing = false }
}

@Composable
private fun VariableFillSwitch(enabled: Boolean) {
    SearchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.enable,
        hint = L.settings.contextVariables.enableHint, keywords = "injection substitution templates") {
        SettingsSwitch(L.settings.contextVariables.enable, enabled, PromptVariables::setEnabled,
            compact = true, hint = L.settings.contextVariables.globalHint)
    }
}

@Composable
private fun VariablePicker(
    config: PromptVariables.Config,
    onInsert: (String) -> Unit,
    onCreate: () -> Unit,
    onDismiss: () -> Unit
) {
    val examples = remember { PromptVariables.builtInExamples() }
    val labels = L.settings.contextVariables
    val canAdd = config.variables.size < PromptVariables.MAX_VARIABLES
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.insert) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                VariableFillSwitch(config.enabled)
                if (!canAdd) Text(labels.limitReached, style = MaterialTheme.typography.bodySmall)
                if (config.variables.isNotEmpty()) {
                    SearchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.custom) {
                        SettingsGroupLabel(labels.custom)
                    }
                    for (variable in config.variables.values) {
                        val detail = if (variable.script) labels.script + " · " + variable.value else variable.value
                        VariableChoice(variable.name, detail, onInsert)
                    }
                }
                SearchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.builtIn,
                    hint = L.settings.contextVariables.builtInHint, keywords = "sent_date sent_time timezone lang") {
                    SettingsGroupLabel(labels.builtIn)
                }
                for ((name, example) in examples) VariableChoice(name, example, onInsert)
                Text(labels.builtInHint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = onCreate, enabled = canAdd,
                modifier = Modifier.searchableSetting(SettingsSection.GLOBAL_CONTEXT, L.settings.contextVariables.add,
                    keywords = "custom text bash script")) { Text(labels.add) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.common.cancel) } }
    )
}

@Composable
private fun VariableChoice(name: String, example: String, onInsert: (String) -> Unit) {
    SettingsRule()
    Column(
        Modifier.fillMaxWidth().settingsFocusRing().clickable(role = Role.Button) { onInsert(name) }
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text("{{$name}}", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
        Text(example.trim(), style = MaterialTheme.typography.bodySmall, maxLines = 2,
            overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DraftPreview(entry: GlobalContext.Entry, config: PromptVariables.Config, onDismiss: () -> Unit) {
    val labels = L.settings.contextVariables
    val scripts = remember(entry, config) {
        config.variables.values.filter { variable ->
            val token = "{{${variable.name}}}"
            config.enabled && variable.script && (token in entry.title || token in entry.text)
        }
    }
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var outputs by remember(config) { mutableStateOf(emptyMap<String, String>()) }
    val preview by produceState<PromptVariables.Expansion?>(null, entry, config, outputs) {
        value = GlobalContext.previewEntry(entry, config, outputs)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(labels.previewDraft) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (config.enabled) labels.draftHint else labels.disabledHint,
                    style = MaterialTheme.typography.bodySmall)
                if (entry.forJarvis) Text(labels.jarvisHint, style = MaterialTheme.typography.bodySmall)
                if (scripts.isNotEmpty()) Text(labels.scriptHint, style = MaterialTheme.typography.bodySmall)
                for (script in scripts) {
                    Text("{{${script.name}}} · ${script.value}", fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall)
                    TextButton(enabled = running == null, onClick = {
                        running = script.name
                        failed = null
                        scope.launch {
                            val result = PromptVariables.previewScript(script.value)
                            if (result == null) {
                                failed = script.name
                                outputs = outputs - script.name
                            } else outputs = outputs + (script.name to result)
                            running = null
                        }
                    }) {
                        if (running == script.name) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(labels.runPreview)
                    }
                    if (failed == script.name) Text(labels.previewFailed, color = MaterialTheme.colorScheme.error)
                }
                preview?.let { result ->
                    if (result.incomplete) Text(L.chat.screen.contextVariablesIncomplete,
                        color = MaterialTheme.colorScheme.error)
                    SelectionContainer { Text(result.values.single(), fontFamily = FontFamily.Monospace) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(L.common.close) } }
    )
}
