package ai.antigem.ui.ide

import ai.antigem.ui.components.pageImePadding
import ai.antigem.data.daemon.FileReadOutcome
import ai.antigem.data.daemon.IdeApiClient
import ai.antigem.data.daemon.IdeDaemonManager
import ai.antigem.data.daemon.ProjectFilePreview
import ai.antigem.data.daemon.ProjectSearchApi
import ai.antigem.data.daemon.ProjectSearchHit
import ai.antigem.data.daemon.ProjectSearchQuery
import ai.antigem.data.daemon.ProjectSearchResults
import ai.antigem.data.files.IdeFileLauncher
import ai.antigem.data.remote.HostFileUri
import ai.antigem.i18n.L
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ProjectSearchPanel(
    root: String?,
    enabled: Boolean,
    openingPath: String?,
    onOpenHit: (ProjectSearchHit) -> Unit,
    modifier: Modifier = Modifier
) {
    val labels = L.ide.projectSearch
    if (root == null) {
        Box(modifier.fillMaxWidth().padding(16.dp)) {
            Text(labels.selectProject, style = MaterialTheme.typography.bodySmall)
        }
        return
    }

    val bridgeUrl = IdeApiClient.baseUrl
    val api = remember(root, bridgeUrl) { ProjectSearchApi(bridgeUrl, root) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    var text by rememberSaveable { mutableStateOf("") }
    var include by rememberSaveable { mutableStateOf("") }
    var exclude by rememberSaveable { mutableStateOf("") }
    var replacement by rememberSaveable { mutableStateOf("") }
    var caseSensitive by rememberSaveable { mutableStateOf(false) }
    var regex by rememberSaveable { mutableStateOf(false) }
    var wholeWord by rememberSaveable { mutableStateOf(false) }
    var showFilters by rememberSaveable { mutableStateOf(false) }
    var showReplace by rememberSaveable { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var completed by remember(api) { mutableStateOf<SearchCompletion?>(null) }
    var previewJob by remember(api) { mutableStateOf<Job?>(null) }
    var review by remember(api) { mutableStateOf<ReplacementReview?>(null) }
    val query = ProjectSearchQuery(text, include, exclude, caseSensitive, regex, wholeWord)
    val collapsed = remember(query, api) { mutableStateMapOf<String, Boolean>() }
    var stopped by remember(query, api) { mutableStateOf(false) }
    val revision = refresh
    val matching = completed?.takeIf { it.query == query }
    val finding = enabled && text.isNotEmpty() && !stopped && matching?.revision != revision

    fun searchAgain() {
        stopped = false
        refresh++
    }

    LaunchedEffect(enabled, query, revision, api, stopped) {
        if (finding) {
            delay(250)
            completed = SearchCompletion(query, revision, api.search(query))
        }
    }
    DisposableEffect(api) {
        onDispose { previewJob?.cancel() }
    }

    val result = matching?.outcome
    val hits = result?.getOrNull()
    val groups = hits?.files.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxWidth().pageImePadding(),
        contentPadding = PaddingValues(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        item("search-controls") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ProjectSearchField(
                        value = text,
                        onChange = { text = it },
                        label = labels.field,
                        leading = { Icon(Icons.Outlined.Search, null, Modifier.size(20.dp)) },
                        trailing = if (text.isEmpty()) null else ({
                            IconButton(onClick = { text = "" }) {
                                Icon(Icons.Outlined.Close, labels.clear, Modifier.size(18.dp))
                            }
                        }),
                        onSubmit = {
                            keyboard?.hide()
                            searchAgain()
                        }
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val filtersActive = include.isNotBlank() || exclude.isNotBlank()
                        FilterChip(
                            selected = showFilters || filtersActive,
                            onClick = { showFilters = !showFilters },
                            label = { Text(labels.filters) },
                            leadingIcon = { Icon(Icons.Outlined.FilterList, null, Modifier.size(16.dp)) }
                        )
                        FilterChip(
                            selected = showReplace,
                            onClick = { showReplace = !showReplace },
                            label = { Text(labels.replace) },
                            leadingIcon = { Icon(Icons.Outlined.FindReplace, null, Modifier.size(16.dp)) }
                        )
                    }
                    if (showFilters) {
                        ProjectSearchField(include, { include = it }, labels.include, onSubmit = { keyboard?.hide() })
                        ProjectSearchField(exclude, { exclude = it }, labels.exclude, onSubmit = { keyboard?.hide() })
                        Text(
                            labels.filterHint, Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SearchMode("Aa", labels.matchCase, caseSensitive) { caseSensitive = !caseSensitive }
                        SearchMode(".*", labels.regex, regex) { regex = !regex }
                        SearchMode(labels.word, labels.wholeWord, wholeWord) { wholeWord = !wholeWord }
                    }
                    if (showReplace) {
                        ProjectSearchField(
                            replacement, { replacement = it },
                            if (regex) labels.literalReplacement else labels.replacement,
                            onSubmit = { keyboard?.hide() }
                        )
                        OutlinedButton(
                            onClick = {
                                keyboard?.hide()
                                val input = replacement
                                review = ReplacementReview(input)
                                previewJob = scope.launch {
                                    val response = api.preview(query, input)
                                    review = ReplacementReview(
                                        input,
                                        files = response.getOrNull()?.filter { it.hash.isNotEmpty() || it.issue.isNotEmpty() },
                                        error = response.exceptionOrNull()?.let { it.localizedMessage ?: labels.searchFailed }
                                    )
                                }
                            },
                            enabled = !finding && hits != null && !hits.truncated && hits.lineCount > 0,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(labels.preview) }
                    }
                }
            }
        }
        item("search-status") {
            if (finding) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LinearProgressIndicator(Modifier.weight(1f))
                    TextButton(onClick = { stopped = true }) { Text(labels.stop) }
                }
            } else if (stopped) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(labels.stopped, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    TextButton(onClick = ::searchAgain) { Text(labels.refresh) }
                }
            } else if (hits != null && hits.lineCount > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (hits.truncated) labels.limited else labels.resultCount(hits.lineCount, groups.size),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = ::searchAgain, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Refresh, labels.refresh, Modifier.size(18.dp))
                    }
                }
            } else if (text.isEmpty() || result != null) {
                val error = result?.exceptionOrNull()
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(
                        when {
                            text.isEmpty() -> labels.hint
                            error != null -> error.localizedMessage ?: labels.searchFailed
                            else -> labels.noMatches
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (error != null) TextButton(onClick = ::searchAgain) { Text(labels.refresh) }
                }
            }
        }
        for ((file, matches) in groups) {
            val expanded = collapsed[file] != true
            item("file:$file") {
                SearchFileHeader(file, matches.size, expanded) { collapsed[file] = expanded }
            }
            if (expanded) {
                items(matches, key = { "line:${it.file}:${it.line}" }) { hit ->
                    SearchMatchRow(hit, openingPath == hit.path) {
                        keyboard?.hide()
                        onOpenHit(hit)
                    }
                }
            }
        }
    }

    review?.let { current ->
        key(current.files) {
            ProjectReplacementDialog(
                review = current,
                onDismiss = {
                    previewJob?.cancel()
                    review = null
                },
                onApply = { selected, unavailable ->
                    review = current.copy(applying = true)
                    previewJob = scope.launch {
                        val report = applyProjectReplacements(api, bridgeUrl, selected, current.replacement)
                        review = current.copy(report = report.copy(skipped = unavailable + report.skipped))
                        searchAgain()
                    }
                }
            )
        }
    }
}

