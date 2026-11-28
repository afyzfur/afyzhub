package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

    @Test fun oneMemoryAwareGreetingUsesSoftSansBlackWithoutSynthesis() {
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
        assertEquals(26.sp, time.fontSize)
        assertEquals(34.sp, question.fontSize)
        assertEquals(46.sp, question.lineHeight)
        assertTrue(question.fontSize.value > time.fontSize.value)
        assertTrue(time.fontWeight?.weight == 900)
        assertTrue(time.fontFamily is androidx.compose.ui.text.font.FontListFontFamily)
        assertTrue(question.fontWeight?.weight == 900)
        assertTrue(question.fontFamily == time.fontFamily)
        val face = (question.fontFamily as androidx.compose.ui.text.font.FontListFontFamily).fonts.single()
        assertEquals(androidx.compose.ui.text.font.FontWeight.Black, face.weight)
        assertEquals(com.afyzhub.chat.R.font.greeting_soft_sans_black, (face as androidx.compose.ui.text.font.ResourceFont).resId)
        assertEquals(androidx.compose.ui.text.font.FontSynthesis.None, question.fontSynthesis)
        assertEquals(androidx.compose.ui.text.font.FontSynthesis.None, time.fontSynthesis)
        assertEquals(time.color.copy(alpha = 1f), question.color)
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

    @Test fun photoGreetingUsesReadableForegroundAndRestrainedShadow() {
        compose.setContent {
            MaterialTheme {
                EmptyChatContent(prompts = listOf("今天过得怎么样？"), hasBackgroundImage = true)
            }
        }
        val title = layout("time-greeting").layoutInput.style
        val sentence = layout("daily-greeting").layoutInput.style
        assertEquals(Color.White, sentence.color)
        assertTrue(title.fontSize.value < sentence.fontSize.value)
        assertTrue(sentence.shadow != null)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        val upper = compose.onNodeWithTag("time-greeting").fetchSemanticsNode().boundsInRoot
        val lower = compose.onNodeWithTag("daily-greeting").fetchSemanticsNode().boundsInRoot
        assertTrue(lower.top >= upper.bottom)
        assertEquals(upper.left, lower.left, 1f)
        assertEquals(upper.right, lower.right, 1f)
    }

    @Test fun narrowLargeFontGreetingWrapsWithoutClippingOrButtons() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                MaterialTheme {
                    Box(Modifier.width(280.dp).height(440.dp)) {
                        EmptyChatContent(prompts = listOf("愿你今天也能找到属于自己的小小快乐"), hasBackgroundImage = true)
                    }
                }
            }
        }
        compose.onNodeWithTag("daily-greeting").performScrollTo().assertIsDisplayed().assertHasNoClickAction()
        val result = layout("daily-greeting")
        assertTrue(result.lineCount > 1)
        assertTrue(!result.hasVisualOverflow)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }
}
