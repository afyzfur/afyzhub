package com.afyzfur.afyzhub.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.afyzfur.afyzhub.data.local.entity.MessageEntity
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    fun getMessagesByConversationId(conversationId: Long): Flow<List<MessageEntity>>

    /** 一次性读取历史消息，用于组装请求上下文。 */
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :id")
    suspend fun getMessageById(id: Long): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE messages SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, errorMessage: String?)

    /** 流式回复过程中逐步写入已接收的内容。 */
    @Query("UPDATE messages SET content = :content WHERE id = :id")
    suspend fun updateContent(id: Long, content: String)

    @Query("UPDATE messages SET content = :content, status = :status WHERE id = :id")
    suspend fun updateContentAndStatus(id: Long, content: String, status: String)

    /**
     * 流式回复结束时一次性写入正文、状态与元信息。
     *
     * 合并为单条 UPDATE 而不是分多次调用：流式过程中 updateContent 已经
     * 触发了大量写入，收尾阶段不必再增加事务数。
     */
    @Query(
        """
        UPDATE messages
        SET content = :content,
            status = :status,
            model = :model,
            promptTokens = :promptTokens,
            completionTokens = :completionTokens,
            latencyMs = :latencyMs,
            cachedTokens = :cachedTokens
        WHERE id = :id
        """
    )
    suspend fun finalizeAssistantMessage(
        id: Long,
        content: String,
        status: String,
        model: String?,
        promptTokens: Int?,
        completionTokens: Int?,
        latencyMs: Long?,
        cachedTokens: Int?
    )

    /**
     * 删除该会话中内容为空且仍处于指定状态的消息。
     *
     * 用于暂停后清理没收到任何内容的助手占位——留一条空消息没有意义。
     * 按内容为空而非按 id 筛选：暂停的收尾不该依赖调用方还持有那个 id，
     * 之前靠传 id 收尾的做法在取消时序下并不可靠。
     */
    @Query(
        "DELETE FROM messages WHERE conversationId = :conversationId " +
            "AND status = :status AND TRIM(content) = ''"
    )
    suspend fun deleteEmptyMessagesByStatus(conversationId: Long, status: String): Int

    /**
     * 把该会话中仍处于 [fromStatus] 的消息全部改为 [toStatus]。
     *
     * 暂停时用它归位，避免消息永久停在「发送中」。做成批量更新是因为
     * 一次发送会牵动用户消息与助手占位两条，且暂停发生的时机不定，
     * 调用方未必知道哪些落了库。
     */
    @Query(
        "UPDATE messages SET status = :toStatus, errorMessage = NULL " +
            "WHERE conversationId = :conversationId AND status = :fromStatus"
    )
    suspend fun settlePendingMessages(
        conversationId: Long,
        fromStatus: String,
        toStatus: String
    ): Int

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessageById(id: Long)

    /**
     * 删除该会话中这条消息及其之后的全部消息。
     *
     * 用于「回滚到此处」：把对话退回到某条消息之前的状态。
     * 按 createdAt 与 id 双重比较，与列表排序保持一致——
     * 同一毫秒内插入的多条消息仅靠时间无法定序。
     */
    @Query(
        "DELETE FROM messages WHERE conversationId = :conversationId AND (" +
            "createdAt > :createdAt OR (createdAt = :createdAt AND id >= :id))"
    )
    suspend fun deleteFrom(conversationId: Long, createdAt: Long, id: Long)

    /**
     * 查出 [deleteFrom] 将要删除的那些消息。
     *
     * 条件与 [deleteFrom] 逐字相同，用于删除前留一份快照供撤回。
     * 两处条件必须一起改：不一致会让撤回插回的范围与实际删掉的
     * 不符，表现为撤回后多出或缺少消息。
     */
    @Query(
        "SELECT * FROM messages WHERE conversationId = :conversationId AND (" +
            "createdAt > :createdAt OR (createdAt = :createdAt AND id >= :id)) " +
            "ORDER BY createdAt ASC, id ASC"
    )
    suspend fun getMessagesFrom(
        conversationId: Long,
        createdAt: Long,
        id: Long
    ): List<MessageEntity>

    @androidx.room.Transaction
    suspend fun completeReply(userId:Long, reply:MessageEntity, regenerated:Boolean):Long {
        if (reply.id == 0L) {
            updateStatus(userId, Constants.STATUS_SUCCESS, null)
            return appendNode(reply)
        }
        // appendNode already activated the new path. Commit its parent choice without
        // fetching every message again or re-writing the other branch contents.
        if (regenerated) {
            val parent = requireNotNull(getMessageById(userId))
            check(parent.onPath && reply.parentId == userId)
            insertMessage(parent.copy(selectedChild=reply.id, status=Constants.STATUS_SUCCESS, errorMessage=null))
        } else updateStatus(userId, Constants.STATUS_SUCCESS, null)
        finalizeAssistantMessage(reply.id,reply.content,Constants.STATUS_SUCCESS,reply.model,
            reply.promptTokens,reply.completionTokens,reply.latencyMs,reply.cachedTokens)
        return reply.id
    }

    @androidx.room.Transaction
    suspend fun appendNode(node: MessageEntity): Long {
        val rows = getMessagesOnce(node.conversationId)
        val parent = node.parentId ?: rows.lastOrNull { it.onPath }?.id
        val id = insertMessage(node.copy(parentId = parent))
        if (parent != null) {
            val previous = rows.first { it.id == parent }
            check(previous.onPath)
            // During generation leave the old choice on the parent for failure/restart recovery.
            if (previous.selectedChild == null) insertMessage(previous.copy(selectedChild = id))
            else selectPath(rows + node.copy(id = id, parentId = parent), parent, id,
                commit = node.status != Constants.STATUS_SENDING)
        }
        return id
    }

    @androidx.room.Transaction
    suspend fun selectVersion(id: Long) {
        val node = getMessageById(id) ?: return
        val parent = node.parentId ?: return
        val rows = getMessagesOnce(node.conversationId)
        check(rows.any { it.id == parent && it.onPath })
        selectPath(rows, parent, id)
    }

    @androidx.room.Transaction
    suspend fun removeBranch(id: Long, single: Boolean): List<MessageEntity> {
        val node = getMessageById(id) ?: return emptyList()
        if (!node.onPath) return emptyList()
        val rows = getMessagesOnce(node.conversationId)
        val children = rows.groupBy { it.parentId }
        val siblings = children[node.parentId].orEmpty().filterNot { it.id == id }
        val parent = rows.find { it.id == node.parentId }
        val next = siblings.find { it.id == parent?.selectedChild } ?: siblings.lastOrNull()
        val removed = mutableListOf(node)
        if (single && next == null && children[id].orEmpty().size > 1) {
            // A shared question must never erase all its answer versions via single-delete.
            return emptyList()
        }
        if (single && next == null) {
            val child = children[id]?.singleOrNull()
            if (child != null) insertMessage(child.copy(parentId = node.parentId))
            if (parent != null) insertMessage(parent.copy(selectedChild = child?.id))
        } else {
            var i = 0
            while (i < removed.size) removed.addAll(children[removed[i++].id].orEmpty())
            if (parent != null) {
                if (next != null) selectPath(rows, parent.id, next.id)
                else insertMessage(parent.copy(selectedChild = null))
            }
        }
        removed.forEach { deleteMessageById(it.id) }
        return removed
    }

    @androidx.room.Transaction
    suspend fun restoreBranch(nodes: List<MessageEntity>) {
        val root = nodes.first()
        val rows = getMessagesOnce(root.conversationId)
        val parent = rows.find { it.id == root.parentId }
        if (root.parentId != null && parent?.onPath != true) return
        val replaced = rows.firstOrNull { it.parentId == root.parentId && it.onPath }
        if (replaced != null && replaced.id == root.selectedChild) {
            insertMessage(replaced.copy(parentId = root.id))
        } else if (replaced != null && root.role == Constants.ROLE_USER) {
            // Undo of edit-and-resend replaces only its newly created tail.
            removeBranch(replaced.id, false)
        }
        nodes.forEach { insertMessage(it) }
        if (parent != null) selectVersion(root.id)
    }

    @androidx.room.Transaction
    suspend fun settlePath(conversationId: Long) {
        getMessagesOnce(conversationId).filter { it.status == Constants.STATUS_SENDING }.forEach {
            if (it.content.isBlank()) removeBranch(it.id, false) else {
                if (it.parentId != null && it.onPath) selectVersion(it.id)
                updateStatus(it.id, Constants.STATUS_SUCCESS, null)
            }
        }
    }

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteMessagesByConversationId(conversationId: Long)

    /** 记忆总结按 id 增量读取：id 自增，不受消息时间戳跨设备或校时的影响。 */
    @Query("SELECT * FROM messages WHERE id > :afterId AND onPath = 1 AND status = '${Constants.STATUS_SUCCESS}' ORDER BY id ASC LIMIT :limit")
    suspend fun getMessagesAfter(afterId: Long, limit: Int): List<MessageEntity>

    @Query("SELECT MIN(id) FROM messages WHERE status = '${Constants.STATUS_SENDING}'")
    suspend fun getFirstPendingId(): Long?
}


// Called inside a DAO transaction. Keep choices below inactive forks so revisiting a
// version restores its entire continuation, including any nested forks.
private suspend fun MessageDao.selectPath(rows: List<MessageEntity>, parent: Long, child: Long, commit: Boolean = true) {
    val byId = rows.associateBy { it.id }
    check(byId.getValue(child).parentId == parent)
    val path = mutableSetOf<Long>()
    var cursor: Long? = parent
    while (cursor != null && path.add(cursor)) cursor = byId[cursor]?.parentId
    cursor = child
    while (cursor != null && path.add(cursor)) cursor = byId[cursor]?.selectedChild
    for (row in rows) {
        val selected = if (commit && row.id == parent) child else row.selectedChild
        val active = row.id in path
        if (row.onPath != active || row.selectedChild != selected) {
            insertMessage(row.copy(onPath = active, selectedChild = selected))
        }
    }
}
