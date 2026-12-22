package ai.antigem.data.teams.store

import android.database.sqlite.SQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TeamsDbMigrationTest {
    @Test fun upgradesVersion7WithoutLosingMessages() = withDatabase(7) { store ->
        assertEquals("Hello", store.line(1L)?.text)
        store.readableDatabase.rawQuery("SELECT workSession, workMs FROM lines", null).use { row ->
            assertTrue(row.moveToFirst())
            assertTrue(row.isNull(0))
            assertEquals(0L, row.getLong(1))
        }
        store.readableDatabase.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'index' AND name = 'chat_sessions'", null
        ).use { assertTrue(it.moveToFirst()) }
    }

    @Test fun opensExistingVersion8WithWorkMetadataIntact() = withDatabase(8) { store ->
        assertEquals("Hello", store.line(1L)?.text)
        store.readableDatabase.rawQuery("SELECT workSession, workMs FROM lines", null).use { row ->
            assertTrue(row.moveToFirst())
            assertEquals("session", row.getString(0))
            assertEquals(1250L, row.getLong(1))
        }
    }

    private fun withDatabase(version: Int, check: (TeamsDb) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("teams-migration-", ".db", context.cacheDir)
        try {
            TeamsDb(context, file).use { store ->
                SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
                    TeamsDb.SCHEMA_V1.forEach { db.execSQL(it) }
                    store.onUpgrade(db, 1, version)
                    db.execSQL("INSERT INTO lines(chatId, speaker, text, createdAt) VALUES ('chat', 'user', 'Hello', 1)")
                    if (version == 8) db.execSQL("UPDATE lines SET workSession = 'session', workMs = 1250")
                    db.version = version
                }
                check(store)
            }
        } finally {
            SQLiteDatabase.deleteDatabase(file)
        }
    }
}
