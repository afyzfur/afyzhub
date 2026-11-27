package com.afyzfur.afyzhub.ui.chat

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.util.Calendar

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

/**
 * 空会话首屏。
 *
 * 设计取舍见 docs/ui-redesign.md 4.3：
 * - 不完全空白（原实现只有一行灰字"发送一条消息开始对话"，显得未完成）
 * - 也不做能力介绍卡片或 AI 生成的建议。生成建议需要额外请求，
 *   耗时耗 token，且新会话缺乏上下文，产出质量低
 * - 问候语置于垂直方向约 40% 处而非正中。正中会让下方留白显得空洞
 */
@Composable
fun EmptyChatContent(
    prompts: List<String>,
    shufflePrompts: Boolean = true,
    memoryTopics: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val dayRotation = remember { (System.currentTimeMillis() / MILLIS_PER_DAY).toInt() }
    val greetingText = remember { greeting() }
    val greetingPrompt = remember(prompts, memoryTopics, dayRotation, shufflePrompts) {
        selectGreetingPrompt(prompts, memoryTopics, if (shufflePrompts) dayRotation else 0)
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.38f))
            GreetingText(
                text = greetingText, tag = "time-greeting",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium)
            )
            greetingPrompt?.let { prompt ->
                Spacer(Modifier.height(12.dp))
                GreetingText(
                    text = prompt, tag = "daily-greeting",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.Normal
                    )
                )
            }
            Spacer(Modifier.weight(0.62f))
        }
    }
}

// Plain text only: no buttons or full-width oversized headlines.

@Composable
private fun GreetingText(text: String, tag: String, style: TextStyle) {
    Text(
        text = text,
        modifier = Modifier.widthIn(max = 320.dp).fillMaxWidth().testTag(tag),
        style = style,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
    )
}

/** 按当前时段返回问候语 */
private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..10 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_e548bb9ff768)
        in 11..13 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_73873269282e)
        in 14..17 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_38fbe77e8438)
        in 18..22 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_509f35e0ee20)
        else -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4759e7511ccb)
    }
}

// 问候词默认值已移至 data/settings/UiPreferences.kt 的 DefaultQuickPrompts，
// 由设置页管理，此处不再硬编码。
