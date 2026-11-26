package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.QUICK_PROMPT_DISPLAY_COUNT
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import java.util.Calendar
import kotlin.random.Random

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
    shufflePrompts: Boolean,
    memoryTopics: List<String> = emptyList(),
    onPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Time and selection stay stable while the composer recomposes on each keystroke.
    val dayRotation = remember { (System.currentTimeMillis() / MILLIS_PER_DAY).toInt() }
    val greetingText = remember { greeting() }

    // Keep the greeting and chips stable while the composer recomposes on every keystroke.
    val greetingPrompt = remember(prompts, memoryTopics, greetingText) {
        selectGreetingPrompt(
            prompts = prompts,
            memoryTopics = memoryTopics,
            rotation = dayRotation
        )
    }
    val shownPrompts = remember(prompts, shufflePrompts, greetingPrompt) {
        val remaining = prompts.filterNot { it == greetingPrompt }
        val rest = if (shufflePrompts) {
            remaining.shuffled(Random(dayRotation.toLong() + prompts.hashCode()))
        } else {
            remaining
        }
        buildList {
            greetingPrompt?.let(::add)
            addAll(rest.take(QUICK_PROMPT_DISPLAY_COUNT - size))
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 上下 0.4 : 0.6 分配，使问候语落在视觉重心而非正中
        Spacer(Modifier.weight(0.4f))

        // displaySmall 而非 headlineSmall：首屏大面积留白，
        // 问候语是唯一的主体元素，需要足够体量撑住版面。
        // 字重提到 Medium——displaySmall 默认 Normal，三个汉字在 34sp 下显得偏轻
        Text(
            text = greetingText,
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )

        greetingPrompt?.let { prompt ->
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = AppShapeTokens.Pill,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                onClick = { onPromptClick(prompt) }
            ) {
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                )
            }
        }

        val secondaryPrompts = shownPrompts.filterNot { it == greetingPrompt }
        if (secondaryPrompts.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            PromptRow(prompts = secondaryPrompts, onPromptClick = onPromptClick)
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
