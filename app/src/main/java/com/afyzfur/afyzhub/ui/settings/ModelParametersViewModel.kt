package com.afyzfur.afyzhub.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ModelParametersViewModel(private val repository: SettingsRepository, private val writeDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO) : ViewModel() {
    private val mutableProfiles = MutableStateFlow(ApiProfileStore())
    val profiles = mutableProfiles.asStateFlow()
    private val mutableParameters = MutableStateFlow<GenerationParameters?>(null)
    val parameters = mutableParameters.asStateFlow()
    private val mutableProvider = MutableStateFlow(AiProvider.DEFAULT)
    val provider = mutableProvider.asStateFlow()
    private val mutableCategory = MutableStateFlow<Int?>(0)
    val category = mutableCategory.asStateFlow()
    private val mutableErrors = MutableStateFlow<Map<String,String>>(emptyMap())
    val errors = mutableErrors.asStateFlow()
    private val mutableThinkingEnabled = MutableStateFlow(false)
    val thinkingEnabled = mutableThinkingEnabled.asStateFlow()
    private val mutableThinkingEffort = MutableStateFlow(ThinkingEffort.DEFAULT)
    val thinkingEffort = mutableThinkingEffort.asStateFlow()
    private var bucket = ""
    private data class Edit(val key: String, val bucket: String, val save: suspend () -> Unit)
    private val edits = Channel<Edit>(Channel.UNLIMITED)
    private val pending = MutableStateFlow(0)
    internal suspend fun awaitPendingWrites() { pending.first { it == 0 } }

    init {
        viewModelScope.launch { repository.apiProfilesFlow.collect { mutableProfiles.value = it } }
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                mutableProvider.value = settings.provider
                mutableThinkingEnabled.value = settings.thinkingEnabled
                mutableThinkingEffort.value = settings.thinkingEffort
                if (bucket.isBlank()) bucket = normalizeApiGroup(settings.parameterBindingKey)
                if (pending.value == 0) mutableParameters.value = repository.currentParameterGroups().parametersFor(bucket)
            }
        }
        viewModelScope.launch {
            for (edit in edits) {
                try { withContext(writeDispatcher) { edit.save() } }
                catch (e: Exception) {
                    if (e is CancellationException) throw e
                    mutableErrors.update { it + (edit.key to (e.message ?: "保存失败，请重试")) }
                }
                if (pending.value == 1 && bucket == edit.bucket) mutableParameters.value = repository.currentParameterGroups().parametersFor(edit.bucket)
                pending.value--
            }
        }
    }

    fun selectApi(profileId: String) {
        val profile = mutableProfiles.value.profiles.firstOrNull { it.id == profileId } ?: return
        bucket = profileParameterKey(profile)
        mutableProvider.value = profile.provider
        viewModelScope.launch { mutableParameters.value = repository.currentParameterGroups().parametersFor(bucket) }
    }
    fun selectCategory(value: Int) { mutableCategory.value = value }
    private fun enqueue(key: String, next: GenerationParameters, save: suspend () -> Unit) {
        val target = bucket
        mutableParameters.value = next
        pending.value++
        check(edits.trySend(Edit(key, target, save)).isSuccess)
    }
    fun setParameter(key: String, value: Double?) {
        val current = mutableParameters.value ?: return
        val next = current.copy(
            values = current.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) },
            savedValues = current.savedValues.toMutableMap().apply { current.values[key]?.let { put(key, it) }; if (value != null) put(key, value) }
        )
        next.validate()?.let { error -> mutableErrors.update { it + (key to error) }; return }
        val target = bucket
        enqueue(key, next) { repository.setGenerationParameter(key, value, target) }
    }
    fun setCustom(enabled: Boolean, raw: String) {
        val current = mutableParameters.value ?: return
        validateCustomParameters(raw)?.let { error -> mutableErrors.update { it + ("custom" to error) }; return }
        val target = bucket
        enqueue("custom", current.copy(customEnabled = enabled, customJson = raw)) { repository.setCustomGenerationParameters(enabled, raw, target) }
    }
    fun setUnit(unit: TokenUnit) {
        val current = mutableParameters.value ?: return
        val target = bucket
        enqueue("unit", current.copy(tokenUnit = unit)) { repository.setTokenUnit(unit, target) }
    }
    fun reset() { val target = bucket; enqueue("reset", GenerationParameters()) { repository.resetGenerationParameters(target) } }
    fun setThinkingEnabled(value: Boolean) { mutableThinkingEnabled.value = value; viewModelScope.launch { repository.setThinkingEnabled(value) } }
    fun setThinkingEffort(value: ThinkingEffort) { mutableThinkingEffort.value = value; viewModelScope.launch { repository.setThinkingEffort(value) } }
    fun setCustomEnabled(value: Boolean) { mutableParameters.value?.let { setCustom(value, it.customJson) } }
    fun setCustomJson(value: String) { mutableParameters.value?.let { setCustom(it.customEnabled, value) } }
}
