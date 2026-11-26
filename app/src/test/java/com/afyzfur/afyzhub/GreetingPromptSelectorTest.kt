package com.afyzfur.afyzhub

import com.afyzfur.afyzhub.data.settings.DefaultQuickPrompts
import com.afyzfur.afyzhub.ui.chat.selectGreetingPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Test

class GreetingPromptSelectorTest {
    @Test fun defaultsProvideSixteenDistinctDailyQuestions() {
        assertEquals(16, DefaultQuickPrompts.size)
        assertEquals(DefaultQuickPrompts.size, DefaultQuickPrompts.distinct().size)
        assertEquals("今天过得怎么样？", DefaultQuickPrompts.first())
    }

    @Test fun workMemoryPrefersConfiguredWorkRelatedQuestionWithoutRewritingIt() {
        val prompts = listOf("今天过得怎么样？", "最近在忙些什么？", "最近有什么期待的事？")
        assertEquals("最近在忙些什么？", selectGreetingPrompt(prompts, listOf("最近在准备一个工作项目"), 0))
    }

    @Test fun unrelatedMemoryUsesConfiguredPromptsAndRotatesByDay() {
        val prompts = listOf("问候甲", "问候乙")
        assertEquals("问候甲", selectGreetingPrompt(prompts, listOf("喜爱古典音乐"), 0))
        assertEquals("问候乙", selectGreetingPrompt(prompts, listOf("喜爱古典音乐"), 1))
    }

    @Test fun emptyCustomListStaysEmpty() {
        assertNull(selectGreetingPrompt(emptyList(), listOf("项目"), 0))
    }

    @Test fun userDefinedQuestionsAreReturnedExactlyAsConfigured() {
        val custom = listOf("你今天最想做什么？")
        assertEquals(custom.single(), selectGreetingPrompt(custom, emptyList(), 0))
    }
}
