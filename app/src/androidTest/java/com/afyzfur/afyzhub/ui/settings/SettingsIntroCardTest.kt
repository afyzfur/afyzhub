package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsIntroCardTest {
    @get:Rule val compose = createComposeRule()

    private fun checkLayout(dark: Boolean) {
        var clicked = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.8f)) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                    Column(Modifier.width(280.dp).verticalScroll(rememberScrollState())) {
                        SettingsIntroAccent.entries.forEach { accent ->
                            SettingsIntroCard(
                                title = "Introduction $accent",
                                body = "A long explanation wraps on narrow screens and with large fonts without hiding the next action.",
                                icon = Icons.Default.Info,
                                accent = accent,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        TextButton(onClick = { clicked = true }) { Text("Continue") }
                    }
                }
            }
        }
        compose.onNodeWithText("Introduction PRIMARY").assertIsDisplayed()
        compose.onNodeWithText("Continue").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(clicked) }
    }

    @Test fun narrowLargeFontLightThemeKeepsActionReachable() = checkLayout(false)
    @Test fun narrowLargeFontDarkThemeKeepsActionReachable() = checkLayout(true)
}
