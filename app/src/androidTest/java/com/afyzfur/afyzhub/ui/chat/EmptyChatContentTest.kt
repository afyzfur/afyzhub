package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EmptyChatContentTest {
    @get:Rule val compose = createComposeRule()

    @Test fun showsExactlyOneNonClickableMemoryAwareGreetingAtGreetingTypography() {
        val customPrompts = listOf("你今天最想做什么？", "最近有什么事让你开心？", "最近在忙些什么？")
        compose.setContent {
            MaterialTheme {
                EmptyChatContent(
                    prompts = customPrompts,
                    memoryTopics = listOf("喜欢猫咪陪伴")
                )
            }
        }

        compose.onNodeWithText("最近有什么事让你开心？").assertIsDisplayed()
        compose.onNodeWithText("你今天最想做什么？").assertDoesNotExist()
        compose.onNodeWithText("最近在忙些什么？").assertDoesNotExist()
        compose.onNodeWithText("喜欢猫咪陪伴").assertDoesNotExist()
        compose.onNodeWithText("最近有什么事让你开心？").assertHasNoClickAction()

        val greeting = compose.onNodeWithText(greetingForCurrentHour())
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
        val personalized = compose.onNodeWithText("最近有什么事让你开心？")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
        compose.runOnIdle {
            assertEquals(greeting.single().style.fontSize, personalized.single().style.fontSize)
            assertEquals(greeting.single().style.fontWeight, personalized.single().style.fontWeight)
            assertEquals(greeting.single().style.color, personalized.single().style.color)
        }
    }

    private fun greetingForCurrentHour(): String = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
        in 5..10 -> androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.afyzhub.chat.R.string.ui_e548bb9ff768)
        in 11..13 -> androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.afyzhub.chat.R.string.ui_73873269282e)
        in 14..17 -> androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.afyzhub.chat.R.string.ui_38fbe77e8438)
        in 18..22 -> androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.afyzhub.chat.R.string.ui_509f35e0ee20)
        else -> androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getString(com.afyzhub.chat.R.string.ui_4759e7511ccb)
    }
}
