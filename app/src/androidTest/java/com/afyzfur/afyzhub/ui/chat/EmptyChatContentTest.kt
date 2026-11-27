package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.unit.sp
import org.junit.Rule
import org.junit.Test

class EmptyChatContentTest {
    @get:Rule val compose = createComposeRule()

    private fun layout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test fun oneMemoryAwareGreetingHasNoClickAndCompactTypography() {
        compose.setContent {
            MaterialTheme {
                EmptyChatContent(
                    prompts = listOf("你今天最想做什么？", "最近有什么事让你开心？", "最近在忙些什么？"),
                    memoryTopics = listOf("喜欢猫咪陪伴")
                )
            }
        }
        compose.onNodeWithText("最近有什么事让你开心？").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("你今天最想做什么？").assertDoesNotExist()
        compose.onNodeWithText("最近在忙些什么？").assertDoesNotExist()
        compose.onNodeWithText("喜欢猫咪陪伴").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        val time = layout("time-greeting").layoutInput.style
        val question = layout("daily-greeting").layoutInput.style
        assertTrue(time.fontSize.value <= 24f)
        assertEquals(22.sp, question.fontSize)
        assertEquals(32.sp, question.lineHeight)
        assertTrue(question.fontSize.value <= time.fontSize.value)
        assertEquals(time.color, question.color)
    }

    @Test fun fixedCustomGreetingShowsOnlyFirstEntryAndNoButtons() {
        compose.setContent {
            MaterialTheme {
                EmptyChatContent(prompts = listOf("今天也要开心呀", "不应出现"), shufflePrompts = false)
            }
        }
        compose.onNodeWithText("今天也要开心呀").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText("不应出现").assertDoesNotExist()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test fun emptyConfiguredListKeepsOnlyTimeGreeting() {
        compose.setContent { MaterialTheme { EmptyChatContent(prompts = emptyList()) } }
        compose.onNodeWithTag("time-greeting").assertIsDisplayed()
        compose.onNodeWithTag("daily-greeting").assertDoesNotExist()
    }
}