@Composable
private fun ProjectSearchField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onSubmit: () -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        leadingIcon = leading,
        trailingIcon = trailing,
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = surface,
            unfocusedContainerColor = surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SearchMode(glyph: String, label: String, checked: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = checked,
        onClick = onClick,
        label = { Text(glyph, fontFamily = FontFamily.Monospace) },
        modifier = Modifier.semantics { contentDescription = label }
    )
}

@Composable
private fun SearchFileHeader(file: String, count: Int, expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val directory = file.substringBeforeLast('/', "")
    Surface(shape = RoundedCornerShape(11.dp), color = colors.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 9.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, Modifier.size(17.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    file.substringAfterLast('/'), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (directory.isNotEmpty()) Text(
                    directory, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun SearchMatchRow(hit: ProjectSearchHit, opening: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val snippet = remember(hit, colors) {
        buildAnnotatedString {
            append(hit.text)
            val start = hit.highlightStart.coerceIn(0, length)
            val end = hit.highlightEnd.coerceIn(start, length)
            addStyle(
                SpanStyle(background = colors.primaryContainer, color = colors.onPrimaryContainer, fontWeight = FontWeight.SemiBold),
                start, end
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp)
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (opening) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 1.5.dp)
        else Text(
            hit.line.toString(), Modifier.widthIn(min = 25.dp),
            style = MaterialTheme.typography.labelSmall, color = colors.primary
        )
        Text(
            snippet, Modifier.weight(1f), fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

private data class SearchCompletion(
    val query: ProjectSearchQuery,
    val revision: Int,
    val outcome: Result<ProjectSearchResults>
)

private data class ReplacementReview(
    val replacement: String,
    val files: List<ProjectFilePreview>? = null,
    val error: String? = null,
    val applying: Boolean = false,
    val report: ReplacementReport? = null
)

private data class ReplacementReport(val applied: Int, val skipped: List<Pair<String, String>>)

@Composable
private fun ProjectReplacementDialog(
    review: ReplacementReview,
    onDismiss: () -> Unit,
    onApply: (List<ProjectFilePreview>, List<Pair<String, String>>) -> Unit
) {
    val labels = L.ide.projectSearch
    val tabs by IdeDaemonManager.openTabs.collectAsState()
    val dirty = remember(tabs) { tabs.filter { it.isModified }.map { HostFileUri.folderKey(it.path) }.toSet() }
    val files = review.files.orEmpty()
    val unavailable = buildMap {
        for (file in files) {
            val issue = if (HostFileUri.folderKey(file.path) in dirty) labels.unsaved else file.issue
            if (issue.isNotEmpty()) put(file.file, issue)
        }
    }
    val candidates = files.filter { it.hash.isNotEmpty() && it.file !in unavailable }
    val selected = remember(files) { mutableStateMapOf<String, Boolean>() }
    val expansion = remember(files) { mutableStateMapOf<String, Boolean>() }
    val changes = candidates.filter { selected[it.file] != false }
    val report = review.report
    val loading = review.files == null && review.error == null

    Dialog(
        onDismissRequest = { if (!review.applying) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            Modifier.padding(16.dp).widthIn(max = 660.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Column(Modifier.fillMaxHeight(.86f).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (report != null) labels.resultTitle else labels.preview,
                    Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall
                )
                when {
                    review.applying || loading -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(if (review.applying) labels.applying else labels.preparing, style = MaterialTheme.typography.bodyMedium)
                    }
                    report != null -> Text(labels.applied(report.applied, report.skipped.size), style = MaterialTheme.typography.bodyMedium)
                    review.error != null -> Text(review.error, color = MaterialTheme.colorScheme.error)
                    files.isEmpty() -> Text(labels.noChanges, style = MaterialTheme.typography.bodyMedium)
                    else -> Text(labels.selected(changes.size, candidates.size), style = MaterialTheme.typography.bodyMedium)
                }
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (report != null) {
                        items(report.skipped, key = { it.first }) { (file, reason) ->
                            Column(Modifier.fillMaxWidth().padding(8.dp)) {
                                Text(file, style = MaterialTheme.typography.titleSmall)
                                Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else if (!review.applying) {
                        for (file in files) {
                            val expandable = file.lines.isNotEmpty()
                            val expanded = expandable && (expansion[file.file] ?: (file == files.firstOrNull()))
                            item("file:${file.file}") {
                                val issue = unavailable[file.file].orEmpty()
                                val selectable = file.hash.isNotEmpty() && issue.isEmpty()
                                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = selectable && selected[file.file] != false,
                                            enabled = selectable,
                                            onCheckedChange = { selected[file.file] = it },
                                            modifier = Modifier.semantics { contentDescription = file.file }
                                        )
                                        Column(
                                            Modifier.weight(1f).clickable(enabled = expandable) {
                                                expansion[file.file] = !expanded
                                            }.padding(vertical = 10.dp)
                                        ) {
                                            Text(file.file, style = MaterialTheme.typography.titleSmall)
                                            if (issue.isNotEmpty()) Text(
                                                issue, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        if (expandable) {
                                            IconButton(onClick = { expansion[file.file] = !expanded }) {
                                                Icon(
                                                    if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                                    if (expanded) labels.collapseChanges else labels.showChanges
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (expanded) {
                                items(file.lines, key = { "preview:${file.file}:${it.line}" }) { line ->
                                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                                        Column(Modifier.fillMaxWidth()) {
                                            Text(labels.line(line.line), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelSmall)
                                            PreviewText("−", labels.before, line.before, MaterialTheme.colorScheme.errorContainer,
                                                MaterialTheme.colorScheme.onErrorContainer)
                                            PreviewText("+", labels.after, line.after, MaterialTheme.colorScheme.primaryContainer,
                                                MaterialTheme.colorScheme.onPrimaryContainer)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss, enabled = !review.applying) {
                        Text(if (report != null) L.common.close else L.common.cancel)
                    }
                    if (report == null && files.isNotEmpty()) {
                        Button(
                            onClick = { onApply(changes, unavailable.toList()) },
                            enabled = changes.isNotEmpty() && !review.applying
                        ) {
                            Text(labels.apply)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewText(mark: String, label: String, text: String, background: Color, foreground: Color) {
    Row(
        Modifier.fillMaxWidth().background(background).padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(mark, color = foreground, style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.semantics { contentDescription = label })
        Text(
            text, Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            color = foreground, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
            maxLines = 1, softWrap = false
        )
    }
}

private suspend fun applyProjectReplacements(
    api: ProjectSearchApi,
    bridgeUrl: String,
    files: List<ProjectFilePreview>,
    replacement: String
): ReplacementReport {
    var applied = 0
    val skipped = mutableListOf<Pair<String, String>>()
    for (file in files) {
        val key = HostFileUri.folderKey(file.path)
        val open = IdeDaemonManager.openTabs.value.filter { HostFileUri.folderKey(it.path) == key }
        if (open.any { it.isModified }) {
            skipped.add(file.file to L.ide.projectSearch.unsaved)
            continue
        }
        val outcome = api.replace(file, replacement)
        if (outcome.isFailure) {
            skipped.add(file.file to (outcome.exceptionOrNull()?.localizedMessage ?: L.ide.projectSearch.replaceFailed))
            continue
        }
        applied++
        if (open.isNotEmpty() && IdeApiClient.baseUrl == bridgeUrl) {
            val disk = IdeApiClient.readFileLimited(file.path, IdeFileLauncher.MAX_TEXT_BYTES) as? FileReadOutcome.Ok
            if (disk != null && IdeApiClient.baseUrl == bridgeUrl) {
                for (tab in open) IdeDaemonManager.updateTabFromDisk(tab.path, disk.result.content)
            }
        }
    }
    return ReplacementReport(applied, skipped)
}
