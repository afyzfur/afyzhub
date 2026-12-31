package com.afyzfur.afyzhub.data.repository

import com.afyzfur.afyzhub.data.local.dao.MessageDao
import com.afyzfur.afyzhub.data.remote.provider.ChatClient
import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.remote.provider.CompletionResult
import com.afyzfur.afyzhub.data.remote.provider.StreamEvent
import com.afyzfur.afyzhub.data.remote.provider.TokenUsage
import com.afyzfur.afyzhub.data.remote.provider.mergeTokenUsage
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.SendPhase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 首段立即写入，后续合并同一刷新周期的增量；不在网络完成后逐字回放。 */
internal class ChatStreamCollector {
    suspend fun collect(
        client: ChatClient,
        turns: List<ChatTurn>,
        settings: AppSettings,
        messageDao: MessageDao,
        placeholderId: Long,
        onPhase: (SendPhase) -> Unit,
        initialContent: String = ""
    ): CompletionResult = coroutineScope {
        val builder = StringBuilder(initialContent)
        val watchSearch = initialContent.isEmpty() && settings.webSearchEnabled && settings.provider != AiProvider.GEMINI
        var searching = false
        var usage: TokenUsage? = null
        var lastWritten = initialContent.length
        val lock = Any()

        // 只保留可能跨包的协议标记。识别到搜索指令后，交给仓库用真实搜索时间线替换草稿。
        fun snapshot(): String? = synchronized(lock) {
            if (searching || builder.length == lastWritten) return@synchronized null
            val end = visibleEnd(builder)
            if (end <= lastWritten) null else builder.substring(0, end)
        }

        suspend fun publish() {
            val value = snapshot() ?: return
            messageDao.updateContent(placeholderId, value)
            lastWritten = value.length
        }

        val updates = Channel<Unit>(Channel.CONFLATED)
        val writer = launch {
            for (update in updates) {
                delay(33)
                publish()
            }
        }
        var receiving = false
        try {
            client.stream(turns, settings).collect events@{ event ->
                when (event) {
                    is StreamEvent.TextDelta -> {
                        if (event.delta.isEmpty()) return@events
                        synchronized(lock) {
                            val start = (builder.length - SEARCH_OPEN.length + 1).coerceAtLeast(0)
                            builder.append(event.delta)
                            if (watchSearch && !searching && builder.indexOf(SEARCH_OPEN, start, ignoreCase = true) >= 0) {
                                searching = true
                            }
                        }
                        if (!receiving) {
                            publish()
                            if (lastWritten > initialContent.length) {
                                receiving = true
                                onPhase(SendPhase.RECEIVING)
                            }
                        } else if (!searching) {
                            updates.trySend(Unit)
                        }
                    }
                    is StreamEvent.Finished -> usage = mergeTokenUsage(usage, event.usage)
                }
            }
        } finally {
            // 同一时刻只有一个写入者；停止时也落下最后一批有效增量。
            withContext(NonCancellable) {
                updates.close()
                writer.cancelAndJoin()
                publish()
            }
        }
        CompletionResult(builder.toString(), usage)
    }
}

private const val SEARCH_OPEN = "<web_search"
private val markers = listOf("<think>", "</think>", "<web_search>", "</web_search>", "<sources>", "</sources>")

private fun visibleEnd(text: StringBuilder): Int {
    val start = text.lastIndexOf('<')
    if (start >= 0 && text.length - start < 14) {
        val suffix = text.substring(start)
        if (markers.any { suffix.length < it.length && it.startsWith(suffix, ignoreCase = true) }) return start
    }
    return safeRevealBoundary(text, text.length)
}

internal fun safeRevealBoundary(text: CharSequence, requested: Int): Int {
    val cut = requested.coerceIn(0, text.length)
    return if (cut > 0 && text[cut - 1].isHighSurrogate() &&
        (cut == text.length || text[cut].isLowSurrogate())) cut - 1 else cut
}
