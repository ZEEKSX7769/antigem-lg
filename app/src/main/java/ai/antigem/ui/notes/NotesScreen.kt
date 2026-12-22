package ai.antigem.ui.notes

import ai.antigem.ui.components.pageImePadding
import ai.antigem.ui.components.LocalBottomSpace
import ai.antigem.theme.ChatType
import ai.antigem.theme.ModernUi
import ai.antigem.ui.components.LocalChatPage
import ai.antigem.ui.components.ToolAction
import ai.antigem.ui.components.ToolAddButton
import ai.antigem.ui.components.ToolFilter
import ai.antigem.ui.components.ToolHeader
import ai.antigem.ui.components.ToolMore
import ai.antigem.ui.components.ToolScaffold
import ai.antigem.ui.components.ChatMenuRow
import ai.antigem.ui.components.ChatMenuDivider
import ai.antigem.ui.components.bouncyVerticalScroll
import ai.antigem.ui.components.capturePage
import ai.antigem.ui.components.rememberBouncyLazyScroll
import ai.antigem.ui.components.rememberFilePickerLauncher
import ai.antigem.ui.components.rememberPane
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ai.antigem.data.notes.Note
import ai.antigem.data.notes.NoteKind
import ai.antigem.data.notes.NotesRepository
import ai.antigem.data.notes.TodoItem
import ai.antigem.theme.ClaudeTerracotta
import ai.antigem.theme.chatPartBackground
import ai.antigem.theme.pageWallpaper
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ai.antigem.i18n.L
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NotesFilter(private val labelText: () -> String) { ALL({ L.notes.screen.all }), NOTES({ L.common.notes }), TODOS({ L.notes.screen.toDos }) ;
    val label: String get() = labelText()
}

/**
 * Notes and to-do lists. Edits go straight to NotesRepository, so changes made by agents through notes_mcp show up here at once
 * (and the other way round). The open note stays open while the user is on another screen.
 */
@Composable
fun NotesScreen(
    isVisible: Boolean,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { NotesRepository.init(context) }
    val notes by NotesRepository.notes.collectAsState()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(isVisible) { if (!isVisible) focusManager.clearFocus() }

    fun deleteWithUndo(note: Note) {
        NotesRepository.delete(note.id) ?: return
        if (note.isEmpty) return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val label = if (note.kind == NoteKind.TODO) L.notes.screen.toDoListDeleted else L.notes.screen.noteDeleted
            if (snackbar.showSnackbar(label, actionLabel = L.common.undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
                NotesRepository.restore(note)
            }
        }
    }

    fun say(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    // Export / import: a file the user keeps outside the app (the Linux environment backup doesn't hold the notes)
    val exportFile = rememberFilePickerLauncher(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri ?: return@rememberFilePickerLauncher
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@runCatching false
                    out.use { it.write(NotesRepository.exportJson().toByteArray()) }
                    true
                }.getOrDefault(false)
            }
            say(if (ok) L.notes.screen.notesExported else L.notes.screen.couldntSaveTheFile)
        }
    }
    val importFile = rememberFilePickerLauncher(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberFilePickerLauncher
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { readNotesFile(context, uri) }.mapCatching { NotesRepository.importJson(it).getOrThrow() }
            }
            say(result.fold(
                onSuccess = { r ->
                    if (r.added + r.updated == 0) L.notes.screen.nothingNewEveryNoteInThis
                    else L.notes.screen.importedAddedNewUpdatedUpdated(r.added, r.updated)
                },
                onFailure = { L.notes.screen.couldntReadThisFileAsAntigem }
            ))
        }
    }

    // A new note left untouched is dropped, and blank to-do rows are tidied away
    fun closeEditor() {
        focusManager.clearFocus()
        openId?.let { id ->
            val n = NotesRepository.get(id)
            when {
                n == null -> Unit
                n.isEmpty -> NotesRepository.delete(id)
                n.items.any { it.text.isBlank() } -> NotesRepository.update(id) { it.copy(items = it.items.filter { i -> i.text.isNotBlank() }) }
            }
        }
        openId = null
    }

    fun openNew(kind: NoteKind) {
        val note = NotesRepository.create(kind)
        if (kind == NoteKind.TODO) NotesRepository.update(note.id) { it.copy(items = listOf(TodoItem())) }
        openId = note.id
    }

    // The collected list can be a frame behind a note that was just created
    val openNote = openId?.let { id -> notes.firstOrNull { it.id == id } ?: NotesRepository.get(id) }
    LaunchedEffect(openId, openNote == null) {
        if (openId != null && openNote == null) openId = null // deleted elsewhere, e.g. notes_delete
    }

    BackHandler(enabled = isVisible && openId != null) { closeEditor() }

    ToolScaffold(
        modifier = modifier.fillMaxSize().pageWallpaper(),
        visible = isVisible,
        snackbarHost = { SnackbarHost(snackbar, Modifier.navigationBarsPadding().pageImePadding().padding(bottom = LocalBottomSpace.current)) }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (openNote != null) {
                NoteEditor(
                    note = openNote,
                    onBack = { closeEditor() },
                    onDelete = { openId = null; deleteWithUndo(openNote) }
                )
            } else {
                NotesList(
                    isVisible = isVisible,
                    notes = notes,
                    onClose = onClose,
                    onOpen = { openId = it.id },
                    onNew = { openNew(it) },
                    onExport = { exportFile.launch("antigem_notes_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json") },
                    onImport = { importFile.launch(arrayOf("*/*")) }
                )
            }
        }
    }
}

