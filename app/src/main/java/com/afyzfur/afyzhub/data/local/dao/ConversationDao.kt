package com.afyzfur.afyzhub.data.local.dao

import androidx.room.*
import com.afyzfur.afyzhub.data.local.entity.ConversationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun getAllConversations(): Flow<List<ConversationEntity>>

    /**
     * 会话列表 + 每个会话的末条消息，供抽屉显示摘要。
     *
     * 用相关子查询而非 GROUP BY：后者在 SQLite 中取"每组最新一行的某列"
     * 需要依赖非标准的裸列行为，可读性差且不保证跨版本一致。
     * 子查询按 id DESC 取一条，id 自增所以等价于最新插入的一条。
     */
    @Query(
        """
        SELECT c.id, c.title, c.createdAt, c.updatedAt, c.summary,
               c.pinned, c.starred, c.note, c.`group`,
               (SELECT m.content FROM messages m
                WHERE m.conversationId = c.id AND m.onPath = 1
                ORDER BY m.id DESC LIMIT 1) AS lastMessage
        FROM conversations c
        ORDER BY c.pinned DESC, c.updatedAt DESC
        """
    )
    fun getConversationSummaries(): Flow<List<ConversationSummary>>

    /**
     * 以下几个只改单个字段，不动 updatedAt。
     *
     * 与 updateSummary 同理：置顶、加星、改简介都不是"对话有了新进展"，
     * 刷新时间会把会话挪进「今天」分组，破坏按时间的分组。
     */
    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    suspend fun updatePinned(id: Long, pinned: Boolean)

    @Query("UPDATE conversations SET starred = :starred WHERE id = :id")
    suspend fun updateStarred(id: Long, starred: Boolean)

    @Query("UPDATE conversations SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String)

    @Query("UPDATE conversations SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String?)

    @Query("UPDATE conversations SET `group` = :group WHERE id = :id")
    suspend fun updateGroup(id: Long, group: String)

    /** 已有的所有分组名，供移动时选择。空串不算分组所以排除 */
    @Query(
        "SELECT DISTINCT `group` FROM conversations " +
            "WHERE `group` != '' ORDER BY `group`"
    )
    fun getGroups(): Flow<List<String>>

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: Long)

    /**
     * 只更新总结，不动 updatedAt。
     *
     * 保持 updatedAt 不变很重要：抽屉按它排序并分组，总结是回复完成后
     * 异步写入的，若一并刷新时间会把会话挪到"今天"，破坏时间分组。
     */
    @Query("UPDATE conversations SET summary = :summary WHERE id = :id")
    suspend fun updateSummary(id: Long, summary: String)

    @androidx.room.Transaction
    suspend fun bindIfMissing(id: Long, profile: String, model: String) {
        if (getConversationById(id)?.profileId == null) bindModel(id, profile, model)
    }

    @Query("UPDATE conversations SET profileId=:profile, chatModel=:model WHERE id=:id")
    suspend fun bindModel(id: Long, profile: String, model: String)

    @Query("UPDATE conversations SET updatedAt=:time WHERE id=:id")
    suspend fun touch(id: Long, time: Long)

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getConversationById(id: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Delete
    suspend fun deleteConversation(conversation: ConversationEntity)
}
