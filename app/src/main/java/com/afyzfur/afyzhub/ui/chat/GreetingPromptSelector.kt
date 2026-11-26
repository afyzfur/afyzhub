package com.afyzfur.afyzhub.ui.chat

private data class TopicRule(
    val memoryTerms: List<String>,
    val promptTerms: List<String>
)

private val topicRules = listOf(
    TopicRule(listOf("工作", "上班", "项目", "职业", "同事"), listOf("忙些什么", "计划", "帮你做点什么")),
    TopicRule(listOf("学习", "考试", "课程", "学校", "读书"), listOf("新东西", "计划", "书或剧")),
    TopicRule(listOf("音乐", "歌曲", "乐队", "演唱会"), listOf("好听的歌", "新鲜事")),
    TopicRule(listOf("电影", "剧", "电视剧", "动漫"), listOf("书或剧", "新鲜事")),
    TopicRule(listOf("旅行", "旅游", "出行", "城市"), listOf("计划", "期待的事", "新鲜事")),
    TopicRule(listOf("运动", "健身", "跑步", "瑜伽"), listOf("休息得", "新东西", "开心")),
    TopicRule(listOf("宠物", "猫", "狗"), listOf("开心", "新鲜事", "分享吗")),
    TopicRule(listOf("做饭", "烘焙", "料理"), listOf("新鲜事", "尝试", "分享吗")),
    TopicRule(listOf("画画", "绘画", "摄影", "手工"), listOf("新东西", "新鲜事", "分享吗")),
    TopicRule(listOf("睡眠", "休息", "压力", "焦虑"), listOf("休息得", "烦心事", "开心"))
)

/** Selects a configured question locally; raw memory text is never interpolated into UI copy. */
internal fun selectGreetingPrompt(
    prompts: List<String>,
    memoryTopics: List<String>,
    rotation: Int
): String? {
    if (prompts.isEmpty()) return null
    val memories = memoryTopics.map { it.lowercase() }
    val applicableRules = topicRules.filter { rule ->
        memories.any { topic -> rule.memoryTerms.any(topic::contains) }
    }
    val relevant = prompts.filter { prompt ->
        applicableRules.any { rule -> rule.promptTerms.any(prompt::contains) }
    }
    val candidates = relevant.ifEmpty { prompts }
    return candidates[Math.floorMod(rotation, candidates.size)]
}