// ---------------- list ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotesList(
    isVisible: Boolean,
    notes: List<Note>,
    onClose: () -> Unit,
    onOpen: (Note) -> Unit,
    onNew: (NoteKind) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit
) {
    var filter by rememberSaveable { mutableStateOf(NotesFilter.ALL) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val searchFocus = remember { FocusRequester() }
    fun back() {
        if (!isVisible) return
        if (searching) {
            searching = false
            query = ""
        } else onClose()
    }
    BackHandler(enabled = isVisible && searching, onBack = ::back)

    val q = query.trim().lowercase()
    val shown = notes.asSequence()
        .filter {
            when (filter) {
                NotesFilter.ALL -> true
                NotesFilter.NOTES -> it.kind == NoteKind.NOTE
                NotesFilter.TODOS -> it.kind == NoteKind.TODO
            }
        }
        .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.text.lowercase().contains(q) || it.items.any { i -> i.text.lowercase().contains(q) } }
        .sortedByDescending { it.updatedAt }
        .toList()
    val pinned = shown.filter { it.pinned }
    val others = shown.filterNot { it.pinned }

    val surface = MaterialTheme.colorScheme.surface
    val page = if (isVisible && ModernUi.effects && ModernUi.effectsAvailable(LocalView.current)) {
        rememberPane(surface)
    } else null
    CompositionLocalProvider(LocalChatPage provides page) {
        Scaffold(
            containerColor = surface,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                ToolHeader(
                    title = L.common.notes,
                    onBack = ::back,
                    overContent = true,
                    search = if (!searching) null else ({
                        LaunchedEffect(isVisible) { if (isVisible) searchFocus.requestFocus() }
                        PlainField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = L.notes.screen.searchNotes,
                            textStyle = MaterialTheme.typography.bodyLarge,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(searchFocus)
                        )
                    }),
                    filters = {
                        NotesFilter.entries.forEach { f ->
                            val count = when (f) {
                                NotesFilter.ALL -> notes.size
                                NotesFilter.NOTES -> notes.count { it.kind == NoteKind.NOTE }
                                NotesFilter.TODOS -> notes.count { it.kind == NoteKind.TODO }
                            }
                            ToolFilter(
                                selected = filter == f,
                                onClick = { filter = f },
                                label = if (count > 0) "${f.label} $count" else f.label
                            )
                        }
                    }
                ) {
                    if (searching) {
                        if (query.isNotEmpty()) ToolAction({ query = "" }) {
                            Icon(Icons.Outlined.Close, L.notes.screen.clearSearch)
                        }
                    } else {
                        ToolAction({ searching = true }) { Icon(Icons.Outlined.Search, L.common.search) }
                        ToolMore { dismiss ->
                            ChatMenuRow(L.notes.screen.exportNotes, Icons.Outlined.FileUpload, enabled = notes.isNotEmpty()) { dismiss(); onExport() }
                            ChatMenuRow(L.notes.screen.importNotes, Icons.Outlined.FileDownload) { dismiss(); onImport() }
                        }
                    }
                }
            },
            floatingActionButton = {
                Box(Modifier.navigationBarsPadding()
                    .then(if (LocalBottomSpace.current > 0.dp) Modifier.pageImePadding() else Modifier)
                    .padding(bottom = LocalBottomSpace.current)) {
                    ToolAddButton(L.notes.screen.new) { dismiss ->
                        ChatMenuRow(L.notes.screen.note, Icons.Outlined.EditNote) {
                            dismiss()
                            onNew(NoteKind.NOTE)
                        }
                        ChatMenuRow(L.notes.screen.toDoList, Icons.Outlined.Checklist) {
                            dismiss()
                            onNew(NoteKind.TODO)
                        }
                    }
                }
            }
        ) { bars ->
            Box(Modifier.fillMaxSize().capturePage(page).navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 820.dp).fillMaxSize()) {
                    if (shown.isEmpty()) {
                        EmptyState(
                            Modifier.padding(top = bars.calculateTopPadding()),
                            if (q.isNotEmpty()) L.notes.screen.nothingMatchesQuery(query)
                            else when (filter) {
                                NotesFilter.TODOS -> L.notes.screen.noToDoListsYet
                                NotesFilter.NOTES -> L.notes.screen.noNotesYet
                                NotesFilter.ALL -> L.notes.screen.noNotesOrToDoLists
                            }
                        )
                    } else {
                        val listBounce = rememberBouncyLazyScroll(listState)
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize().then(listBounce.modifier),
                            userScrollEnabled = listBounce.userScrollEnabled,
                            overscrollEffect = listBounce.overscrollEffect,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp,
                                top = bars.calculateTopPadding() + 10.dp, bottom = 96.dp + LocalBottomSpace.current),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (pinned.isNotEmpty()) {
                                item(key = "h_pinned") { SectionHeader(L.notes.screen.pinned) }
                                items(pinned, key = { it.id }) { NoteCard(it, onClick = { onOpen(it) }) }
                                if (others.isNotEmpty()) item(key = "h_others") { SectionHeader(L.notes.screen.others) }
                            }
                            items(others, key = { it.id }) { NoteCard(it, onClick = { onOpen(it) }) }
                        }
                    }
                }
            }
        }
    }
}

