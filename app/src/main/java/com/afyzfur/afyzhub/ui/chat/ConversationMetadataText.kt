package com.afyzfur.afyzhub.ui.chat

import com.afyzfur.afyzhub.domain.model.Message
import com.afyzfur.afyzhub.domain.model.parseThinking
import com.afyzfur.afyzhub.domain.model.stripSearchSources

/** Bounded first + recent context. Preset openings, failed messages and reasoning are excluded. */
internal fun conversationMetadataText(messages: List<Message>): String {
    val firstUser = messages.indexOfFirst { it.isFromUser }
    if (firstUser < 0) return ""
    val lines = messages.drop(firstUser).filterNot { it.isFailed || it.isSending }.mapNotNull { message ->
        val text = if (message.isFromUser) message.content else stripSearchSources(parseThinking(message.content).answer)
        com.afyzfur.afyzhub.data.image.ChatImages.text(text).takeIf { it.isNotBlank() }?.let {
            (if (message.isFromUser) "用户：" else "助手：") + it.take(2000)
        }
    }
    val full = lines.joinToString("\n\n")
    return if (full.length <= 14000) full else full.take(4000) + "\n…（中间省略）…\n" + full.takeLast(9900)
}