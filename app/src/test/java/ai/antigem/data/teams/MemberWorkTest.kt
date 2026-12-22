package ai.antigem.data.teams

import ai.antigem.data.teams.chats.MemberWork
import ai.antigem.domain.model.ChatMessage
import ai.antigem.domain.model.MessageRole
import ai.antigem.domain.model.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberWorkTest {
    private fun reply(text: String, tools: List<ToolCall> = emptyList()) =
        ChatMessage(conversationId = "session", role = MessageRole.ASSISTANT, content = text, toolCalls = tools)

    @Test fun newestFirstPagesPreserveToolOrderAndDoNotRepeatOlderTurns() {
        val calls = List(55) { ToolCall(id = "id$it", name = "read", command = "file$it") }
        val prompt = ChatMessage(conversationId = "session", role = MessageRole.USER, content = "Your turn")
        val messages = MemberWork.replies(listOf(reply("Earlier"), prompt,
            reply(calls.joinToString("") { "<!-- tool_call:${it.id} -->" }, calls), reply("Done")))
        val newest = MemberWork.steps(messages, newestFirst = true)
        assertEquals("Done", newest.first().label)
        val pages = (0..2).flatMap { page -> newest.drop(page * 24).take(24).toList() }
        assertEquals(56, pages.size)
        assertEquals(calls.map { it.id }.reversed(), pages.mapNotNull { it.toolId })
        assertEquals(pages.reversed(), MemberWork.steps(messages).toList())
    }

    @Test fun archivedStepsAreBoundedAndOmitThePromptAndFinalAnswer() {
        val secret = "s_123abc." + "a".repeat(32)
        val tool = ToolCall(id = "id", name = "read", command = "token=abcdef", output = secret + " " + "x".repeat(5000))
        val prompt = ChatMessage(conversationId = "session", role = MessageRole.USER, content = "hidden setup")
        val saved = MemberWork.steps(listOf(prompt,
            reply("<!-- thought -->Checking<!-- /thought --><!-- tool_call:id -->Answer", listOf(tool))), archive = true).toList()
        assertEquals(2, saved.size)
        assertTrue(saved.first().thinking)
        assertTrue(saved.last().preview)
        assertTrue(saved.last().output.length <= 2048)
        assertFalse(saved.toString().contains(secret))
        assertFalse(saved.toString().contains("abcdef"))
        assertFalse(saved.toString().contains("hidden setup"))
        assertFalse(saved.toString().contains("Answer"))
    }

    @Test fun openThoughtIsNotRepeatedAsFinalText() {
        val streaming = reply("Working<!-- thought -->Checking").copy(thoughtText = "Checking")
        val items = MemberWork.steps(listOf(streaming)).toList()
        assertEquals(listOf("Working", "Checking"), items.map { it.label })
        assertTrue(items.last().thinking)
    }
}
