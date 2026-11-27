package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    memoryTopics: List<String> = emptyList(),
    modifier: Modifier = Modifier
) {
    val dayRotation = remember { (System.currentTimeMillis() / MILLIS_PER_DAY).toInt() }
    val greetingText = remember { greeting() }
    val greetingPrompt = remember(prompts, memoryTopics, dayRotation) {
        selectGreetingPrompt(prompts, memoryTopics, dayRotation)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Keep the two lines visually paired; both use the same typography and color.
        Spacer(Modifier.weight(0.4f))
        GreetingText(text = greetingText)
        greetingPrompt?.let { prompt ->
            Spacer(Modifier.height(8.dp))
            GreetingText(text = prompt)
        }
        Spacer(Modifier.weight(0.6f))
    }
}

/**
 * 常用提示词 chip。
 *
 * 用 FlowRow 折行堆叠而非横向滚动：横滚时首尾 chip 被裁切成半截，
 * 既不知道有多少条也不知道该往哪滑；折行则全部可见。
 *
 * 内容来自用户配置（设置页可编辑），非 AI 生成。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromptRow(
    prompts: List<String>,
    onPromptClick: (String) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        prompts.forEach { prompt ->
            Surface(
                shape = AppShapeTokens.Pill,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                // 涟漪要跟随胶囊形状，必须走 Surface 的 onClick
                onClick = { onPromptClick(prompt) }
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun GreetingText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium),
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

// 提示词默认值已移至 data/settings/UiPreferences.kt 的 DefaultQuickPrompts，
// 由设置页管理，此处不再硬编码。