/** The most an imported notes file may be: far more than real notes need, little enough not to run the phone out of memory. */
private const val MAX_IMPORT_BYTES = 20 * 1024 * 1024

private fun readNotesFile(context: Context, uri: Uri): String {
    val input = context.contentResolver.openInputStream(uri) ?: error("Can't open the file")
    return input.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            check(out.size() <= MAX_IMPORT_BYTES) { "Too big for a notes file" }
        }
        out.toString("UTF-8")
    }
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        label,
        style = ChatType.section,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() }
    )
}

@Composable
private fun EmptyState(modifier: Modifier, message: String) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.EditNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        Text(message, style = ChatType.title, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            L.notes.screen.tapToAddOneOrAsk,
            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun NoteCard(note: Note, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (note.kind == NoteKind.TODO) {
                    Icon(Icons.Outlined.Checklist, null, tint = muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    note.title.ifBlank { L.common.untitled },
                    style = ChatType.title,
                    color = if (note.title.isBlank()) muted else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (note.pinned) Icon(Icons.Outlined.PushPin, L.notes.screen.pinned, tint = ClaudeTerracotta, modifier = Modifier.size(16.dp))
            }
            if (note.kind == NoteKind.TODO) {
                note.items.filter { it.text.isNotBlank() }.take(4).forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (item.done) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            if (item.done) L.common.done else null,
                            tint = if (item.done) ClaudeTerracotta else muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            item.text,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = if (item.done) muted else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            textDecoration = if (item.done) TextDecoration.LineThrough else null
                        )
                    }
                }
                val hidden = note.items.count { it.text.isNotBlank() } - 4
                if (hidden > 0) Text("+$hidden more", fontSize = 12.sp, color = muted)
            } else if (note.text.isNotBlank()) {
                Text(note.text.trim(), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(relativeTime(note.updatedAt), style = ChatType.subtitle, color = muted, modifier = Modifier.weight(1f))
                if (note.kind == NoteKind.TODO && note.items.isNotEmpty()) {
                    Text(
                        "${note.doneCount}/${note.items.size}",
                        style = ChatType.section,
                        color = if (note.doneCount == note.items.size) MaterialTheme.colorScheme.primary else muted,
                        modifier = Modifier.semantics { contentDescription = L.notes.screen.donecountOfItemscountDone(note.doneCount, note.items.size) }
                    )
                }
            }
        }
    }
}

