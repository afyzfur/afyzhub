package com.afyzfur.afyzhub.ui.chat

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class EmptyChatContentTest {
    @get:Rule val compose = createComposeRule()

    @Test fun greetingQuestionUsesMemoryTopicLocallyAndRemainsClickable() {
        val sentPrompts = mutableStateListOf<String>()
        val customPrompts = listOf("今天过得怎么样？", "最近有什么事让你开心？", "最近在忙些什么？")

        compose.setContent {
            MaterialTheme {
                EmptyChatContent(
                    prompts = customPrompts,
                    shufflePrompts = false,
                    memoryTopics = listOf("喜欢猫咪陪伴"),
                    onPromptClick = sentPrompts::add
                )
            }
        }

        compose.onNodeWithText("最近有什么事让你开心？").assertExists().performClick()
        compose.onNodeWithText("喜欢猫咪陪伴").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf("最近有什么事让你开心？"), sentPrompts) }
    }

    @Test fun customGreetingQuestionIsShownWithoutMemoryAndCanBeSelected() {
        val sentPrompts = mutableStateListOf<String>()
        compose.setContent {
            MaterialTheme {
                EmptyChatContent(
                    prompts = listOf("你今天最想做什么？", "另一个开场"),
                    shufflePrompts = false,
                    onPromptClick = sentPrompts::add
                )
            }
        }

        compose.onNodeWithText("你今天最想做什么？").assertExists().performClick()
        compose.runOnIdle { assertEquals(listOf("你今天最想做什么？"), sentPrompts) }
    }
}
