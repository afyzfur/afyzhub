package com.afyzfur.afyzhub.data.repository

import com.afyzfur.afyzhub.data.remote.provider.ChatTurn
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.domain.model.PromptInjectionMode

internal data class ChatPromptContext(val turns: List<ChatTurn>, val originalQuestion: String?)
internal data class ChatPrompt(val system: String?, val turns: List<ChatTurn>)

/** Only changes the outgoing payload. Persisted conversation and the original search question stay intact. */
internal fun applyChatPrompt(
    turns: List<ChatTurn>,
    currentIndex: Int,
    firstReply: Boolean,
    settings: AppSettings
): ChatPrompt {
    val text = settings.systemPrompt.trim()
    if (text.isEmpty()) return ChatPrompt(null, turns)
    val instruction = if (settings.naturalPromptStyle) {
        "$text\n\n把设定自然地体现在措辞和反应里，不要逐条复述。先回应用户此刻的问题，" +
            "按情境决定篇幅；不确定时坦诚说明，需要时再追问。"
    } else text
    return when (settings.promptInjectionMode) {
        PromptInjectionMode.SYSTEM -> ChatPrompt(instruction, turns)
        PromptInjectionMode.FIRST_REPLY -> ChatPrompt(instruction.takeIf { firstReply }, turns)
        PromptInjectionMode.CURRENT_MESSAGE -> {
            val requestTurns = turns.mapIndexed { index, turn ->
                if (index == currentIndex && turn.role == "user") {
                    turn.copy(content = "对话参考：\n$instruction\n\n用户消息：\n${turn.content}")
                } else turn
            }
            ChatPrompt(null, requestTurns)
        }
    }
}
