package com.afyzfur.afyzhub.ui.settings

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AttributionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aboutAndPackagedNoticesIdentifyTheOriginalProject() {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val notice = assets.open("NOTICE").bufferedReader().use { it.readText() }
        assertTrue(notice.contains("Copyright 2026 afyzfur"))
        assertTrue(notice.contains("https://github.com/afyzfur/afyzhub"))
        assertTrue(assets.open("LICENSE").bufferedReader().use { it.readText() }.contains("GNU AFFERO GENERAL PUBLIC LICENSE"))
        val thirdParty = assets.open("THIRD_PARTY_NOTICES").bufferedReader().use { it.readText() }
        assertTrue(thirdParty.contains("First-party model marks"))
        assertTrue(thirdParty.contains("@lobehub/icons-static-webp"))
        assertTrue(assets.open("LICENSES/MIT-LobeHub.txt").bufferedReader().use { it.readText() }.contains("Copyright (c) 2023 LobeHub"))
        assertTrue(assets.open("LICENSES/AGPL-3.0-only.txt").bufferedReader().use { it.readText() }.contains("GNU AFFERO GENERAL PUBLIC LICENSE"))
        compose.setContent { MaterialTheme { AboutSettingsScreen({}, {}) } }
        compose.onNodeWithText("原作者 · afyzfur").assertIsDisplayed()
        compose.onNodeWithText("github.com/afyzfur/afyzhub").assertIsDisplayed()
        compose.onNodeWithText("开源许可 · AGPL-3.0-only").assertExists()
        val revision = com.afyzhub.chat.BuildConfig.SOURCE_REVISION
        if (revision.isNotEmpty()) {
            compose.onNodeWithText("本版本源码").assertExists()
            org.junit.Assert.assertEquals("https://github.com/afyzfur/afyzhub/tree/$revision",
                com.afyzfur.afyzhub.ProjectAttribution.sourceUrl)
        }
    }
}
