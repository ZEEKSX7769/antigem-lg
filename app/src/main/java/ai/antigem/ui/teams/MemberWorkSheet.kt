package ai.antigem.ui.teams

import ai.antigem.data.teams.TeamCore
import ai.antigem.data.teams.TeamSession
import ai.antigem.data.teams.chats.ActiveWork
import ai.antigem.data.teams.chats.MemberWork
import ai.antigem.data.teams.chats.WorkStep
import ai.antigem.data.teams.health.MemberHealth
import ai.antigem.data.teams.mcp.TeamHistory
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.ToolCall
import ai.antigem.i18n.L
import ai.antigem.ui.components.ChatPickerSheet
import ai.antigem.ui.components.MarkdownContent
import ai.antigem.ui.components.ToolOutputDialog
import ai.antigem.ui.components.ToolOutputText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

internal data class WorkTarget(val session: String, val line: Long? = null)
private const val PAGE = 24
private data class Window(val steps: List<WorkStep>, val more: Boolean, val older: String? = null)

internal fun workTime(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return "${seconds / 60}:" + (seconds % 60).toString().padStart(2, '0')
}

@Composable
internal fun WorkStatus(work: ActiveWork, name: String, modifier: Modifier = Modifier) {
    val labels = L.teams.teamChat
    var status by remember(work) { mutableStateOf("") }
    var time by remember(work) { mutableStateOf("") }
    LaunchedEffect(work) {
        while (isActive) {
            val engine = TeamCore.live[work.sessionId] ?: break
            val messages = MemberWork.current(work.sessionId)
            val reply = messages.lastOrNull()
            val call = reply?.toolCalls?.lastOrNull { it.status == "RUNNING" }
            status = when {
                engine.snapshot().needsApproval -> labels.approval
                call != null -> MemberWork.title(call)
                reply == null -> L.common.running
                reply.content.lastIndexOf("<!-- thought") > reply.content.lastIndexOf("<!-- /thought") -> labels.thinking
                reply.content.isBlank() && !reply.thoughtText.isNullOrBlank() -> labels.thinking
                reply.content.isNotBlank() && !reply.content.trimEnd().endsWith("-->") -> labels.writing
                else -> L.common.running
            }
            val count = messages.sumOf { it.toolCalls.size }
            time = (if (count == 0) "" else (if (count == 1) labels.oneTool else labels.toolsCount(count)) + " · ") +
                workTime(System.currentTimeMillis() - work.started)
            delay(1000)
        }
    }
    Column(modifier) {
        Text("$name · $status", style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberWorkSheet(target: WorkTarget, onDismiss: () -> Unit) = key(target) {
    val labels = L.teams.teamChat
    val running by MemberWork.running.collectAsState()
    val live = running.values.firstOrNull { it.sessionId == target.session }
    var full by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf<TeamSession?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var window by remember { mutableStateOf<Window?>(null) }
    // Keep cursor strings and step offsets only. Going back re-reads that one page, never retaining prior transcripts.
    val cursors = remember { mutableStateListOf<Pair<String, Int>>() }
    val cursor = cursors.lastOrNull()?.first
    var offset by remember { mutableIntStateOf(0) }
    val line = target.line.takeUnless { full }
    val watching = live != null && line == null && cursor == null && offset == 0
    val list = rememberLazyListState()
    LaunchedEffect(cursor, offset, line, retry, live, full) {
        window = null
        failed = false
        list.requestScrollToItem(0)
        try {
            val row = withContext(Dispatchers.IO) { checkNotNull(TeamCore.sessionRow(target.session)) }
            session = row
            var first = true
            do {
                val result = withContext(Dispatchers.IO) {
                    if (line != null) {
                        val answer = checkNotNull(TeamCore.db.line(line))
                        check(answer.workSession == row.id && answer.chatId == row.chatId && answer.speaker == row.memberId)
                        val saved = TeamCore.workStore.page(answer, offset, PAGE + 1)
                        val items = saved.take(PAGE).toMutableList()
                        if (saved.size <= PAGE) items.add(WorkStep(TeamHistory.clean(answer.text)))
                        Window(items, saved.size > PAGE)
                    } else {
                        val local = live != null && row.agent != AgentKind.AGY && !full && cursor == null
                        val page = if (local) null else TeamCore.engine.previewPage(row, cursor)
                        val messages = page?.messages ?: MemberWork.current(row.id)
                        val steps = MemberWork.steps(messages, newestFirst = true).drop(offset).take(PAGE + 1).toList()
                        Window(steps.take(PAGE).reversed(), steps.size > PAGE, page?.older)
                    }
                }
                val follow = line == null && ((first && offset == 0 && cursor == null) ||
                    (watching && !list.canScrollForward && !list.isScrollInProgress))
                window = result
                if (follow && result.steps.isNotEmpty()) list.requestScrollToItem(result.steps.size + 1)
                first = false
                if (!watching) break
                delay(if (full || row.agent == AgentKind.AGY) 3000L else 1000L)
            } while (isActive)
        } catch (_: Exception) {
            if (isActive) failed = true
        }
    }
    ChatPickerSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(if (full) 1f else .76f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                val member = TeamCore.member(session?.memberId)
                member?.let { MemberFace(it, 32.dp); Spacer(Modifier.width(10.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(member?.name ?: labels.work, style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(session?.let { MemberHealth.agentName(it.agent) },
                        when { line != null -> labels.turn; watching -> labels.live; else -> labels.readOnly }
                    ).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (full) IconButton(onClick = { full = false; cursors.clear(); offset = 0 }) {
                    Icon(Icons.Outlined.FullscreenExit, labels.collapseWork)
                } else TextButton(onClick = { full = true; cursors.clear(); offset = 0 }) { Text(labels.fullChat) }
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, labels.dismissWork) }
            }
            val page = window
            when {
                failed -> Column(Modifier.padding(20.dp)) {
                    Text(labels.unavailable)
                    TextButton(onClick = { retry++ }) { Text(labels.retryPage) }
                }
                page == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list,
                    contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item("before") {
                        if (line != null && offset > 0) TextButton(onClick = { offset -= PAGE }) { Text(labels.earlierSteps) }
                        else if (line == null && page.more) TextButton(onClick = { offset += PAGE }) { Text(labels.earlierSteps) }
                        else page.older?.takeUnless { next -> cursors.any { it.first == next } }?.let { older ->
                            TextButton(onClick = { cursors.add(older to offset); offset = 0 }) { Text(labels.older) }
                        }
                    }
                    itemsIndexed(page.steps) { index, step ->
                        key(cursor, offset, line, step.toolId ?: index, step.status.isEmpty()) {
                            WorkItem(step, session, cursor)
                        }
                    }
                    item("after") {
                        if (page.steps.isEmpty()) Text(if (watching) labels.noActivity else labels.noSteps)
                        if (line != null && page.more) TextButton(onClick = { offset += PAGE }) { Text(labels.moreSteps) }
                        if (line == null && offset > 0) TextButton(onClick = { offset -= PAGE }) { Text(labels.moreSteps) }
                        else if (cursor != null) Row {
                            TextButton(onClick = { if (cursors.isNotEmpty()) offset = cursors.removeAt(cursors.lastIndex).second }) { Text(labels.newer) }
                            TextButton(onClick = { offset = 0; cursors.clear() }) { Text(labels.latest) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkItem(step: WorkStep, session: TeamSession?, cursor: String?) {
    var open by remember { mutableStateOf(false) }
    var output by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf(false) }
    val labels = L.teams.teamChat
    val colors = MaterialTheme.colorScheme
    if (step.status.isBlank() && !step.thinking) {
        if (step.prompt) Text(step.label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        else MarkdownContent(content = step.label)
        if (step.preview) Text(labels.preview, style = MaterialTheme.typography.labelSmall)
        return
    }
    Surface(shape = RoundedCornerShape(14.dp), color = colors.surfaceContainerLow) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val symbol = when {
                    step.thinking -> Icons.Outlined.Psychology
                    step.status == "FAILED" -> Icons.Outlined.ErrorOutline
                    step.status == "SUCCESS" -> Icons.Outlined.Check
                    else -> Icons.Outlined.Schedule
                }
                Icon(symbol, if (step.thinking) null else step.status,
                    tint = if (step.status == "FAILED") colors.error else colors.primary, modifier = Modifier.size(18.dp))
                Text(if (step.thinking) labels.thinking else step.label, Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
            }
            if (open) Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (step.thinking) Text(step.label, style = MaterialTheme.typography.bodySmall)
                if (step.command.isNotBlank()) Text(step.command, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                if (step.output.isNotEmpty()) {
                    val call = remember(step) { ToolCall(name = step.label, command = step.command, output = step.output, status = step.status) }
                    ToolOutputText(call, step.output, step.edit, false, step.status == "FAILED") { output = true }
                }
                if (step.preview) {
                    Text(labels.preview, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    if (step.toolId != null && session != null && session.agent != AgentKind.AGY) {
                        TextButton(onClick = { detail = true }) { Text(labels.openOutput) }
                    }
                }
            }
        }
    }
    if (detail && session != null && step.toolId != null) {
        ToolDetail(session, cursor, step) { detail = false }
    }
    if (output) ToolOutputDialog(step.label, step.output) { output = false }
}

/** A result is held only while its dialog is open. None is added to the main chat cache. */
@Composable
private fun ToolDetail(session: TeamSession, cursor: String?, step: WorkStep, close: () -> Unit) {
    var result by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(step.toolId, cursor) {
        try {
            result = withContext(Dispatchers.IO) {
                val id = checkNotNull(step.toolId)
                val local = MemberWork.current(session.id).asSequence().flatMap { it.toolCalls.asSequence() }
                    .firstOrNull { it.id == id && !it.detailPending }
                val call = local ?: TeamCore.engine.previewPage(session, cursor, id).messages.asSequence()
                    .flatMap { it.toolCalls.asSequence() }.first { it.id == id && !it.detailPending }
                TeamHistory.clean(call.output.ifBlank { call.command })
            }
        } catch (_: Exception) {
            if (isActive) failed = true
        }
    }
    val text = result
    if (text != null) ToolOutputDialog(step.label, text, onDismiss = close)
    else AlertDialog(onDismissRequest = close, title = { Text(step.label) }, text = {
        if (failed) Text(L.teams.teamChat.unavailable) else LinearProgressIndicator()
    }, confirmButton = { TextButton(onClick = close) { Text(L.teams.teamChat.cancel) } })
}

@Composable
internal fun DrawerMemberChats(chatId: String) {
    val version by TeamCore.version.collectAsState()
    val running by MemberWork.running.collectAsState()
    var target by remember { mutableStateOf<WorkTarget?>(null) }
    var offset by remember(chatId) { mutableIntStateOf(0) }
    val limit = 10
    val sessions by produceState<List<TeamSession>?>(null, chatId, version, offset) {
        value = withContext(Dispatchers.IO) { if (TeamCore.attached) TeamCore.db.chatSessions(chatId, offset, limit + 1) else emptyList() }
    }
    val rows = sessions ?: return
    Column(Modifier.fillMaxWidth().padding(start = 24.dp)) {
        if (rows.isEmpty()) Text(L.teams.teamChat.noSessions, Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
        for ((index, s) in rows.take(limit).withIndex()) {
            if (s.archived && rows.getOrNull(index - 1)?.archived != true) {
                Text(L.teams.teamChat.past, Modifier.padding(10.dp), style = MaterialTheme.typography.labelMedium)
            }
            val member = TeamCore.member(s.memberId)
            val active = running[chatId]?.takeIf { it.sessionId == s.id }
            Row(Modifier.fillMaxWidth().clickable { target = WorkTarget(s.id) }.heightIn(min = 46.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                member?.let { MemberFace(it, 24.dp) }
                val name = member?.name ?: L.teams.teamChat.aFormerMember
                if (active != null) WorkStatus(active, name, Modifier.weight(1f))
                else Column(Modifier.weight(1f)) {
                    Text(name, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                    if (s.archived) Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(s.createdAt)),
                        style = MaterialTheme.typography.labelSmall)
                }
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp))
            }
        }
        Row {
            if (offset > 0) TextButton(onClick = { offset = (offset - limit).coerceAtLeast(0) }) { Text(L.teams.teamChat.newerSessions) }
            if (rows.size > limit) TextButton(onClick = { offset += limit }) { Text(L.teams.teamChat.olderSessions) }
        }
    }
    target?.let { MemberWorkSheet(it) { target = null } }
}
