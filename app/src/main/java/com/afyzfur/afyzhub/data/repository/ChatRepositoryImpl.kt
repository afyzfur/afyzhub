package com.afyzfur.afyzhub.data.repository

import com.afyzfur.afyzhub.data.local.dao.ConversationDao
import com.afyzfur.afyzhub.data.local.dao.MessageDao
import com.afyzfur.afyzhub.data.local.entity.ConversationEntity
import com.afyzfur.afyzhub.data.local.entity.MessageEntity
import com.afyzfur.afyzhub.data.memory.MemoryProvider
import com.afyzfur.afyzhub.data.remote.provider.ChatClientRegistry
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.remote.provider.CompletionResult
import com.afyzfur.afyzhub.data.remote.provider.StreamEvent
import com.afyzfur.afyzhub.data.remote.provider.TokenUsage
import com.afyzfur.afyzhub.data.remote.provider.WebSearchService
import com.afyzfur.afyzhub.data.remote.provider.filterSearchResults
import com.afyzfur.afyzhub.data.remote.provider.mergeTokenUsage
import com.afyzfur.afyzhub.data.remote.provider.searchTimelinePrefix
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.SettingsProvider
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.Conversation
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.PromptInjectionMode
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import com.afyzfur.afyzhub.domain.model.SendPhase
import com.afyzfur.afyzhub.domain.model.sanitizeHistory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private const val LT = "<"
private const val GT = ">"

/** 搜索来源块: 记录本次回复实际用到的搜索结果, UI 渲染为可展开列表 */
private const val SEARCH_SOURCES_OPEN = LT + "sources" + GT
private const val SEARCH_SOURCES_CLOSE = LT + "/sources" + GT

