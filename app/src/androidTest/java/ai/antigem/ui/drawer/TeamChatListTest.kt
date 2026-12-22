package ai.antigem.ui.drawer

import ai.antigem.data.teams.ChatKind
import ai.antigem.data.teams.ChatLine
import ai.antigem.data.teams.TeamChat
import ai.antigem.data.teams.store.TeamsDb
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class TeamChatListTest {
    @Test fun groupWindowsCrossTheOldLimitWithoutSkippingInterleavedLines() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("group-window-", ".db", context.cacheDir)
        try {
            TeamsDb(context, file).use { db ->
                val ids = (1..325).map {
                    if (it % 3 == 0) db.addLine(ChatLine(chatId = "other", speaker = "user", text = "other"))
                    db.addLine(ChatLine(chatId = "room", speaker = "member", text = "$it", workSession = "s", workMs = 1000))
                }
                var before = Long.MAX_VALUE
                val seen = mutableSetOf<Long>()
                while (true) {
                    val rows = db.lines("room", limit = 61, beforeSeq = before)
                    val page = rows.takeLast(60)
                    seen.addAll(page.map { it.seq })
                    if (rows.size <= 60) break
                    val next = page[30].seq
                    assertEquals(before, db.newerBoundary("room", next, 30) ?: Long.MAX_VALUE)
                    before = next
                }
                assertEquals(ids, seen.sorted())
                assertEquals("s", db.line(ids.first())?.workSession)
                assertEquals(1000L, db.line(ids.first())?.workMs)
            }
        } finally {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(file)
        }
    }

    @Test fun batchBadgesMatchTheSingleChatQueryAndExcludeSideThreads() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("history-test-", ".db", context.cacheDir)
        try {
            TeamsDb(context, file).use { db ->
                val group = TeamChat("group", ChatKind.GROUP, "G", emptyList(), updatedAt = 20)
                val side = TeamChat("side", ChatKind.SIDE, "S", emptyList(), updatedAt = 10)
                val read = db.addLine(ChatLine(chatId = group.id, speaker = "member", text = "Read", level = 2))
                db.putChat(group.copy(lastReadSeq = read))
                db.putChat(side)
                db.addLine(ChatLine(chatId = group.id, speaker = "user", text = "Mine", level = 2))
                db.addLine(ChatLine(chatId = group.id, speaker = "member", text = "Log", level = 0))
                db.addLine(ChatLine(chatId = group.id, speaker = "member", text = "New", level = 1))
                db.addLine(ChatLine(chatId = side.id, speaker = "member", text = "Side", level = 2))
                val result = db.chatList()
                assertEquals(db.chats(), result.chats)
                assertEquals(mapOf(group.id to db.unreadFor(group.id, read)), result.unread)
            }
        } finally {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(file)
        }
    }
}
