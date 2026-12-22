package ai.antigem.data.teams.chats

import ai.antigem.data.jarvis.JarvisText
import ai.antigem.data.teams.TeamCore
import ai.antigem.data.teams.TeamSession
import ai.antigem.data.teams.mcp.TeamHistory
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.ChatMessage
import ai.antigem.domain.model.MessageRole
import ai.antigem.domain.model.ToolCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** A reply only holds the session key. Its small, redacted work previews live outside the transcript. */
@Serializable
internal data class WorkStep(
    val label: String, val status: String = "", val command: String = "", val output: String = "",
    val toolId: String? = null, val edit: Boolean = false, val thinking: Boolean = false, val prompt: Boolean = false, val preview: Boolean = false
)

internal data class TurnWork(val sessionId: String, val duration: Long, val replies: List<ChatMessage>)
internal data class WorkPage(val messages: List<ChatMessage>, val older: String?)
internal data class ActiveWork(val sessionId: String, val started: Long, val memberId: String, val previousReply: String?)

internal object MemberWork {
    private val active = MutableStateFlow<Map<String, ActiveWork>>(emptyMap())
    val running = active.asStateFlow()
    suspend fun start(session: TeamSession) {
        val chat = session.chatId ?: return
        val prior = current(session.id).lastOrNull()?.id
        val work = ActiveWork(session.id, System.currentTimeMillis(), session.memberId, prior)
        active.update { it + (chat to work) }
    }
    fun finish(chat: String, id: String) {
        active.update { if (it[chat]?.sessionId == id) it - chat else it }
    }

    // The four local engines already publish immutable messages. AGY.messages() reads the entire
    // trajectory, so use only paged snapshots in the viewer and never poll it for the group pill.
    suspend fun current(sessionId: String): List<ChatMessage> {
        val engine = TeamCore.live[sessionId] ?: return emptyList()
        if (engine.agent == AgentKind.AGY) return emptyList()
        val messages = replies(engine.messages())
        val prior = active.value.values.firstOrNull { it.sessionId == sessionId }?.previousReply
        return if (prior != null && messages.lastOrNull()?.id == prior) emptyList() else messages
    }

    fun replies(messages: List<ChatMessage>): List<ChatMessage> =
        messages.subList(messages.indexOfLast { it.role == MessageRole.USER } + 1, messages.size)
            .filter { it.role == MessageRole.ASSISTANT }

    private val markers = Regex("""<!--\s*(?:tool_call:([^>]+?)\s*-->|thought[^>]*-->([\s\S]*?)(?:<!--\s*/thought\s*-->|$))""")

    private fun clean(s: String, limit: Int): String =
        TeamHistory.clean(s.take(limit + 512)).take(limit)

    fun title(call: ToolCall): String = clean(call.name.replace('_', ' ') +
        (call.filePath?.substringAfterLast('/')?.let { " · $it" } ?: ""), 100)

    /** Redact only the slice being displayed. Never copy raw prompts, attachments or image payloads. */
    fun steps(messages: List<ChatMessage>, archive: Boolean = false, newestFirst: Boolean = false): Sequence<WorkStep> = sequence {
        val limit = if (archive) 2048 else 16384
        for (message in if (newestFirst) messages.asReversed() else messages) {
            if (message.role == MessageRole.USER) {
                if (!archive) yield(WorkStep(clean(message.content, 512), prompt = true))
                continue
            }
            if (message.role != MessageRole.ASSISTANT) continue
            val raw = message.content
            val tools = message.toolCalls.associateBy { it.id }.toMutableMap()
            // Keep only ranges and tool references until a step reaches the requested page.
            val parts = ArrayList<() -> WorkStep?>()
            fun text(start: Int, end: Int) {
                if (!archive && end > start) parts.add {
                    val words = JarvisText.report(raw.substring(start, end))
                    if (words.isBlank()) null else WorkStep(clean(words, limit), preview = words.length > limit)
                }
            }
            fun tool(call: ToolCall) {
                parts.add {
                    WorkStep(title(call), call.status, clean(call.command, limit), clean(call.output, limit),
                        toolId = if (archive) null else call.id, edit = call.toolType.name.contains("EDIT"),
                        preview = call.detailPending || call.output.length > limit || call.command.length > limit)
                }
            }
            var start = 0
            var sawThought = false
            for (match in markers.findAll(raw)) {
                text(start, match.range.first)
                val thought = match.groups[2]
                if (thought != null) {
                    sawThought = true
                    parts.add { WorkStep(clean(thought.value.trim(), limit), thinking = true, preview = thought.value.length > limit) }
                } else tools.remove(match.groupValues[1].trim())?.let(::tool)
                start = match.range.last + 1
            }
            tools.values.forEach(::tool)
            text(start, raw.length)
            val thought = message.thoughtText
            if (!sawThought && !thought.isNullOrBlank()) {
                parts.add(0) { WorkStep(clean(thought, limit), thinking = true, preview = thought.length > limit) }
            }
            for (part in if (newestFirst) parts.asReversed() else parts) {
                val step = part() ?: continue
                yield(step)
            }
        }
    }
}
