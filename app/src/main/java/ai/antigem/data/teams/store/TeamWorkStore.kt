package ai.antigem.data.teams.store

import ai.antigem.data.teams.ChatLine
import ai.antigem.data.teams.chats.WorkStep
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import kotlinx.serialization.json.Json

/** User-only previews stay outside the members' shared home and Android backups. */
internal class TeamWorkStore(context: Context) : SQLiteOpenHelper(
    context, File(context.noBackupFilesDir, "team-work.db").absolutePath, null, 1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE work (
            chat TEXT NOT NULL, session TEXT NOT NULL, member TEXT NOT NULL,
            line INTEGER NOT NULL, position INTEGER NOT NULL, step TEXT NOT NULL,
            PRIMARY KEY(chat, session, line, position))""")
        db.execSQL("CREATE INDEX work_member ON work(member)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun write(line: ChatLine, steps: Sequence<WorkStep>) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            steps.forEachIndexed { index, step ->
                db.insertOrThrow("work", null, ContentValues().apply {
                    put("chat", line.chatId)
                    put("session", line.workSession)
                    put("member", line.speaker)
                    put("line", line.seq)
                    put("position", index)
                    put("step", Json.encodeToString(WorkStep.serializer(), step))
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun page(line: ChatLine, start: Int, limit: Int): List<WorkStep> =
        readableDatabase.rawQuery("""SELECT step FROM work WHERE chat = ? AND session = ? AND line = ?
            AND member = ? AND position >= ? ORDER BY position LIMIT ?""",
            arrayOf(line.chatId, checkNotNull(line.workSession), line.seq.toString(), line.speaker,
                start.toString(), limit.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Json.decodeFromString(WorkStep.serializer(), c.getString(0))) }
        }

    fun deleteChat(id: String) = writableDatabase.delete("work", "chat = ?", arrayOf(id))
    fun deleteMember(id: String) = writableDatabase.delete("work", "member = ?", arrayOf(id))
}
