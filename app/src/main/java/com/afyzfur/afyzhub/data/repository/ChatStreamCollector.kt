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
        initialContent: String = "",
        deferTail: (String) -> Unit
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

        var lastPublishNanos = 0L
        suspend fun publish() {
            val value = snapshot() ?: return
            messageDao.updateContent(placeholderId, value)
            lastWritten = value.length
            lastPublishNanos = System.nanoTime()
        }

        val updates = Channel<Unit>(Channel.CONFLATED)
        // Coalesce frequent arrivals, but don't make an isolated slow delta wait for a whole tick.
        val writer = launch {
            for (update in updates) {
                val elapsedMs = (System.nanoTime() - lastPublishNanos) / 1_000_000L
                if (elapsedMs < 64L) delay(64L - elapsedMs)
                updates.tryReceive() // snapshot includes all deltas received during the wait
                publish()
            }
        }
        var receiving = false
        var finished = false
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
            finished=true
        } finally {
            // Failures and cancellation must flush even without a later commit.
            withContext(NonCancellable) {
                updates.close()
                writer.cancelAndJoin()
                if(finished) snapshot()?.let(deferTail) else publish()
            }
        }
        CompletionResult(builder.toString(), usage)
    }
}

private const val SEARCH_OPEN = "<web_search"
private val markers = listOf("<think>", "</think>", "<web_search>", "</web_search>", "<sources>", "</sources>")

private fun visibleEnd(text: StringBuilder): Int {
    val start = (text.length - 14).coerceAtLeast(0)
    for (i in text.lastIndex downTo start) {
        if (text[i] != '<') continue
        val suffix = text.substring(i)
        if (markers.any { suffix.length < it.length && it.startsWith(suffix, ignoreCase = true) }) return i
        break
    }
    return safeRevealBoundary(text, text.length)
}

internal fun safeRevealBoundary(text: CharSequence, requested: Int): Int {
    val cut = requested.coerceIn(0, text.length)
    return if (cut > 0 && text[cut - 1].isHighSurrogate() &&
        (cut == text.length || text[cut].isLowSurrogate())) cut - 1 else cut
}

/** Shrink the remaining frame budget as a burst drains. Keep small deltas immediate. */
internal fun nextRevealEnd(text: String, shown: Int, frames: Int): Int {
    val remaining = text.length - shown
    if (remaining <= 4 || frames <= 1) return safeRevealBoundary(text, text.length)
    val step = maxOf(3, (remaining + frames - 1) / frames)
    var end = shown + step
    // Do not introduce transient Markdown (e.g. *italic* in the middle of
    // **bold**) or paint half a code fence when the rest is already buffered.
    val marker = text[end - 1]
    if (marker in "*`~#") {
        while (end < text.length && text[end] == marker) end++
        if (end < text.length && text[end] == ' ') end++
    }
    val link = (shown until end).firstOrNull { text.startsWith("](", it) }
    if (link != null) {
        val close = text.indexOf(')', link + 2)
        if (close >= end && text.indexOf('\n', link) !in link..close) end = close + 1
    }
    return safeRevealBoundary(text, end)
}
