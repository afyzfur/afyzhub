package com.afyzfur.afyzhub.data.repository

import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.Conversation
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.SendPhase
import kotlinx.coroutines.flow.Flow

interface ChatRepository {

    fun getAllConversations(): Flow<List<Conversation>>

    /** 会话列表附带末条消息摘要，供抽屉列表使用。 */
    fun getConversationItems(): Flow<List<ConversationItem>>

    fun getMessagesByConversationId(conversationId: Long): Flow<List<Message>>

    fun conversationSettings(id: Long?): Flow<AppSettings?>
    suspend fun selectModel(id: Long?, profile: String, model: String)
    suspend fun selectVersion(id: Long)
    suspend fun translate(id: Long): String
    suspend fun createConversation(title: String): Long

    /**
     * 发送一条用户消息并等待回复。
     *
     * 鉴权与 API 地址由网络层根据设置自动注入，调用方无需传入。
     *
     * [onPhase] 用于上报进行到哪一阶段，界面据此显示具体状态。
     * 用回调而非让仓库持有状态流：阶段是界面关心的瞬时信息，
     * 不属于仓库需要长期维护的状态。
     */
    suspend fun sendMessage(
        conversationId: Long,
        content: String,
        onPhase: (SendPhase) -> Unit = {}
    ): Result<Message>

    /** 重新发送一条此前失败的用户消息。 */
    suspend fun retryMessage(
        messageId: Long,
        onPhase: (SendPhase) -> Unit = {}
    ): Result<Message>

    /**
     * 结算该会话中所有仍在「发送中」的消息。
     *
     * 暂停后由界面层主动调用，不依赖取消异常的传播——那条链路要穿过
     * flow、NonCancellable 与 Room 三层，任一环节没走到就会留下
     * 永久停在「发送中」的消息。这里以数据库当前状态为准直接归位，
     * 与取消时序无关，也能清理历史遗留的卡住消息。
     */
    suspend fun settleInterrupted(conversationId: Long)

    /** 删除消息，返回可撤销快照。 */
    suspend fun deleteMessage(messageId: Long): List<Message>

    /**
     * 删除这条消息及其之后的全部消息。
     *
     * 「回滚到此处」用它把对话退回到该消息之前的状态。
     *
     * 返回被删掉的那些消息，按原顺序排列，供撤回时原样插回。
     * 让删除自己交出快照，而不是让调用方先查一遍再删——两步之间
     * 若有新消息落库，查到的范围就和实际删掉的不一致了。
     */
    suspend fun rollbackTo(messageId: Long): List<Message>

    /**
     * 把消息原样插回，用于撤回删除。
     *
     * 带原 id 插入（DAO 的冲突策略是替换），因此消息在列表中的
     * 位置、时间戳、与会话的归属都和删除前完全一致。
     */
    suspend fun restoreMessages(messages: List<Message>)

    /**
     * 重新生成某条助手回复。
     *
     * 在同一提问下保留并切换回复分支。
     * 不复用 [retryMessage]：那个针对的是发送失败的用户消息，
     * 而这里的用户消息本身是成功的，只是要换一个回答。
     */
    suspend fun regenerate(
        assistantMessageId: Long,
        onPhase: (SendPhase) -> Unit = {}
    ): Result<Message>

    suspend fun renameConversation(conversationId: Long, title: String)

    /**
     * 写入模型生成的会话总结。
     *
     * 不改 updatedAt：总结是回复完成后异步生成的，刷新时间会让
     * 会话在抽屉里跳到"今天"，破坏时间分组。
     */
    suspend fun updateSummary(conversationId: Long, summary: String)

    /** 读取当前总结。生成新总结时带上旧的，合并成覆盖全程的概括 */
    suspend fun getConversationSummary(conversationId: Long): String?

    /**
     * 以下几个与 [updateSummary] 同理，都不动 updatedAt——
     * 置顶、加星、写简介、换分组都不是"对话有了新进展"。
     */
    suspend fun setPinned(conversationId: Long, pinned: Boolean)

    suspend fun setStarred(conversationId: Long, starred: Boolean)

    /** 传 null 或空串表示清空简介 */
    suspend fun updateNote(conversationId: Long, note: String?)

    /** 传空串表示移出分组 */
    suspend fun updateGroup(conversationId: Long, group: String)

    /** 已存在的分组名，供移动时选择 */
    fun observeGroups(): Flow<List<String>>

    suspend fun deleteConversation(conversationId: Long)
}