class ChatRepositoryImpl(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val clientRegistry: ChatClientRegistry,
    private val settingsProvider: SettingsProvider,
    private val webSearchService: WebSearchService,
    private val memoryProvider: MemoryProvider = MemoryProvider.NONE,
    private val imageGenerator: com.afyzfur.afyzhub.data.image.ImageGenerationService? = null
) : ChatRepository {
    private val streamCollector = ChatStreamCollector()


    override fun getAllConversations(): Flow<List<Conversation>> =
        conversationDao.getAllConversations().map { list -> list.map { it.toDomain() } }

    override fun getConversationItems(): Flow<List<ConversationItem>> =
        conversationDao.getConversationSummaries().map { list ->
            list.map { summary ->
                ConversationItem(
                    id = summary.id,
                    title = summary.title,
                    updatedAt = summary.updatedAt,
                    // Keep complete text for horizontal reading and the selected expanded row.
                    summary = summary.summary,
                    lastMessage = summary.lastMessage
                        ?.replace('\n', ' ')
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() },
                    pinned = summary.pinned,
                    starred = summary.starred,
                    note = summary.note,
                    group = summary.group
                )
            }
        }

    override fun getMessagesByConversationId(conversationId: Long): Flow<List<Message>> =
        messageDao.getMessagesByConversationId(conversationId).map { list -> list.map { it.toDomain() } }

    override suspend fun createConversation(title: String): Long {
        val opening = settingsProvider.current().openingPrompt
        val id = conversationDao.insertConversation(ConversationEntity(title = title))
        if (opening.isNotBlank()) {
            messageDao.insertMessage(MessageEntity(conversationId = id, content = opening, role = Constants.ROLE_ASSISTANT, status = Constants.STATUS_SUCCESS))
        }
        return id
    }

    override suspend fun sendMessage(
        conversationId: Long,
        content: String,
        onPhase: (SendPhase) -> Unit
    ): Result<Message> {
        val userMessageId = messageDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                content = content,
                role = Constants.ROLE_USER,
                status = Constants.STATUS_SENDING
            )
        )
        // 兜底：插库返回后到 requestCompletion 的 try 之间若被取消，
        // 这条消息就没人收尾，会永久停在「发送中」。窗口很窄但确实存在
        try {
            return requestCompletion(conversationId, userMessageId, onPhase)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                messageDao.updateStatus(userMessageId, Constants.STATUS_SUCCESS, null)
            }
            throw e
        }
    }

    override suspend fun retryMessage(
        messageId: Long,
        onPhase: (SendPhase) -> Unit
    ): Result<Message> {
        val message = messageDao.getMessageById(messageId)
            ?: return Result.failure(IllegalStateException("消息不存在"))
        if (message.role != Constants.ROLE_USER) {
            return Result.failure(IllegalStateException("只能重试用户消息"))
        }
        messageDao.updateStatus(messageId, Constants.STATUS_SENDING, null)
        return requestCompletion(message.conversationId, messageId, onPhase)
    }

    /**
     * 请求模型回复。
     *
     * 根据设置选择流式或一次性返回。无论走哪条路径，成功后
     * [userMessageId] 标记为 success，失败则标记 failed 并记录原因，
     * 界面据此提供重试入口。
     */
    private suspend fun requestCompletion(
        conversationId: Long,
        userMessageId: Long,
        onPhase: (SendPhase) -> Unit
    ): Result<Message> {
        var assistantId: Long? = null
        return try {
            onPhase(SendPhase.CONNECTING)
            val settings = settingsProvider.current()
            if (settings.apiKey.isBlank() && settings.imageGeneration.resolved(settings.provider, settings.model, settings.baseUrl) != com.afyzfur.afyzhub.data.image.ImageGenerationMode.WEBUI) {
                error("请先在设置中配置 API Key")
            }
            // 具体协议差异由对应 provider 的客户端处理，此处只关心对话内容。
            val client = clientRegistry.clientFor(settings.provider)
            val context = buildContext(conversationId, userMessageId, settings)
            val turns = context.turns

            // 耗时从发出请求前开始计，包含网络往返与模型生成
            val startedAt = System.currentTimeMillis()
            onPhase(SendPhase.WAITING)

            val imageMode = settings.imageGeneration.resolved(settings.provider, settings.model, settings.baseUrl)
            val outcome = if (imageMode != null) {
                onPhase(SendPhase.GENERATING_IMAGE)
                checkNotNull(imageGenerator) { "生图服务未初始化" }.generate(turns, settings)
            } else if (settings.streamEnabled) {
                // 先占位再逐段填充，界面即可实时看到增量文本。
                val placeholderId = messageDao.insertMessage(
                    MessageEntity(
                        conversationId = conversationId,
                        content = "",
                        role = Constants.ROLE_ASSISTANT,
                        status = Constants.STATUS_SENDING
                    )
                )
                assistantId = placeholderId
                // When application search is enabled, buffer the first model response until we know
                // whether it is a search request. Otherwise speculative text can reach the chat before
                // the actual search-backed answer and cannot be retracted from the visible stream.
                if (settings.webSearchEnabled && settings.provider != AiProvider.GEMINI) {
                    val buffered = StringBuilder()
                    var usage: TokenUsage? = null
                    client.stream(turns, settings).collect { event ->
                        when (event) {
                            is StreamEvent.TextDelta -> buffered.append(event.delta)
                            is StreamEvent.Finished -> usage = mergeTokenUsage(usage, event.usage)
                        }
                    }
                    CompletionResult(buffered.toString(), usage)
                } else {
                    streamCollector.collect(client, turns, settings, messageDao, placeholderId, onPhase)
                }
            } else {
                client.complete(turns, settings)
            }

            var reply = outcome.content
            if (reply.isBlank()) {
                error("模型返回内容为空")
            }

            // 应用层联网搜索：模型请求了搜索则执行, 把结果作为
            // 补充上下文再次请求, 用新回复替换。Gemini 走原生
            // grounding, 不会输出搜索标签, 此块自然跳过
            var searchUsage = mergeTokenUsage(outcome.usage, null)
            val searchQuery = WebSearchService.extractQuery(reply)
            if (imageMode == null && searchQuery != null &&
                settings.webSearchEnabled &&
                settings.provider != AiProvider.GEMINI
            ) {
                onPhase(SendPhase.SEARCHING)
                val rawResults = webSearchService.search(searchQuery, engineId = settings.searchEngine, tavilyApiKey = settings.tavilyApiKey)
                val results = filterSearchResults(searchQuery, rawResults)
                // 结果已拿到，进入读取整理阶段；结果为空时直接跳过
                // BROWSING，让模型按无结果路径兜底回答
                if (results.isNotEmpty()) onPhase(SendPhase.BROWSING)
                // 搜索到的页面以 sources 块附在回复后: UI 解析渲染
                // 为可展开的来源列表, 二轮请求里模型也能看到自己"查过什么"
                val noRelevantResults = results.isEmpty()
                val sourcesBlock = if (results.isEmpty()) "" else "\n" +
                    SEARCH_SOURCES_OPEN + "\n" +
                    results.joinToString("\n") { it.title.replace('\n', ' ') + " :: " + it.url } +
                    "\n" + SEARCH_SOURCES_CLOSE
                // 用户原始问题: 搜索查询词可能比问题窄(模型缩写), 回答必须
                // 覆盖完整需求。从上下文取最后一条 user 轮, retry 路径同样有效。
                val originalQuestion = context.originalQuestion?.let { com.afyzfur.afyzhub.data.image.ChatImages.text(it) }?.ifBlank { searchQuery } ?: searchQuery
                val searchEvent = searchTimelinePrefix(reply)
                val searchedTurns = turns + listOf(
                    // 第二轮请求的 assistant 历史: 保留第一轮原始内容(含搜索
                    // 标签, 代表"我已发起这次搜索"), 并在末尾追加占位说明,
                    // 让模型明确知道搜索已执行、现在该基于结果回答。
                    // 不能剥标签: 剥掉后查询词裸露成正文, 模型会以为上次
                    // 没搜成而在二轮再发一次搜索(重复搜索的根源)。
                    ChatTurn(
                        role = "assistant",
                        content = searchEvent + sourcesBlock
                    ),

                    ChatTurn(
                        role = "user",
                        // 带上用户原始问题: 搜索查询词可能比问题窄(模型缩写),
                        // 回答必须覆盖完整需求而不只是查询词。
                        // 用户问题从上下文取(最后一条 user 轮), retry 路径同样有效。
                        content = "检索日期：" + java.time.LocalDate.now().toString() + "（设备时区 " + java.time.ZoneId.systemDefault().id + "）。\n" +
                            "以下是「" + searchQuery + "」的搜索结果：\n\n" +
                            WebSearchService.formatResults(results) +
                            "\n\n用户的原始问题是：「" + originalQuestion + "」。" +
                            (if (noRelevantResults) {
                                "搜索结果没有找到与所查询地点/问题相关的资料。请明确说明未找到可靠信息；" +
                                    "不要用已有知识补写实时天气、温度或降雨，也不要猜测。"
                            } else {
                                "仅依据下列与查询相关的搜索结果，结合用户原始问题，用中文回答。" +
                                    "资料没有明确提供的实时信息必须说明未能确认，不得根据旧知识推测。"
                            }) +
                            "不要罗列链接、标题或网址列表（来源已由界面单独展示）；" +
                            "也不要再输出任何搜索标签，搜索已完成。"
                    )
                )
                // Preserve the emitted timeline exactly once across the request boundary.
                val timelinePrefix = searchEvent + sourcesBlock + "\n"
                assistantId?.let { messageDao.updateContent(it, timelinePrefix) }
                val secondOutcome = if (settings.streamEnabled) {
                    streamCollector.collect(client, searchedTurns, settings, messageDao, requireNotNull(assistantId) { "Assistant placeholder must exist before streaming" }, onPhase, timelinePrefix)
                } else {
                    client.complete(searchedTurns, settings)
                }
                searchUsage = mergeTokenUsage(searchUsage, secondOutcome.usage)
                reply = if (settings.streamEnabled) secondOutcome.content else timelinePrefix + secondOutcome.content
                if (secondOutcome.content.isBlank()) {
                    error("模型返回内容为空")
                }
            }
            val latencyMs = System.currentTimeMillis() - startedAt
            messageDao.updateStatus(userMessageId, Constants.STATUS_SUCCESS, null)

            val finalId = assistantId?.also {
                messageDao.finalizeAssistantMessage(
                    id = it,
                    content = reply,
                    status = Constants.STATUS_SUCCESS,
                    model = settings.model,
                    promptTokens = searchUsage?.promptTokens,
                    completionTokens = searchUsage?.completionTokens,
                    latencyMs = latencyMs,
                    cachedTokens = searchUsage?.cachedTokens
                )
            } ?: messageDao.insertMessage(
                MessageEntity(
                    conversationId = conversationId,
                    content = reply,
                    role = Constants.ROLE_ASSISTANT,
                    status = Constants.STATUS_SUCCESS,
                    model = settings.model,
                    promptTokens = searchUsage?.promptTokens,
                    completionTokens = searchUsage?.completionTokens,
                    latencyMs = latencyMs,
                    cachedTokens = searchUsage?.cachedTokens
                )
            )
            touchConversation(conversationId)
            Result.success(
                Message(
                    id = finalId,
                    conversationId = conversationId,
                    content = reply,
                    role = Constants.ROLE_ASSISTANT,
                    createdAt = System.currentTimeMillis(),
                    model = settings.model,
                    promptTokens = searchUsage?.promptTokens,
                    completionTokens = searchUsage?.completionTokens,
                    latencyMs = latencyMs,
                    cachedTokens = searchUsage?.cachedTokens
                )
            )
        } catch (e: CancellationException) {
            // 用户主动暂停。与失败不同，已生成的内容要保留——
            // 暂停的本意是"到此为止"，不是"作废重来"。
            //
            // 收尾操作必须放在 NonCancellable 里：当前协程已进入取消状态，
            // 任何挂起的数据库写入会立刻再次抛出取消异常，状态就落不了盘，
            // 消息会永久停在"发送中"。
            withContext(NonCancellable) {
                finalizeCancelled(conversationId, userMessageId, assistantId)
            }
            // 继续向上抛：取消异常不该被吞掉，否则协程框架无法
            // 正确结束这条协程链
            throw e
        } catch (e: Exception) {
            val reason = e.message ?: "发送失败"
            // 流式中断时删除半截的占位回复，避免留下无意义的残片。
            assistantId?.let { messageDao.deleteMessageById(it) }
            messageDao.updateStatus(userMessageId, Constants.STATUS_FAILED, reason)
            Result.failure(e)
        }
    }

    override suspend fun deleteMessage(messageId: Long) {
        messageDao.deleteMessageById(messageId)
    }

    override suspend fun rollbackTo(messageId: Long): List<Message> {
        val message = messageDao.getMessageById(messageId) ?: return emptyList()
        // 先取快照再删。顺序反过来就没得可查了，而快照是撤回的唯一依据
        val removed = messageDao.getMessagesFrom(
            conversationId = message.conversationId,
            createdAt = message.createdAt,
            id = messageId
        ).map { it.toDomain() }
        messageDao.deleteFrom(
            conversationId = message.conversationId,
            createdAt = message.createdAt,
            id = messageId
        )
        touchConversation(message.conversationId)
        return removed
    }

    override suspend fun restoreMessages(messages: List<Message>) {
        if (messages.isEmpty()) return
        // 带原 id 插回，DAO 的冲突策略是替换，因此顺序与元信息都不变
        messages.forEach { messageDao.insertMessage(it.toEntity()) }
        touchConversation(messages.first().conversationId)
    }

    override suspend fun regenerate(
        assistantMessageId: Long,
        onPhase: (SendPhase) -> Unit
    ): Result<Message> {
        val assistant = messageDao.getMessageById(assistantMessageId)
            ?: return Result.failure(IllegalStateException("消息不存在"))
        if (assistant.role != Constants.ROLE_ASSISTANT) {
            return Result.failure(IllegalStateException("只能重新生成助手回复"))
        }

        // 找到这条回复对应的用户提问：同会话中排在它之前的最后一条用户消息
        val history = messageDao.getMessagesOnce(assistant.conversationId)
        val userMessage = history
            .filter { it.role == Constants.ROLE_USER }
            .lastOrNull {
                it.createdAt < assistant.createdAt ||
                    (it.createdAt == assistant.createdAt && it.id < assistant.id)
            }
            ?: return Result.failure(IllegalStateException("找不到对应的提问"))

        // 先删旧回复，否则它会进入新请求的上下文，
        // 模型会看到自己刚说过的话
        messageDao.deleteMessageById(assistantMessageId)
        return requestCompletion(assistant.conversationId, userMessage.id, onPhase)
    }

    override suspend fun settleInterrupted(conversationId: Long) {
        // 先删空占位再归位：顺序反了的话空消息已不是 SENDING，
        // 删除条件就匹配不到，会留下一条空白气泡
        val deleted = messageDao.deleteEmptyMessagesByStatus(
            conversationId,
            Constants.STATUS_SENDING
        )
        val settled = messageDao.settlePendingMessages(
            conversationId = conversationId,
            fromStatus = Constants.STATUS_SENDING,
            toStatus = Constants.STATUS_SUCCESS
        )

        // 只在确实改动过数据时更新时间戳。
        //
        // 无条件 touch 是个严重问题：这个方法在每次打开会话时都会调用，
        // 于是所有会话的 updatedAt 都被刷成当前时间，
        // 抽屉里的时间分组全部塌成「今天」
        if (deleted > 0 || settled > 0) {
            touchConversation(conversationId)
        }
    }

    /**
     * 暂停后的收尾。
     *
     * 用户消息标记成功——它确实发出去了。助手回复若已有内容则保留并
     * 标记成功，使其能进入后续对话的上下文；若一个字都没收到就删掉占位，
     * 留一条空消息没有意义。
     */
    private suspend fun finalizeCancelled(
        conversationId: Long,
        userMessageId: Long,
        assistantId: Long?
    ) {
        messageDao.updateStatus(userMessageId, Constants.STATUS_SUCCESS, null)

        if (assistantId == null) {
            return
        }
        val partial = messageDao.getMessageById(assistantId)?.content.orEmpty()
        if (partial.isBlank()) {
            messageDao.deleteMessageById(assistantId)
        } else {
            messageDao.updateStatus(assistantId, Constants.STATUS_SUCCESS, null)
            touchConversation(conversationId)
        }
    }

    /**
     * 组装多轮上下文。
     *
     * 只取成功的历史消息，外加本次待发送的用户消息，并按
     * [Constants.MAX_CONTEXT_MESSAGES] 保留最近若干条以控制 token 消耗。
     */
    private suspend fun buildContext(
        conversationId: Long,
        currentMessageId: Long,
        settings: AppSettings
    ): ChatPromptContext {
        val history = messageDao.getMessagesOnce(conversationId)
        val currentPosition = history.indexOfFirst { it.id == currentMessageId }
        val throughCurrent = if (currentPosition >= 0) history.take(currentPosition + 1) else history
        val usable = throughCurrent.filter {
            it.id == currentMessageId || it.status == Constants.STATUS_SUCCESS
        }
        val recent = usable.takeLast(Constants.MAX_CONTEXT_MESSAGES)
        val turns = recent.map {
            // 助手历史里的协议标签(web_search/sources)只服务 UI 渲染,
            // 原样传回会诱导模型复读: 上一轮的搜索标签会让模型在
            // 新一轮里模仿着再输出标签, 造成重复搜索/重复回答。
            // 深度清洗: web_search 标签连查询词替换为 [搜索: x],
            // sources 块连同标题::链接整体替换为 [已附搜索来源]。
            // 若只剥标签, 查询词裸露、来源明文残留, 模型会认为
            // 上一轮已有搜索结果, 新一轮不再发搜索标签(搜不到)。
            val c = if (it.role == Constants.ROLE_ASSISTANT) {
                sanitizeHistory(if (settings.imageGeneration.resolved(settings.provider, settings.model, settings.baseUrl) != null) it.content else com.afyzfur.afyzhub.data.image.ChatImages.text(it.content).ifBlank { "[已生成图片]" })
            } else {
                it.content
            }
            ChatTurn(role = it.role, content = c)
        }
        val currentIndex = recent.indexOfFirst { it.id == currentMessageId }
        val firstReply = settings.promptInjectionMode == PromptInjectionMode.FIRST_REPLY &&
            usable.asSequence()
                .takeWhile { it.id != currentMessageId }
                .dropWhile { it.role != Constants.ROLE_USER }
                .none { it.role == Constants.ROLE_ASSISTANT && it.content.isNotBlank() }
        val prompt = applyChatPrompt(turns, currentIndex, firstReply, settings)
        // 联网搜索指令：仅当开关开启且提供商无原生搜索时注入。
        // Gemini 的服务端 grounding 质量更高，保持原生路径
        val searchInstruction = if (
            settings.webSearchEnabled &&
            settings.provider != AiProvider.GEMINI
        ) {
            "当前设备日期：" + java.time.LocalDate.now().toString() +
                "，时区：" + java.time.ZoneId.systemDefault().id + "。今天/明天按此日期理解；搜索资料需核对日期。\n" +
                WebSearchService.instruction()
        } else null
        val thinkingGuidance = if (
            settings.thinkingGuidanceEnabled &&
            !ThinkingEffort.supportsNativeThinking(settings.provider, settings.model)
        ) THINKING_GUIDANCE else null

        val memory = memoryProvider.memoryPrompt()
        val requestedTurns = buildList {
            prompt.system?.let { add(ChatTurn(role = "system", content = it)) }
            if (memory != null) {
                add(ChatTurn(role = "system", content = memory))
            }
            if (searchInstruction != null) {
                add(ChatTurn(role = "system", content = searchInstruction))
            }
            if (thinkingGuidance != null) {
                add(ChatTurn(role = "system", content = thinkingGuidance))
            }
            addAll(prompt.turns)
        }
        return ChatPromptContext(requestedTurns, turns.getOrNull(currentIndex)?.content)
    }

    private suspend fun touchConversation(conversationId: Long) {
        conversationDao.getConversationById(conversationId)?.let { entity ->
            conversationDao.updateConversation(
                entity.copy(updatedAt = System.currentTimeMillis())
            )
        }
    }

    override suspend fun updateSummary(conversationId: Long, summary: String) {
        val trimmed = summary.trim()
        if (trimmed.isEmpty()) return
        conversationDao.updateSummary(conversationId, com.afyzfur.afyzhub.domain.usecase.limitConversationText(trimmed, com.afyzfur.afyzhub.domain.usecase.SUMMARY_MAX_LENGTH))
    }

    override suspend fun getConversationSummary(conversationId: Long): String? =
        conversationDao.getConversationById(conversationId)?.summary?.takeIf { it.isNotBlank() }

    override suspend fun renameConversation(conversationId: Long, title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        // 不刷新 updatedAt：改名不是"对话有了新进展"，此前的实现会把
        // 会话挪进抽屉的「今天」分组，改个错别字就让它跳位
        conversationDao.updateTitle(conversationId, com.afyzfur.afyzhub.domain.usecase.limitConversationText(trimmed, com.afyzfur.afyzhub.domain.usecase.TITLE_MAX_LENGTH))
    }

    override suspend fun setPinned(conversationId: Long, pinned: Boolean) {
        conversationDao.updatePinned(conversationId, pinned)
    }

    override suspend fun setStarred(conversationId: Long, starred: Boolean) {
        conversationDao.updateStarred(conversationId, starred)
    }

    override suspend fun updateNote(conversationId: Long, note: String?) {
        // 空串归一成 null，界面判空只需要认一种形式
        conversationDao.updateNote(conversationId, note?.trim()?.ifBlank { null }?.let {
            com.afyzfur.afyzhub.domain.usecase.limitConversationText(it, com.afyzfur.afyzhub.domain.usecase.SUMMARY_MAX_LENGTH)
        })
    }

    override suspend fun updateGroup(conversationId: Long, group: String) {
        conversationDao.updateGroup(conversationId, group.trim())
    }

    override fun observeGroups(): Flow<List<String>> = conversationDao.getGroups()

    override suspend fun deleteConversation(conversationId: Long) {
        // 直接按 id 删，省掉一次先查后删。消息由外键级联清理
        conversationDao.deleteConversationById(conversationId)
    }

    private fun ConversationEntity.toDomain() = Conversation(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    /** 撤回删除时用：把领域模型还原成实体，保留原 id 以精确插回。 */
    private fun Message.toEntity() = MessageEntity(
        id = id,
        conversationId = conversationId,
        content = content,
        role = role,
        status = status,
        errorMessage = errorMessage,
        createdAt = createdAt,
        model = model,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        latencyMs = latencyMs,
        cachedTokens = cachedTokens
    )

    private fun MessageEntity.toDomain() = Message(
        id = id,
        conversationId = conversationId,
        content = content,
        role = role,
        status = status,
        errorMessage = errorMessage,
        createdAt = createdAt,
        model = model,
        promptTokens = promptTokens,
        completionTokens = completionTokens,
        latencyMs = latencyMs,
        cachedTokens = cachedTokens
    )

    private companion object {
        private const val THINKING_GUIDANCE = "请在回答前审慎分析问题、检查前提并考虑重要边界情况；只输出结论与必要的简要说明，不输出隐藏的逐步思维过程。"
    }
}
