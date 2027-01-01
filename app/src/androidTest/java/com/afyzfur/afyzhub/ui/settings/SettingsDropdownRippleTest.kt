package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.afyzfur.afyzhub.ui.chat.thinkingEffortSheetShape
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SettingsDropdownRippleTest {
    @get:Rule val compose = createComposeRule()

    @Test fun lightAndDarkEditorEdgesMatchTheSubtleFillEvenOnFocus() {
        val dark = mutableStateOf(false)
        val focused = mutableStateOf(false)
        val day = androidx.compose.material3.lightColorScheme()
        val night = androidx.compose.material3.darkColorScheme()
        compose.setContent {
            MaterialTheme(colorScheme = if (dark.value) night else day) {
                Box(Modifier.width(220.dp).testTag("fill").editorSurface(focused.value))
            }
        }
        fun sample(): androidx.compose.ui.graphics.Color {
            val image = compose.onNodeWithTag("fill").assertHeightIsEqualTo(48.dp).captureToImage().toPixelMap()
            val center = image[image.width / 2, image.height / 2]
            assertEquals(center, image[0, image.height / 2])
            assertEquals(center, image[image.width / 2, image.height - 1])
            return center
        }
        fun distance(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color) = maxOf(
            kotlin.math.abs(a.red - b.red), kotlin.math.abs(a.green - b.green), kotlin.math.abs(a.blue - b.blue))
        for (isDark in listOf(false, true)) {
            compose.runOnIdle { dark.value = isDark; focused.value = false }
            val base = (if (isDark) night else day).surfaceContainerLowest
            val normal = sample()
            assertTrue(distance(base, normal) in 0.05f..0.095f)
            assertTrue(if (isDark) normal.red > base.red else normal.red < base.red)
            compose.runOnIdle { focused.value = true }
            assertTrue(distance(normal, sample()) in 0.005f..0.035f)
        }
    }

    @Test fun apiFieldsAndSelectorHaveMatchingBoundsWithPasswordToggle() {
        compose.setContent { MaterialTheme {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.width(300.dp)) {
                SettingsTextFieldItem("地址", "https://example.test", {}, subtitle = "地址说明")
                SettingsTextFieldItem("API Key", "abc", {}, passwordVisibleToggle = true)
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(horizontal = 16.dp)) {
                    SettingsDropdownControl(listOf("test"), "test", { it }, {}, true)
                }
            }
        } }
        val url = compose.onNodeWithTag("settings-editor-地址").assertHeightIsEqualTo(48.dp).fetchSemanticsNode().boundsInRoot
        fun sameBounds(tag: String) {
            val rect = compose.onNodeWithTag(tag).assertHeightIsEqualTo(48.dp).fetchSemanticsNode().boundsInRoot
            assertEquals(url.left, rect.left, 1f)
            assertEquals(url.right, rect.right, 1f)
        }
        sameBounds("settings-dropdown")
        sameBounds("settings-editor-API Key")
        val toggle = compose.onNodeWithTag("password-toggle")
        toggle.assertHeightIsEqualTo(48.dp).performClick()
        compose.onNode(hasSetTextAction() and hasText("abc")).assertExists()
        sameBounds("settings-editor-API Key")
        toggle.performClick()
        compose.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Password)).assertExists()
    }

    @Test fun menuFirstAndLastOptionsRemainClickableAfterClipping() {
        val selected = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                SettingsDropdownItem(Icons.Default.Info, "Color mode", "Theme", listOf("System", "Light", "Dark"), "System", { it }, { selected.add(it) })
            }
        }
        compose.onNodeWithText("System").performClick()
        val menu = compose.onNodeWithTag("settings-dropdown-content").fetchSemanticsNode().boundsInRoot
        val first = compose.onNodeWithTag("settings-dropdown-option-0").fetchSemanticsNode().boundsInRoot
        val last = compose.onNodeWithTag("settings-dropdown-option-2").fetchSemanticsNode().boundsInRoot
        assertEquals("No blank strip above first ripple", menu.top, first.top, 1f)
        assertEquals("No blank strip below last ripple", menu.bottom, last.bottom, 1f)
        compose.onNodeWithTag("settings-dropdown-option-2").performClick()
        compose.runOnIdle { assertEquals(listOf("Dark"), selected) }
        compose.onNodeWithText("System").performClick()
        compose.onNodeWithTag("settings-dropdown-option-0").performClick()
        compose.runOnIdle { assertEquals(listOf("Dark", "System"), selected) }
    }

    @Test fun testResultReportsOneLatencyAndKeepsFailureReason() {
        val result = androidx.compose.runtime.mutableStateOf<TestResult>(TestResult.Success("model", 4456))
        compose.setContent { MaterialTheme { TestResultRow(result.value) } }
        compose.onNodeWithText("连接成功").assertIsDisplayed()
        compose.onNodeWithText("延迟 4456\u00a0ms").assertIsDisplayed()
        compose.runOnIdle { result.value = TestResult.Failure("缺少密钥") }
        compose.onNodeWithText("缺少密钥").assertIsDisplayed()
        compose.onNodeWithText("延迟", substring = true).assertDoesNotExist()
    }

    @Test fun longProtocolSitsBelowDescriptionAndStillSelects() {
        val provider = com.afyzfur.afyzhub.domain.model.AiProvider.OPENAI_RESPONSES
        var selected = provider
        compose.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(280.dp)) {
                    ProviderSelector(provider) { selected = it }
                }
            }
        }
        val hint = compose.onNodeWithTag("provider-description").fetchSemanticsNode().boundsInRoot
        val choice = compose.onNodeWithText(provider.displayName).assertIsDisplayed()
        assertTrue(choice.fetchSemanticsNode().boundsInRoot.top >= hint.bottom)
        choice.performClick()
        compose.onNodeWithTag("settings-dropdown-option-2").performClick()
        compose.runOnIdle { assertEquals(com.afyzfur.afyzhub.domain.model.AiProvider.GEMINI, selected) }
    }

    @Test fun menuEndShapesHaveSymmetricExposedCorners() {
        val size = Size(240f, 56f)
        val density = Density(1f)
        val first = settingsDropdownOptionShape(0, 3).createOutline(size, LayoutDirection.Ltr, density) as Outline.Rounded
        val middle = settingsDropdownOptionShape(1, 3).createOutline(size, LayoutDirection.Ltr, density)
        val last = settingsDropdownOptionShape(2, 3).createOutline(size, LayoutDirection.Ltr, density) as Outline.Rounded
        assertEquals(first.roundRect.topLeftCornerRadius, first.roundRect.topRightCornerRadius)
        assertEquals(24f, first.roundRect.topLeftCornerRadius.x, 0.01f)
        assertEquals(0f, first.roundRect.bottomLeftCornerRadius.x, 0.01f)
        assertTrue(middle is Outline.Rectangle || (middle is Outline.Rounded && middle.roundRect.topLeftCornerRadius.x == 0f))
        assertEquals(0f, last.roundRect.topLeftCornerRadius.x, 0.01f)
        assertEquals(24f, last.roundRect.bottomLeftCornerRadius.x, 0.01f)
        assertEquals(last.roundRect.bottomLeftCornerRadius, last.roundRect.bottomRightCornerRadius)
    }

    @Test fun thinkingSheetTopCornersAreEqualInBothDirections() {
        listOf(LayoutDirection.Ltr, LayoutDirection.Rtl).forEach { direction ->
            val outline = thinkingEffortSheetShape.createOutline(Size(360f, 420f), direction, Density(1f)) as Outline.Rounded
            assertEquals(outline.roundRect.topLeftCornerRadius, outline.roundRect.topRightCornerRadius)
            assertEquals(28f, outline.roundRect.topLeftCornerRadius.x, 0.01f)
            assertEquals(0f, outline.roundRect.bottomLeftCornerRadius.x, 0.01f)
        }
    }
}
