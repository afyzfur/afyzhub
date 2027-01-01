package com.afyzfur.afyzhub.data.local.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {
    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java
    )
    private val migrations = arrayOf(
        AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,
        AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6,
        AppDatabase.MIGRATION_6_7
    )
    @Test fun everyHistoricalVersionPreservesMessages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (start in 1..6) {
            val name = "migration-$start-to-7"
            context.deleteDatabase(name)
            helper.createDatabase(name, start).apply {
                if (start >= 5) execSQL("INSERT INTO conversations(id,title,createdAt,updatedAt,pinned,starred,`group`) VALUES(1,'保留会话',10,20,0,0,'')")
                else execSQL("INSERT INTO conversations(id,title,createdAt,updatedAt) VALUES(1,'保留会话',10,20)")
                execSQL("INSERT INTO messages(id,conversationId,content,role,createdAt) VALUES(1,1,'历史正文 😀','user',30)")
                execSQL("INSERT INTO messages(id,conversationId,content,role,createdAt) VALUES(2,1,'答复','assistant',30)")
                if (start >= 3) execSQL("UPDATE messages SET model='historical' WHERE id=2")
                close()
            }
            helper.runMigrationsAndValidate(name, 7, true, *migrations).apply {
                if (start >= 3) query("SELECT chatModel FROM conversations WHERE id=1").use {
                    assertTrue(it.moveToFirst()); assertEquals("historical", it.getString(0))
                }
                query("SELECT parentId, selectedChild, onPath FROM messages WHERE id=2").use {
                    assertTrue(it.moveToFirst()); assertEquals(1L, it.getLong(0)); assertTrue(it.isNull(1)); assertEquals(1, it.getInt(2))
                }
                query("SELECT content,status,cachedTokens FROM messages WHERE id=1").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("历史正文 😀", cursor.getString(0))
                    assertEquals("success", cursor.getString(1))
                    assertTrue(cursor.isNull(2))
                }
                query("SELECT title,pinned,starred,`group` FROM conversations WHERE id=1").use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("保留会话",cursor.getString(0))
                    assertEquals(0,cursor.getInt(1)); assertEquals(0,cursor.getInt(2))
                    assertEquals("",cursor.getString(3))
                }
                close()
            }
            val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(*migrations).build()
            try {
                    val db = room.openHelper.writableDatabase
                    db.execSQL("DELETE FROM conversations WHERE id=1")
                    db.query("SELECT COUNT(*) FROM messages").use { cursor ->
                        assertTrue(cursor.moveToFirst()); assertEquals(0,cursor.getInt(0))
                    }
                }
            finally { room.close() }
            context.deleteDatabase(name)
        }
    }
    @Test fun reopeningRestoresNestedChoiceAndInterruptedRegenerationRestoresOriginal() = kotlinx.coroutines.runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "branch-reopen"
        context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        val database = open()
        val question = com.afyzfur.afyzhub.data.local.entity.MessageEntity(conversationId = 1, role = "user", content = "问题")
        try {
            database.conversationDao().insertConversation(com.afyzfur.afyzhub.data.local.entity.ConversationEntity(id = 1, title = "test", profileId = "a", chatModel = "chat"))
            val dao = database.messageDao()
            val root = dao.appendNode(question)
            val reply = question.copy(parentId = root, role = "assistant", content = "A")
            val a = dao.appendNode(reply)
            val nested = dao.appendNode(question.copy(content = "后续"))
            dao.appendNode(reply.copy(parentId = nested, content = "A1"))
            dao.appendNode(reply.copy(parentId = nested, content = "A2"))
            dao.appendNode(reply.copy(content = "B"))
            dao.selectVersion(a)
            dao.appendNode(reply.copy(content = "", status = "sending"))
        } finally { database.close() }
        val restored = open()
        try {
            val dao = restored.messageDao()
            dao.settlePath(1)
            assertEquals(listOf("问题", "A", "后续", "A2"), dao.getMessagesOnce(1).filter { it.onPath }.map { it.content })
            assertEquals("a", restored.conversationDao().getConversationById(1)?.profileId)
            assertEquals(6, dao.getMessagesOnce(1).size)
        } finally { restored.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun everyIndividualMigrationValidates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (start in 1..6) {
            val name="migration-step-$start"
            context.deleteDatabase(name)
            helper.createDatabase(name,start).close()
            helper.runMigrationsAndValidate(name,start+1,true,*migrations).close()
            context.deleteDatabase(name)
        }
    }
}
