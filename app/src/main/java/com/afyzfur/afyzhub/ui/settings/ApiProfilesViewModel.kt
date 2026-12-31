package com.afyzfur.afyzhub.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.remote.provider.ChatClientRegistry
import com.afyzfur.afyzhub.data.settings.AppSettings
import com.afyzfur.afyzhub.data.settings.SettingsRepository
import com.afyzfur.afyzhub.data.settings.profileParameterKey
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.domain.model.PromptGroup
import com.afyzfur.afyzhub.domain.usecase.OptimizePromptUseCase
import com.afyzfur.afyzhub.domain.usecase.hasSamePromptText
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ApiProfilesViewModel(
    private val settingsRepository: SettingsRepository,
    private val clientRegistry: ChatClientRegistry? = null,
    private val promptDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {
    val credentialsUnavailable = settingsRepository.credentialsUnavailable
    private val mutableRecoveryFailed = MutableStateFlow(false)
    val recoveryFailed: StateFlow<Boolean> = mutableRecoveryFailed

    fun resetCredentialsAfterConfirmation() {
        viewModelScope.launch {
            try {
                settingsRepository.resetCredentialsAfterConfirmation()
                mutableRecoveryFailed.value = false
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mutableRecoveryFailed.value = true
            }
        }
    }

    // API 编辑页和高级页共享同一份已保存状态，返回时不重放各页的旧选组。
    val store: StateFlow<ApiProfileStore> = settingsRepository.apiProfiles

    init {
        viewModelScope.launch { settingsRepository.migrateProfilesIfNeeded() }
    }

    fun addProfile(
        name: String = "",
        group: String = "",
        provider: AiProvider = AiProvider.DEFAULT,
        onCreated: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            val id = UUID.randomUUID().toString()
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                val profile = ApiProfile(
                    id = id, name = name.ifBlank { "新配置 ${current.profiles.size + 1}" },
                    group = group.trim(), providerId = provider.id, streamEnabled = true
                )
                current.copy(profiles = current.profiles + profile, activeId = id)
            }
            onCreated(id)
        }
    }

    private data class PromptEditKey(val profileId: String, val groupId: String, val field: String)
    private val pendingPromptText = linkedMapOf<PromptEditKey, String>()
    private val savingPromptText = mutableMapOf<PromptEditKey, String>()
    private var promptSaveJob: Job? = null

    private fun PromptGroup.withEdits(profileId: String, edits: Map<PromptEditKey, String>): PromptGroup {
        fun value(field: String, old: String) = edits[PromptEditKey(profileId, id, field)] ?: old
        return copy(name = value("name", name), role = value("role", role),
            opening = value("opening", opening), chat = value("chat", chat))
    }

    fun promptSnapshot(profileId: String, source: PromptGroup): PromptGroup =
        source.withEdits(profileId, savingPromptText).withEdits(profileId, pendingPromptText)

    fun editPromptText(profileId: String, groupId: String, field: String, value: String) {
        require(field in listOf("name", "role", "opening", "chat"))
        pendingPromptText[PromptEditKey(profileId, groupId, field)] = value
        promptSaveJob?.cancel()
        promptSaveJob = viewModelScope.launch {
            delay(350)
            flushPromptTextNow()
        }
    }

    fun flushPromptText() {
        promptSaveJob?.cancel()
        if (pendingPromptText.isNotEmpty()) {
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { flushPromptTextNow() }
        }
    }

    suspend fun flushPromptTextNow() = savePrompts(null) { it }

    // 主线程只取草稿快照。原组的最后一次输入和切组/改注入方式在同一次事务生效。
    private suspend fun savePrompts(id: String?, edit: (ApiProfile) -> ApiProfile) {
        val batch = pendingPromptText.toMap()
        if (batch.isEmpty() && id == null) return
        // 失焦、页面暂停和多个输入框销毁可能连续触发；同一批只排队一次。
        pendingPromptText.clear()
        savingPromptText.putAll(batch)
        withContext(NonCancellable) {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                current.copy(profiles = current.profiles.map { profile ->
                    val targets = batch.keys.filter { it.profileId == profile.id }.map { it.groupId }.distinct()
                    val updated = targets.fold(profile) { currentProfile, groupId ->
                        currentProfile.editPrompt(groupId) { it.withEdits(profile.id, batch) }
                    }
                    if (updated.id == id) edit(updated) else updated
                })
            }
            batch.forEach { (key, text) -> if (savingPromptText[key] == text) savingPromptText.remove(key) }
        }
    }

    fun changePrompts(id: String, edit: (ApiProfile) -> ApiProfile) {
        promptSaveJob?.cancel()
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { savePrompts(id, edit) }
    }

    fun selectPromptGroup(profileId: String, groupId: String) {
        changePrompts(profileId) { profile ->
            val presets = profile.availablePrompts
            if (presets.any { it.id == groupId }) profile.copy(promptGroups = presets, activePromptId = groupId)
            else profile
        }
    }

    fun applyPreset(profileId: String, id: String) {
        changePrompts(profileId) { profile ->
            if (profile.availablePrompts.none { it.id == id }) return@changePrompts profile
            profile.editPrompt(id) { it.copy(enabled = true) }.copy(activePromptId = id)
        }
    }

    fun movePreset(profileId: String, id: String, offset: Int) {
        changePrompts(profileId) { profile ->
            val presets = profile.availablePrompts.toMutableList()
            val from = presets.indexOfFirst { it.id == id }
            if (from < 0 || from + offset !in presets.indices) return@changePrompts profile
            presets.add(from + offset, presets.removeAt(from))
            // 老配置可能靠列表首项隐式选中，移动时也必须固定原来的选中项。
            profile.copy(promptGroups = presets, activePromptId = profile.activePrompt.id)
        }
    }

    fun deletePreset(profileId: String, id: String, defaultName: String) {
        changePrompts(profileId) { profile ->
            val presets = profile.availablePrompts
            if (presets.none { it.id == id }) return@changePrompts profile
            val remaining = presets.filterNot { it.id == id }.ifEmpty {
                listOf(PromptGroup(UUID.randomUUID().toString(), defaultName))
            }
            val selected = profile.activePrompt.id
            profile.copy(promptGroups = remaining, activePromptId = if (selected == id) remaining.first().id else selected)
        }
    }

    suspend fun optimizePrompt(profile: ApiProfile, source: PromptGroup, direction: String, onProgress: (Map<String, String>) -> Unit): PromptGroup {
        flushPromptTextNow()
        val parameters = settingsRepository.parametersForProfile(profile.id)
        val settings = AppSettings(
            provider = profile.provider, profileLabel = profile.displayName,
            apiKey = profile.apiKey, model = profile.effectiveModel,
            baseUrl = profile.effectiveBaseUrl.trim().trimEnd('/') + "/",
            parameterBindingKey = profileParameterKey(profile), generationParameters = parameters,
            streamEnabled = profile.streamEnabled ?: true
        )
        return OptimizePromptUseCase(checkNotNull(clientRegistry))(source, settings, direction, onProgress)
    }

    /** Compare and replace inside one DataStore transaction; never resurrect deleted groups. */
    suspend fun applyOptimization(profileId: String, source: PromptGroup, result: PromptGroup): Boolean {
        flushPromptTextNow()
        var applied = false
        settingsRepository.updateProfiles(promptDispatcher) { store ->
            applied = false
            store.copy(profiles = store.profiles.map { profile ->
                if (profile.id != profileId) profile else {
                    val target = profile.availablePrompts.firstOrNull { it.id == source.id }
                    if (target == null || !target.hasSamePromptText(source)) profile else {
                        applied = true
                        profile.editPrompt(source.id) {
                            it.copy(role = result.role, opening = result.opening, chat = result.chat)
                        }
                    }
                }
            })
        }
        return applied
    }

    // 异步模型列表和 API 输入只能更新自己的字段，不得带回旧的提示词分组。
    fun updateProfileLatest(id: String, transform: (ApiProfile) -> ApiProfile) {
        viewModelScope.launch {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                current.copy(profiles = current.profiles.map { if (it.id == id) transform(it) else it })
            }
        }
    }

    fun selectModelAndProfile(profileId: String, model: String, onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                if (current.profiles.none { it.id == profileId }) return@updateProfiles current
                val profiles = current.profiles.map { p -> if (p.id == profileId) p.copy(model = model) else p }
                current.copy(profiles = profiles, activeId = profileId)
            }
            onComplete()
        }
    }

    fun selectProfile(id: String) {
        viewModelScope.launch {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                if (current.profiles.any { it.id == id }) current.copy(activeId = id) else current
            }
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                val remaining = current.profiles.filterNot { it.id == id }
                val nextActive = if (current.activeId != id) current.activeId else remaining.firstOrNull()?.id.orEmpty()
                current.copy(profiles = remaining, activeId = nextActive)
            }
        }
    }

    fun duplicateProfile(id: String) {
        viewModelScope.launch {
            settingsRepository.updateProfiles(promptDispatcher) { current ->
                val source = current.profiles.firstOrNull { it.id == id } ?: return@updateProfiles current
                val copy = source.copy(id = UUID.randomUUID().toString(), name = "${source.displayName} 副本")
                current.copy(profiles = current.profiles + copy)
            }
        }
    }
}
