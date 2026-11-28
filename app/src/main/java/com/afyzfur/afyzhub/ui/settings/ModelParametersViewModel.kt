package com.afyzfur.afyzhub.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ModelParametersViewModel(
    private val repository: SettingsRepository,
    private val writeDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {
    private val drafts = mutableMapOf<String, GenerationParameters>()
    private val mutableGroups = MutableStateFlow(ParameterGroupStore())
    val groups = mutableGroups.asStateFlow()
    private val mutableSelected = MutableStateFlow("")
    val selectedGroup = mutableSelected.asStateFlow()
    private val mutableBindingKey = MutableStateFlow("legacy:openai")
    val bindingKey = mutableBindingKey.asStateFlow()
    private val mutableProfileLabel = MutableStateFlow("")
    val profileLabel = mutableProfileLabel.asStateFlow()

    private suspend fun refreshGroups() {
        val expectedPending = pending
        val store = repository.currentParameterGroups()
        if (pending != expectedPending) return
        drafts.clear()
        mutableGroups.value = store
        if (store.groups.none { it.id == mutableSelected.value }) {
            mutableSelected.value = store.groupFor(mutableBindingKey.value)?.id ?: store.groups.firstOrNull()?.id.orEmpty()
        }
        mutableParameters.value = store.groups.firstOrNull { it.id == mutableSelected.value }?.parameters
    }

    private val mutableParameters = MutableStateFlow<GenerationParameters?>(null)
    val parameters = mutableParameters.asStateFlow()
    private val mutableProvider = MutableStateFlow(AiProvider.DEFAULT)
    val provider = mutableProvider.asStateFlow()
    private val mutableErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors = mutableErrors.asStateFlow()
    private data class Edit(val key: String, val persist: suspend () -> Unit)
    private val edits = Channel<Edit>(Channel.UNLIMITED)
    private val unfinished = MutableStateFlow(0)
    private var pending: Int
        get() = unfinished.value
        set(value) { unfinished.value = value }

    internal suspend fun awaitPendingWrites() { unfinished.first { it == 0 } }

    init {
        viewModelScope.launch {
            repository.settingsFlow.collect {
                mutableProvider.value = it.provider
                mutableBindingKey.value = it.parameterBindingKey
                mutableProfileLabel.value = it.profileLabel
            }
        }
        viewModelScope.launch {
            repository.parameterGroupsFlow.collect { store ->
                mutableGroups.value = store
                if (pending == 0) {
                    if (store.groups.none { it.id == mutableSelected.value }) {
                        mutableSelected.value = store.groupFor(mutableBindingKey.value)?.id ?: store.groups.firstOrNull()?.id.orEmpty()
                    }
                    mutableParameters.value = store.groups.firstOrNull { it.id == mutableSelected.value }?.parameters
                }
            }
        }
        viewModelScope.launch {
            refreshGroups()
            for (edit in edits) {
                try { withContext(writeDispatcher) { edit.persist() } }
                catch (e: Exception) {
                    if (e is CancellationException) throw e
                    mutableErrors.update { it + (edit.key to (e.message ?: "保存失败，请重试")) }
                }
                if (pending == 1) {
                    refreshGroups()
                }
                pending--
            }
        }
    }

    private fun enqueue(key: String, next: GenerationParameters, persist: suspend () -> Unit) {
        if (mutableParameters.value == null && key != "groups") return
        mutableParameters.value = next
        if (key != "groups") drafts[mutableSelected.value] = next
        mutableErrors.update { it - key }
        pending++
        check(edits.trySend(Edit(key, persist)).isSuccess)
    }

    fun setParameter(key: String, value: Double?) {
        val current = mutableParameters.value ?: return
        val next = current.copy(
            values = current.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) },
            savedValues = current.savedValues.toMutableMap().apply {
                current.values[key]?.let { put(key, it) }
                if (value != null) put(key, value)
            }
        )
        val problem = next.validate()
        if (problem != null) { mutableErrors.update { it + (key to problem) }; return }
        val id = mutableSelected.value
        enqueue(key, next) { repository.setGenerationParameter(key, value, id) }
    }

    fun setCustom(enabled: Boolean, raw: String) {
        val current = mutableParameters.value ?: return
        val problem = validateCustomParameters(raw)
        if (problem != null) { mutableErrors.update { it + ("custom" to problem) }; return }
        val id = mutableSelected.value
        enqueue("custom", current.copy(customEnabled = enabled, customJson = raw)) { repository.setCustomGenerationParameters(enabled, raw, id) }
    }

    fun setUnit(unit: TokenUnit) {
        val current = mutableParameters.value ?: return
        val id = mutableSelected.value
        enqueue("unit", current.copy(tokenUnit = unit)) { repository.setTokenUnit(unit, id) }
    }

    fun reset() {
        val id = mutableSelected.value
        enqueue("reset", GenerationParameters()) { repository.resetGenerationParameters(id) }
    }

    fun selectGroup(id: String) {
        // Selection is an ordered operation; later edits must not land in the previous group.
        mutableSelected.value = id
        mutableParameters.value = drafts[id] ?: mutableGroups.value.groups.firstOrNull { it.id == id }?.parameters
        mutableErrors.value = emptyMap()
    }

    fun addGroup(name: String, copy: Boolean = false) {
        val source = mutableSelected.value.takeIf { copy }
        val id = java.util.UUID.randomUUID().toString()
        enqueue("groups", mutableParameters.value ?: GenerationParameters()) {
            repository.addParameterGroup(name, source, id)
            withContext(Dispatchers.Main.immediate) { mutableSelected.value = id }
        }
    }

    fun renameGroup(name: String) {
        val id = mutableSelected.value
        enqueue("groups", mutableParameters.value ?: GenerationParameters()) { repository.renameParameterGroup(id, name) }
    }

    fun deleteGroup() {
        val id = mutableSelected.value
        enqueue("groups", mutableParameters.value ?: GenerationParameters()) { repository.deleteParameterGroup(id) }
    }

    fun bindCurrentApi(id: String?) {
        val binding = mutableBindingKey.value
        enqueue("groups", mutableParameters.value ?: GenerationParameters()) { repository.bindParameterGroup(binding, id) }
    }
}
