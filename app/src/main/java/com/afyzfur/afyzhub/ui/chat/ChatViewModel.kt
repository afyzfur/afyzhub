package com.afyzfur.afyzhub.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.repository.ChatRepository
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.usecase.GenerateTitleUseCase
import com.afyzfur.afyzhub.domain.usecase.fallbackTitle
import com.afyzfur.afyzhub.domain.usecase.SendMessageUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 一次可撤回的删除。
 *
 * 存的是完整的消息快照而非 id：消息已经从库里删掉了，只留 id
 * 无法还原内容与元信息。
 */
data class UndoableRemoval(val messages: List<Message>) {
    /** 提示文案里要说明撤回的规模，一条与多条的说法不同 */
    val count: Int get() = messages.size
}

class ChatViewModel(
    private val repository: ChatRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val generateTitleUseCase: GenerateTitleUseCase,
    private val tasks: GenerationTasks = GenerationTasks()
) : ViewModel() {

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages.asStateFlow()

    val isLoading = tasks.loading.asStateFlow()
    private val _error = tasks.error
    val error = _error.asStateFlow()
    val sendPhase = tasks.phase.asStateFlow()
    private var currentConversationId: Long = -1L

    /**
     * 可撤回的一次删除。
     *
     * 只保留最近一次：撤回是"手滑了立刻退回"的补救，不是历史记录。
     * 保留多次会让人以为可以一路退回去，而那需要完整的操作栈。
     */
    private val _undoable = MutableStateFlow<UndoableRemoval?>(null)
    val undoable: StateFlow<UndoableRemoval?> = _undoable.asStateFlow()

    /** 撤回提示的自动消失计时，换新的删除时要取消旧的 */
    private var undoTimerJob: Job? = null

    /**
     * 当前的消息订阅任务。
     *
     * 抽屉切换会话后会再次调用 [loadMessages]，若不取消上一次的 collect，
     * 旧会话的 Flow 仍在向 [_messages] 写入，两个会话的消息会互相覆盖。
     */
    private var messagesJob: Job? = null

    fun loadMessages(conversationId: Long) {
        if (currentConversationId != conversationId) {
            dismissUndo()
            _messages.value = emptyList()
        }
        currentConversationId = conversationId
        messagesJob?.cancel()

        // Only settle a previous process's leftovers. Never race a new send or its final flush.
        viewModelScope.launch {
            tasks.settleIfIdle { repository.settleInterrupted(conversationId) }
        }

        messagesJob = viewModelScope.launch {
            repository.getMessagesByConversationId(conversationId)
                .conflate().flowOn(kotlinx.coroutines.Dispatchers.Default)
                .collect { list -> _messages.value = list }
        }
    }

    /**
     * 清空消息列表并停止订阅，用于切到尚未落库的空白新会话。
     */
    fun clearMessages() {
        messagesJob?.cancel()
        messagesJob = null
        if (currentConversationId != -1L) dismissUndo()
        currentConversationId = -1L
        _messages.value = emptyList()
        // A generated reply can outlive this subscription; don't erase a live task's warning.
        if (tasks.job == null) _error.value = null
    }

    /**
     * 发送消息。
     *
     * [resolveConversationId] 用于取得目标会话 id，允许是挂起函数——
     * 空白新会话需要先落库才有 id（见 ChatHostViewModel.ensureConversation）。
     *
     * 之所以由本方法负责调用而不是让调用方先取好 id 再传进来：
     * 会话创建会触发 currentConversationId 变化，进而触发 loadMessages 重新订阅，
     * 与发送流程并发。把两者收在同一个协程里可避免"是否首条消息"的判断
     * 读到被订阅回填后的列表。
     */
    fun canSubmitMessage(): Boolean = tasks.job == null

    fun sendMessage(content: String, resolveConversationId: suspend () -> Long) {
        val text = content.trim()
        if (text.isEmpty() || !canSubmitMessage()) return
        dismissUndo()
        tasks.start {
            val conversationId = resolveConversationId()
            tasks.activeConversation = conversationId
            val firstTurn = repository.getMessagesByConversationId(conversationId).first().none { it.isFromUser }
            val plain = com.afyzfur.afyzhub.data.image.ChatImages.text(text)
            if (firstTurn) repository.renameConversation(conversationId, fallbackTitle(plain.ifBlank { "附件对话" }))
            sendMessageUseCase(conversationId, text) { tasks.phase.value = it }
                .onSuccess { reply ->
                    launchMetadataUpdate(conversationId, plain.ifBlank { "用户发送了附件" }, reply.content, firstTurn)
                }.onFailure { _error.value = it.message ?: "发送失败" }
        }
    }

    /**
     * 生成标题与总结。
     *
     * 用独立协程而非跟在发送后面：这两件事各要发一次请求，串在
     * 主流程里会让输入框多禁用几秒。它们失败也不提示——附加信息
     * 缺失时界面有兜底，为此弹错误反而打扰。
     *
     * 不放进 sendJob：暂停回复不该连带取消已完成回复的总结。
     */
    private fun launchMetadataUpdate(
        conversationId: Long,
        userText: String,
        replyContent: String,
        needTitle: Boolean
    ) {
        if (!needTitle || com.afyzfur.afyzhub.data.image.ChatImages.ids(replyContent).isNotEmpty()) return // Image replies must never launch additional paid model requests.
        if (conversationId in _metadataBusy.value) return
        tasks.updateTitle(conversationId) {
            val bound = repository.conversationSettings(conversationId).first() ?: return@updateTitle
            val original = repository.getConversationItems().first().firstOrNull { it.id == conversationId } ?: return@updateTitle
            // 标题与简介并行生成，不能覆盖用户在等待期间做的修改。
            launch {
                val title = generateTitleUseCase.title(userText, bound)
                val latest = repository.getConversationItems().first().firstOrNull { it.id == conversationId }
                if (latest?.title == original.title) repository.renameConversation(conversationId, title)
            }
            generateTitleUseCase.summary(userText, replyContent, bound = bound)?.let { summary ->
                val latest = repository.getConversationItems().first().firstOrNull { it.id == conversationId }
                if (latest != null && latest.summary == original.summary && latest.note == original.note) {
                    repository.updateSummary(conversationId, summary)
                }
            }
        }
    }

    private val _metadataBusy = MutableStateFlow<Set<Long>>(emptySet())
    val metadataBusy: StateFlow<Set<Long>> = _metadataBusy.asStateFlow()
    private val _metadataError = MutableStateFlow<String?>(null)
    val metadataError: StateFlow<String?> = _metadataError.asStateFlow()
    fun clearMetadataError() { _metadataError.value = null }

    /** Explicit long-press action: summarize stored conversation, never every subsequent reply. */
    fun regenerateConversationMetadata(conversationId: Long) {
        if (conversationId in _metadataBusy.value) return
        tasks.cancelTitle(conversationId)
        _metadataBusy.value += conversationId
        viewModelScope.launch {
            try {
                val original = repository.getConversationItems().first().firstOrNull { it.id == conversationId } ?: return@launch
                val history = repository.getMessagesByConversationId(conversationId).first()
                val text = conversationMetadataText(history)
                if (text.isBlank()) {
                    _metadataError.value = "此对话还没有可总结的用户消息"
                    return@launch
                }
                val bound = repository.conversationSettings(conversationId).first()
                val generated = bound?.let { generateTitleUseCase.conversation(text, it) }
                if (generated == null) {
                    _metadataError.value = "未能生成标题和简介，请检查模型、网络与额度后重试；原内容未更改"
                    return@launch
                }
                val latest = repository.getConversationItems().first().firstOrNull { it.id == conversationId } ?: return@launch
                if (latest.title != original.title || latest.summary != original.summary || latest.note != original.note) {
                    _metadataError.value = "标题或简介已修改，本次总结未覆盖新内容"
                    return@launch
                }
                repository.renameConversation(conversationId, generated.first)
                repository.updateSummary(conversationId, generated.second)
                // This action explicitly replaces the displayed description, including a prior manual note.
                repository.updateNote(conversationId, null)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { _metadataError.value = "总结失败，请稍后重试" }
            finally { _metadataBusy.value -= conversationId }
        }
    }

    /**
     * 暂停当前回复。
     *
     * 取消发送协程即可——仓库层捕获取消异常后会保留已生成的内容
     * 并把消息置为终态，不会留下停在"发送中"的残留。
     */
    fun stopGenerating() = tasks.stop()

    /** 重发一条失败的用户消息。 */
    fun retryMessage(messageId: Long) {
        tasks.start {
            repository.retryMessage(messageId) { tasks.phase.value = it }
                .onFailure { _error.value = it.message ?: "重试失败" }
        }
    }

    fun selectVersion(id: Long) {
        if (!canSubmitMessage()) return
        dismissUndo()
        viewModelScope.launch { repository.selectVersion(id) }
    }

    suspend fun translate(id: Long): String = repository.translate(id)

    fun deleteMessage(messageId: Long) {
        if (!canSubmitMessage()) return
        viewModelScope.launch {
            val removed = repository.deleteMessage(messageId)
            if (removed.isEmpty()) _error.value = "该提问有多个回复版本，请先删除不需要的版本"
            else offerUndo(removed)
        }
    }

    /**
     * 回滚到某条消息之前。
     *
     * 被删掉的第一条消息内容通过 [onRestoreToInput] 交回界面填进输入栏——
     * 回滚往往是"这轮问得不好，重新问"，内容通常还要用；直接删掉的话
     * 得自己重新打一遍。同时留下撤回快照。
     */
    fun rollbackTo(messageId: Long, onRestoreToInput: (String) -> Unit = {}) {
        if (!canSubmitMessage()) return
        viewModelScope.launch {
            val removed = repository.rollbackTo(messageId)
            removed.firstOrNull()?.let { onRestoreToInput(it.content) }
            offerUndo(removed)
        }
    }

    /**
     * 记下一次可撤回的删除，并在若干秒后自动放弃。
     *
     * 计时结束只是收起提示，不需要做任何清理——快照存在内存里，
     * 丢掉引用即可。
     */
    private fun offerUndo(removed: List<Message>) {
        if (removed.isEmpty()) return
        undoTimerJob?.cancel()
        _undoable.value = UndoableRemoval(removed)
        undoTimerJob = viewModelScope.launch {
            delay(UNDO_WINDOW_MS)
            _undoable.value = null
        }
    }

    /** 撤回上一次删除，把消息原样插回。 */
    fun undoRemoval() {
        if (!canSubmitMessage()) return
        val pending = _undoable.value ?: return
        undoTimerJob?.cancel()
        _undoable.value = null
        viewModelScope.launch {
            repository.restoreMessages(pending.messages)
        }
    }

    /** 主动放弃撤回，用于用户点掉提示。 */
    fun dismissUndo() {
        undoTimerJob?.cancel()
        _undoable.value = null
    }

    /**
     * 编辑并重发：先删掉原消息及其后续，再以新内容发送。
     *
     * 必须串在同一个协程里。此前界面上是先调 rollbackTo（独立协程、
     * 不等结果）再回填输入框，用户改完立刻点发送时删除可能还没落库，
     * 发送便在旧消息仍存在的情况下开始；更要紧的是那样两条流程各自
     * 持有 sendJob 的写入时机，暂停键按下时取消的可能不是正在跑的
     * 那个协程，表现出来就是点了没反应。
     */
    fun editAndResend(
        messageId: Long,
        content: String,
        resolveConversationId: suspend () -> Long
    ) {
        val text = content.trim()
        if (text.isEmpty() || !canSubmitMessage()) return
        if (_messages.value.none { it.id == messageId && it.isFromUser }) return
        tasks.start {
            val conversationId = resolveConversationId()
            tasks.activeConversation = conversationId
            offerUndo(repository.rollbackTo(messageId))
            sendMessageUseCase(conversationId, text) { tasks.phase.value = it }
                .onFailure { _error.value = it.message ?: "发送失败" }
        }
    }

    /** 重新生成某条助手回复。与发送共用忙碌状态与暂停能力。 */
    fun regenerate(messageId: Long) {
        if (!canSubmitMessage()) return
        dismissUndo()
        tasks.start {
            repository.regenerate(messageId) { tasks.phase.value = it }
                .onFailure { _error.value = it.message ?: "重新生成失败" }
        }
    }

    fun clearError() {
        _error.value = null
    }

    private companion object {
        /**
         * 撤回窗口。
         *
         * 5 秒是够看清提示并做决定的下限，再长会让提示一直占着
         * 输入栏上方的位置。
         */
        const val UNDO_WINDOW_MS = 5_000L
    }
}
