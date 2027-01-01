package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.ViewModelStore
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.remote.provider.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.domain.model.PromptGroup
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Rule
import org.junit.Test

class PromptGroupSwitchTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectingSameNamedGroupsChangesEditorAndKeepsLastInput() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val owner = ViewModelStore()
        val store = object : DataStore<Preferences> {
            private val mutex = Mutex()
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                mutex.withLock { transform(data.value).also { data.value = it } }
        }
        try {
            val repo = SettingsRepository(store, scope)
            val profile = ApiProfile("api", "A", apiKey = "test", promptGroups = listOf(
                PromptGroup("a", "同名", role = "原文"), PromptGroup("b", "同名", role = "第二组")
            ))
            runBlocking { repo.saveProfiles(ApiProfileStore(listOf(profile), profile.id)) }
            val release = CompletableDeferred<Unit>()
            val client = object : ChatClient {
                override suspend fun complete(turns: List<ChatTurn>, settings: AppSettings): CompletionResult = error("expected streaming")
                override fun stream(turns: List<ChatTurn>, settings: AppSettings) = kotlinx.coroutines.flow.flow<StreamEvent> {
                    check(turns.last().content.contains("我的口语陪练"))
                    emit(StreamEvent.TextDelta("{\"role\":\"耐心的日常英语"))
                    release.await()
                    emit(StreamEvent.TextDelta("陪练\",\"chat\":\"优先纠正影响理解的错误\\\\n\\\\n保持耐心\",\"opening\":\"\"}"))
                    awaitCancellation() // 故意不发送结束帧
                }
                override suspend fun listModels(settings: AppSettings) = emptyList<String>()
            }
            val clients = ChatClientRegistry(mapOf(AiProvider.DEFAULT to client))
            val vm = compose.runOnIdle { ApiProfilesViewModel(repo, clients).also { owner.put("edit", it) } }
            val manage = mutableStateOf(false)
            // 约束编辑区高度，确保这次检查确实需要滚动，不依赖模拟器分辨率。
            val longNames = mutableStateOf(false)
            val compactEditor = mutableStateOf(false)
            compose.setContent {
                com.afyzfur.afyzhub.ui.theme.AfyzHubTheme(darkTheme = compactEditor.value, dynamicColor = false) {
                    if (manage.value) {
                        Column(if (compactEditor.value) Modifier.height(480.dp) else Modifier) {
                            PromptAdvancedScreen(profile.id, { manage.value = false }, vm)
                        }
                    } else vm.store.collectAsState().value.active?.let { current ->
                        val shown = if (!longNames.value) current else current.copy(
                            promptGroups = current.promptGroups.map { it.copy(name = it.id + "很长的预设名称".repeat(12)) }
                        )
                        Column { PromptSettingsSection(shown, true, vm) { manage.value = true } }
                    }
                }
            }
            fun awaitText(value: String) = compose.waitUntil(5_000) {
                compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty()
            }
            fun open(index: Int, role: String) {
                compose.onNodeWithText("同名 · $index").performClick()
                awaitText(role)
                compose.onNode(hasSetTextAction() and hasText(role)).assertExists()
            }
            fun back() = compose.onNodeWithContentDescription("返回").performClick()
            awaitText("管理预设")
            compose.onNodeWithText("管理预设").performClick()
            open(1, "原文")
            compose.onNode(hasSetTextAction() and hasText("原文")).performTextReplacement("保留最后输入")
            back()
            open(2, "第二组")
            compose.onNode(hasSetTextAction() and hasText("第二组")).performTextReplacement("只改第二个预设")
            back()
            open(1, "保留最后输入")
            back()
            open(2, "只改第二个预设")
            back()
            back()
            awaitText("管理预设")
            compose.onNodeWithTag("preset-selector").assertHeightIsEqualTo(48.dp)
            compose.runOnIdle { longNames.value = true }
            val name = compose.onNodeWithTag("preset-name", useUnmergedTree = true)
            val axis = androidx.compose.ui.semantics.SemanticsProperties.HorizontalScrollAxisRange
            fun scrollOffset() = name.fetchSemanticsNode().config[axis].value()
            name.performTouchInput { swipeLeft() }
            compose.waitForIdle()
            org.junit.Assert.assertTrue(scrollOffset() > 0f)
            compose.onNodeWithTag("settings-dropdown-option-1").assertDoesNotExist()
            name.performTouchInput { click() }
            compose.onNodeWithTag("settings-dropdown-option-1").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.activePrompt?.id == "b" }
            compose.waitForIdle()
            org.junit.Assert.assertEquals(0f, scrollOffset(), 0f)
            compose.runOnIdle { longNames.value = false }
            compose.onNodeWithContentDescription("启用当前预设").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.effectivePromptsEnabled == false }
            compose.onNodeWithText("同名 · 2").performClick()
            compose.onNodeWithTag("settings-dropdown-option-0").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.activePrompt?.id == "a" }
            org.junit.Assert.assertEquals("保留最后输入", runBlocking { repo.current().systemPrompt })
            val saved = runBlocking { repo.currentProfiles().active?.promptGroups }
            org.junit.Assert.assertEquals(listOf("保留最后输入", "只改第二个预设"), saved?.map { it.role })
            org.junit.Assert.assertEquals(listOf(null, false), saved?.map { it.enabled })

            // 空预设直接描述想法；预览不是保存，应用与撤销都不能影响正在使用的预设。
            compose.onNodeWithText("管理预设").performClick()
            compose.onNodeWithText("新建预设").performClick()
            awaitText("AI 扩写")
            compose.onNodeWithText("AI 扩写").performClick()
            compose.onNodeWithText("生成预览").assertIsNotEnabled()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("我的口语陪练")
            compose.onNodeWithText("生成预览").performClick()
            awaitText("耐心的日常英语")
            compose.onNodeWithText("已生成 7 字").assertExists()
            compose.onNodeWithText("生成预览").assertDoesNotExist()
            compose.onNodeWithText("应用到此预设").assertDoesNotExist()
            compose.onNodeWithText("停止生成").performClick()
            org.junit.Assert.assertEquals("", vm.store.value.active?.promptGroups?.last()?.role)
            compose.onNodeWithText("AI 扩写").performClick()
            compose.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement("我的口语陪练")
            compose.onNodeWithText("生成预览").performClick()
            awaitText("耐心的日常英语")
            release.complete(Unit)
            awaitText("应用到此预设")
            compose.onNodeWithText("耐心的日常英语陪练").assertExists()
            val expectedChat = "优先纠正影响理解的错误\n\n保持耐心"
            compose.onNodeWithText(expectedChat).assertExists()
            org.junit.Assert.assertEquals("", vm.store.value.active?.promptGroups?.last()?.role)
            compose.onNodeWithText("应用到此预设").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.promptGroups?.last()?.role == "耐心的日常英语陪练" }
            org.junit.Assert.assertEquals(expectedChat, runBlocking { repo.currentProfiles().active?.promptGroups?.last()?.chat })
            awaitText("撤销")
            compose.onNodeWithText("撤销").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.promptGroups?.last()?.role == "" }
            val restored = runBlocking { repo.currentProfiles().active }
            org.junit.Assert.assertEquals("", restored?.promptGroups?.last()?.chat)
            org.junit.Assert.assertEquals(saved, restored?.promptGroups?.take(2))
            org.junit.Assert.assertEquals("a", restored?.activePromptId)
            compose.runOnIdle { compactEditor.value = true }
            compose.onNodeWithText("删除预设").assertExists().assertIsNotDisplayed()
            compose.onNodeWithText("删除预设").performScrollTo().assertIsDisplayed()
                .assertHeightIsAtLeast(48.dp).assertHasClickAction().performClick()
            compose.onNodeWithText("删除").performClick()
            compose.runOnIdle { compactEditor.value = false }
            compose.waitUntil(5_000) { vm.store.value.active?.promptGroups?.size == 2 }
            compose.onNodeWithText("同名 · 2").performTouchInput { longClick() }
            compose.onNodeWithText("上移").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.promptGroups?.first()?.id == "b" }
            compose.onNodeWithText("应用").performClick()
            compose.waitUntil(5_000) { vm.store.value.active?.effectiveSystemPrompt == "只改第二个预设" }
            compose.onNodeWithText("同名 · 2").performTouchInput { longClick() }
            compose.onNodeWithText("删除预设").performClick()
            compose.onNodeWithText("取消").performClick()
            org.junit.Assert.assertEquals(2, vm.store.value.active?.promptGroups?.size)
        } finally {
            compose.runOnUiThread { owner.clear() }
            scope.cancel()
        }
    }
}
