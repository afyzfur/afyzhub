package com.afyzfur.afyzhub.domain.model

import kotlinx.serialization.Serializable

/**
 * 一组命名的 API 配置。
 *
 * 此前每个提供商只能存一份 Key / 地址 / 模型，同一家有多个 Key
 * （不同额度、不同中转、测试与生产）时只能来回覆盖。现在改为
 * 可以建任意多组，每组自带名称与分组，互不影响。
 *
 * [id] 由创建时生成且不再变化：名称允许重复也允许改，用它做标识
 * 会让「当前选中哪一组」在改名后失效。
 */
@Serializable
data class ApiProfile(
    val id: String,
    /** 用户可见的名称，如「主号」「中转-便宜」 */
    val name: String,
    /** 用于归类的分组名，空串表示未分组 */
    val group: String = "",
    val providerId: String = AiProvider.DEFAULT.id,
    val apiKey: String = "",
    val baseUrl: String = "",
    val model: String = "",
    /**
     * 该组的系统提示词。
     *
     * 按配置组而非全局：不同的 Key 可能对应不同的产品形态
     * （工作助手 / 日常闲聊），提示词跟着组走，切换组即切换人设。
     * 空串表示该组不注入。
     */
    val systemPrompt: String = "",
    val promptsEnabled: Boolean = true,
    val promptGroups: List<PromptGroup> = emptyList(),
    val activePromptId: String = "",
    /** 高级提示词分区：开场白与聊天设定。 */
    val openingPrompt: String = "",
    val chatSettingsPrompt: String = "",
    /** 该组上次拉取到的模型列表，避免每次重进都要重新获取 */
    val cachedModels: List<String> = emptyList(),
    /** 用户筛选的模型，空表示未筛选（显示全部）*/
    val selectedModels: List<String> = emptyList(),
    /** 旧配置缺失此字段时，由 SettingsRepository 按旧全局偏好补齐。 */
    val streamEnabled: Boolean? = null
) {
    val availablePrompts: List<PromptGroup>
        get() {
            if (promptGroups.isEmpty()) return listOf(PromptGroup(
                id = "default", name = "默认预设", role = systemPrompt, opening = openingPrompt, chat = chatSettingsPrompt
            ))
            // 保留原 ID 的首次出现。重复或空白 ID 也须能独立选择、编辑和删除。
            // 同一份数据在界面和写入事务中分别解码，修复 ID 不能每次随机生成。
            val used = mutableSetOf<String>()
            if (promptGroups.all { it.id.isNotBlank() && used.add(it.id) }) return promptGroups
            used.clear()
            val reserved = promptGroups.mapTo(mutableSetOf()) { it.id }
            return promptGroups.mapIndexed { index, prompt ->
                if (prompt.id.isNotBlank() && used.add(prompt.id)) prompt else {
                    var replacement = "preset-$index"
                    while (!reserved.add(replacement)) replacement += "-"
                    prompt.copy(id = replacement)
                }
            }
        }
    val activePrompt: PromptGroup
        get() = availablePrompts.let { presets -> presets.firstOrNull { it.id == activePromptId } ?: presets.first() }
    // 旧版本只有 API 级开关，未单独设置的预设沿用原值。
    val effectivePromptsEnabled: Boolean get() = activePrompt.enabled ?: promptsEnabled
    val effectiveSystemPrompt: String
        get() = if (!effectivePromptsEnabled) "" else activePrompt.run {
            listOf(role, chat).filter { it.isNotBlank() }.joinToString("\n\n")
        }
    val effectivePromptInjectionMode: PromptInjectionMode
        get() = if (effectivePromptsEnabled) activePrompt.injectionMode else PromptInjectionMode.SYSTEM
    val effectiveNaturalStyle: Boolean
        get() = effectivePromptsEnabled && activePrompt.naturalStyle
    val effectiveOpening: String
        get() = if (effectivePromptsEnabled) activePrompt.opening else ""
    fun editPrompt(groupId: String, edit: (PromptGroup) -> PromptGroup): ApiProfile {
        val presets = availablePrompts
        val index = presets.indexOfFirst { it.id == groupId }
        if (index < 0) return this
        val updated = edit(presets[index])
        return copy(promptGroups = presets.toMutableList().apply { this[index] = updated })
    }

    fun editActivePrompt(edit: (PromptGroup) -> PromptGroup): ApiProfile {
        val selected = activePrompt.id
        return editPrompt(selected, edit).copy(activePromptId = selected)
    }
    /** 获取应该显示的模型列表 */
    val effectiveSelectedModels: List<String>
        get() = if (selectedModels.isEmpty()) cachedModels else selectedModels.filter { it in cachedModels }

    val provider: AiProvider get() = AiProvider.fromId(providerId)

    /** 名称为空时给一个可读的兜底，避免列表里出现空白行 */
    val displayName: String
        get() = name.ifBlank { provider.displayName }

    /** 地址留空时用提供商默认值，与旧逻辑一致 */
    val effectiveBaseUrl: String
        get() = baseUrl.ifBlank { provider.defaultBaseUrl }

    /** 模型留空时用提供商兜底模型 */
    val effectiveModel: String
        get() = model.ifBlank { provider.fallbackModel }
}

/**
 * 全部 API 配置组与当前选中项。
 *
 * [activeId] 可能指向已删除的组（并发或异常情况），因此取值统一
 * 走 [active]，它在找不到时退回第一组而非返回 null——界面上
 * 永远有一组是生效的，不需要处理"未选中"这个额外状态。
 */
@Serializable
data class ApiProfileStore(
    val profiles: List<ApiProfile> = emptyList(),
    val activeId: String = ""
) {
    val active: ApiProfile?
        get() = profiles.firstOrNull { it.id == activeId } ?: profiles.firstOrNull()

    /** 按分组归类，保持组内原有顺序。未分组的排在最后 */
    fun grouped(): List<Pair<String, List<ApiProfile>>> {
        val byGroup = profiles.groupBy { it.group }
        val named = byGroup.filterKeys { it.isNotBlank() }
            .toList()
            .sortedBy { it.first }
        val ungrouped = byGroup[""].orEmpty()
        return if (ungrouped.isEmpty()) named else named + ("" to ungrouped)
    }
}

@Serializable
enum class PromptInjectionMode {
    SYSTEM,
    CURRENT_MESSAGE,
    FIRST_REPLY
}

@Serializable
data class PromptGroup(
    val id: String,
    val name: String,
    val role: String = "",
    val opening: String = "",
    val chat: String = "",
    val importedCardJson: String = "",
    val injectionMode: PromptInjectionMode = PromptInjectionMode.SYSTEM,
    val naturalStyle: Boolean = true,
    val enabled: Boolean? = null
)