// ---------------- editor ----------------

@Composable
private fun NoteEditor(note: Note, onBack: () -> Unit, onDelete: () -> Unit) {
    val id = note.id
    var pendingFocusItemId by remember(id) { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    fun insertItem(at: Int) {
        val item = TodoItem()
        NotesRepository.update(id) { n -> n.copy(items = n.items.toMutableList().apply { add(at.coerceIn(0, size), item) }) }
        pendingFocusItemId = item.id
    }

    Column(Modifier.fillMaxSize()) {
        ToolHeader(
            title = if (note.kind == NoteKind.TODO) L.notes.screen.toDoList else L.notes.screen.note,
            onBack = onBack
        ) {
            ToolAction(onClick = { NotesRepository.update(id) { it.copy(pinned = !it.pinned) } }) {
                Icon(
                    Icons.Outlined.PushPin,
                    contentDescription = if (note.pinned) L.notes.screen.unpin else L.notes.screen.pin,
                    tint = if (note.pinned) ClaudeTerracotta else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
            ToolMore { dismiss ->
                if (note.kind == NoteKind.TODO) {
                    ChatMenuRow(L.notes.screen.checkAll, Icons.Outlined.DoneAll) { dismiss(); NotesRepository.update(id) { n -> n.copy(items = n.items.map { it.copy(done = true) }) } }
                    ChatMenuRow(L.notes.screen.uncheckAll, Icons.Outlined.CheckBoxOutlineBlank) { dismiss(); NotesRepository.update(id) { n -> n.copy(items = n.items.map { it.copy(done = false) }) } }
                    ChatMenuRow(L.notes.screen.clearCompleted, Icons.Outlined.ClearAll, enabled = note.doneCount > 0) { dismiss(); NotesRepository.update(id) { n -> n.copy(items = n.items.filterNot { it.done }) } }
                    ChatMenuDivider()
                }
                ChatMenuRow(if (note.kind == NoteKind.TODO) L.notes.screen.turnIntoNote else L.notes.screen.turnIntoToDoList, if (note.kind == NoteKind.TODO) Icons.Outlined.EditNote else Icons.Outlined.Checklist) {
                    dismiss()
                    NotesRepository.update(id) { n ->
                        if (n.kind == NoteKind.TODO) {
                            // Items become lines of text so nothing is lost
                            val lines = n.items.filter { it.text.isNotBlank() }.joinToString("\n") { (if (it.done) "[x] " else "[ ] ") + it.text }
                            n.copy(kind = NoteKind.NOTE, items = emptyList(), text = listOf(n.text.trimEnd(), lines).filter { it.isNotBlank() }.joinToString("\n"))
                        } else {
                            val lines = n.text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                            n.copy(kind = NoteKind.TODO, text = "", items = n.items + lines.map { l ->
                                val done = l.startsWith("[x]", ignoreCase = true)
                                TodoItem(text = l.removePrefix("[x]").removePrefix("[X]").removePrefix("[ ]").removePrefix("- ").trim(), done = done)
                            }.ifEmpty { listOf(TodoItem()) })
                        }
                    }
                }
                ChatMenuRow(L.common.delete, Icons.Outlined.Delete, danger = true) { dismiss(); onDelete() }
            }
        }

        Column(
            Modifier
                .align(Alignment.CenterHorizontally).widthIn(max = 820.dp).fillMaxSize()
                // outside the scroll: the scrolled area ends at the top of the keyboard, so text scrolled into view isn't behind it
                .pageImePadding().padding(bottom = LocalBottomSpace.current)
                .bouncyVerticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            SyncedField(
                key = id,
                remoteValue = note.title,
                currentRemote = { NotesRepository.get(id)?.title },
                onValueChange = { v -> NotesRepository.update(id) { it.copy(title = v) } },
                placeholder = L.notes.screen.title,
                textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                singleLine = true,
                imeAction = ImeAction.Next,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )

            if (note.kind == NoteKind.NOTE || note.text.isNotEmpty()) {
                SyncedField(
                    key = id,
                    remoteValue = note.text,
                    currentRemote = { NotesRepository.get(id)?.text },
                    onValueChange = { v -> NotesRepository.update(id) { it.copy(text = v) } },
                    placeholder = if (note.kind == NoteKind.TODO) L.common.details else L.notes.screen.note,
                    textStyle = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                )
            }

            if (note.kind == NoteKind.TODO) {
                Spacer(Modifier.height(4.dp))
                note.items.forEachIndexed { index, item ->
                    key(item.id) {
                        TodoRow(
                            noteId = id,
                            item = item,
                            requestFocus = pendingFocusItemId == item.id,
                            onFocused = { pendingFocusItemId = null },
                            onNext = { insertItem(index + 1) },
                            onRemove = { NotesRepository.update(id) { n -> n.copy(items = n.items.filterNot { it.id == item.id }) } }
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { insertItem(note.items.size) }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Add, null, tint = muted, modifier = Modifier.padding(horizontal = 12.dp).size(20.dp))
                    Text(L.notes.screen.addItem, fontSize = 15.sp, color = muted)
                }
                if (note.items.isNotEmpty()) {
                    Text(L.notes.screen.donecountOfItemscountDone(note.doneCount, note.items.size), fontSize = 12.sp, color = muted.copy(alpha = 0.6f), modifier = Modifier.padding(top = 4.dp))
                }
            }

            Spacer(Modifier.height(16.dp))
            Text(L.notes.screen.editedRelativetime(relativeTime(note.updatedAt)), fontSize = 11.sp, color = muted.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun TodoRow(
    noteId: String,
    item: TodoItem,
    requestFocus: Boolean,
    onFocused: () -> Unit,
    onNext: () -> Unit,
    onRemove: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    LaunchedEffect(requestFocus) {
        if (requestFocus) {
            runCatching { focusRequester.requestFocus() }
            onFocused()
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = item.done,
            onCheckedChange = { checked ->
                NotesRepository.update(noteId) { n -> n.copy(items = n.items.map { if (it.id == item.id) it.copy(done = checked) else it }) }
            },
            colors = CheckboxDefaults.colors(checkedColor = ClaudeTerracotta),
            // TalkBack: which item this box checks off
            modifier = Modifier.semantics { contentDescription = item.text.ifBlank { L.notes.screen.listItem } }
        )
        SyncedField(
            key = item.id,
            remoteValue = item.text,
            currentRemote = { NotesRepository.get(noteId)?.items?.firstOrNull { it.id == item.id }?.text },
            onValueChange = { v ->
                NotesRepository.update(noteId) { n -> n.copy(items = n.items.map { if (it.id == item.id) it.copy(text = v) else it }) }
            },
            placeholder = L.notes.screen.listItem,
            textStyle = TextStyle(
                fontSize = 16.sp,
                textDecoration = if (item.done) TextDecoration.LineThrough else null
            ),
            textAlpha = if (item.done) 0.5f else 1f,
            singleLine = true,
            imeAction = ImeAction.Next,
            onImeAction = onNext,
            modifier = Modifier.weight(1f).focusRequester(focusRequester)
        )
        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = L.notes.screen.removeItem, tint = muted, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * Text field that writes every change to the repository but keeps its own text, so typing is never reset by the collected
 * StateFlow lagging a frame behind. It only takes [remoteValue] when the repository really holds something else (an agent edit).
 */
@Composable
private fun SyncedField(
    key: String,
    remoteValue: String,
    currentRemote: () -> String?,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f,
    singleLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null
) {
    // A TextFieldValue, not a String, so PlainField knows where the caret is
    var value by remember(key) { mutableStateOf(TextFieldValue(remoteValue)) }
    LaunchedEffect(key, remoteValue) {
        val latest = currentRemote()
        if (latest != null && latest != value.text) value = TextFieldValue(latest, value.selection) // caret kept, clamped to the new text
    }
    PlainField(
        value = value,
        onValueChange = { v ->
            val textChanged = v.text != value.text
            value = v
            // only real edits reach the repository: a caret move alone would bump the note's "Edited" time
            if (textChanged) onValueChange(v.text)
        },
        placeholder = placeholder,
        textStyle = textStyle,
        textAlpha = textAlpha,
        singleLine = singleLine,
        imeAction = imeAction,
        onImeAction = onImeAction,
        modifier = modifier
    )
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f,
    singleLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle.copy(color = onSurface.copy(alpha = textAlpha)),
        cursorBrush = SolidColor(ClaudeTerracotta),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onNext = { onImeAction?.invoke() ?: defaultKeyboardAction(ImeAction.Next) }),
        modifier = modifier,
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, style = textStyle.copy(color = onSurface.copy(alpha = 0.35f), textDecoration = null))
                inner()
            }
        }
    )
}

/**
 * [PlainField] for a [TextFieldValue]. A multi-line one also scrolls the page to the caret when only the caret moves: the text
 * field does that by itself only when the text changes, so the keyboard's arrow keys (Gboard, Ridmik) left the caret off screen.
 */
@Composable
private fun PlainField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    textAlpha: Float = 1f,
    singleLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val caretInView = remember { BringIntoViewRequester() }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var focused by remember { mutableStateOf(false) }
    if (!singleLine) {
        LaunchedEffect(value.selection, focused) {
            val l = layout
            // after typing, this layout is still the old text: the field scrolls to the caret itself once the new one is laid out
            if (!focused || l == null || l.layoutInput.text.text != value.text) return@LaunchedEffect
            val caret = l.getCursorRect(value.selection.end)
            // a line above and below the caret as well, so it isn't left at the very edge of the screen
            caretInView.bringIntoView(Rect(caret.left, caret.top - caret.height, caret.right, caret.bottom + caret.height))
        }
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = textStyle.copy(color = onSurface.copy(alpha = textAlpha)),
        cursorBrush = SolidColor(ClaudeTerracotta),
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
        keyboardActions = KeyboardActions(onNext = { onImeAction?.invoke() ?: defaultKeyboardAction(ImeAction.Next) }),
        onTextLayout = { layout = it },
        modifier = modifier.bringIntoViewRequester(caretInView).onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) Text(placeholder, style = textStyle.copy(color = onSurface.copy(alpha = 0.35f), textDecoration = null))
                inner()
            }
        }
    )
}

private fun relativeTime(millis: Long): String {
    val now = System.currentTimeMillis()
    if (now - millis < DateUtils.MINUTE_IN_MILLIS) return L.common.justNow
    return DateUtils.getRelativeTimeSpanString(millis, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}
