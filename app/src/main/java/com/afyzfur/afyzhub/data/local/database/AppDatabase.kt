package com.afyzfur.afyzhub.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.afyzfur.afyzhub.data.local.dao.ConversationDao
import com.afyzfur.afyzhub.data.local.dao.MessageDao
import com.afyzfur.afyzhub.data.local.entity.ConversationEntity
import com.afyzfur.afyzhub.data.local.entity.MessageEntity

@Database(
    entities = [ConversationEntity::class, MessageEntity::class],
    version = 7,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao

    companion object {
        /** v1 -> v2：消息表新增发送状态与错误信息，并补上会话外键索引。 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN status TEXT NOT NULL DEFAULT 'success'"
                )
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN errorMessage TEXT"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_messages_conversationId ON messages(conversationId)"
                )
            }
        }

        /** v2 -> v3：消息表新增模型名、token 用量与耗时元信息，全部可空。 */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN model TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN promptTokens INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN completionTokens INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN latencyMs INTEGER")
            }
        }

        /**
         * v3 -> v4：会话表新增模型生成的总结，可空。
         *
         * 已有会话的该列为 null，界面会退回显示末条消息，
         * 不需要为历史数据补生成——那要为每个会话各发一次请求。
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN summary TEXT")
            }
        }

        /**
         * v4 -> v5：会话表新增置顶、星标、简介与分组。
         *
         * 布尔在 SQLite 里是 INTEGER，必须给 NOT NULL DEFAULT，
         * 否则已有行会是 null，读出来直接崩。group 同理给空串。
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE conversations ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE conversations ADD COLUMN starred INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL("ALTER TABLE conversations ADD COLUMN note TEXT")
                db.execSQL(
                    "ALTER TABLE conversations ADD COLUMN `group` TEXT NOT NULL DEFAULT ''"
                )
            }
        }
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE conversations ADD COLUMN profileId TEXT")
                db.execSQL("ALTER TABLE conversations ADD COLUMN chatModel TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN parentId INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN selectedChild INTEGER")
                db.execSQL("ALTER TABLE messages ADD COLUMN onPath INTEGER NOT NULL DEFAULT 1")
                // Materialize the old order once; avoid window functions on older Android SQLite.
                db.execSQL("CREATE TEMP TABLE ordered AS SELECT conversationId, id FROM messages ORDER BY conversationId, createdAt, id")
                db.execSQL("CREATE INDEX temp.ordered_id ON ordered(id)")
                db.execSQL("""UPDATE messages SET
                    parentId = (SELECT p.id FROM ordered o JOIN ordered p ON p.rowid=o.rowid-1 AND p.conversationId=o.conversationId WHERE o.id=messages.id),
                    selectedChild = (SELECT n.id FROM ordered o JOIN ordered n ON n.rowid=o.rowid+1 AND n.conversationId=o.conversationId WHERE o.id=messages.id)""")
                db.execSQL("DROP TABLE temp.ordered")
                db.execSQL("""UPDATE conversations SET chatModel=(SELECT model FROM messages
                    WHERE conversationId=conversations.id AND role='assistant' AND status='success' AND trim(model)<>''
                    ORDER BY createdAt DESC,id DESC LIMIT 1)""")
            }
        }

        /** v5 -> v6：消息表新增缓存命中 token 数，可空，历史消息保持 null。 */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN cachedTokens INTEGER"
                )
            }
        }
    }
}
