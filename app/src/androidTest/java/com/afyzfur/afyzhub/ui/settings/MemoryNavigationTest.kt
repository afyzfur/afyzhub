package com.afyzfur.afyzhub.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.afyzfur.afyzhub.MainActivity
import com.afyzhub.chat.R
import org.junit.Rule
import org.junit.Test

class MemoryNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun settingsCanOpenMemoryAndReturn() {
        val menu = compose.activity.getString(R.string.ui_0bb4ba2d2e46)
        val settings = compose.activity.getString(R.string.ui_7debf9cb0372)
        val memory = compose.activity.getString(R.string.memory_title)
        val intro = compose.activity.getString(R.string.memory_intro_title)
        val back = compose.activity.getString(R.string.ui_11d024154013)

        compose.waitUntil(timeoutMillis = 15_000) { compose.activity.startupTransitionFinished }
        compose.onNodeWithContentDescription(menu).assertIsDisplayed().performClick()
        compose.onNodeWithContentDescription(settings).assertIsDisplayed().performClick()
        compose.onNodeWithText(memory).performScrollTo().performClick()
        compose.onNodeWithText(intro).assertIsDisplayed()
        compose.onNodeWithContentDescription(back).performClick()
        compose.onNodeWithText(settings).assertIsDisplayed()
    }
}
