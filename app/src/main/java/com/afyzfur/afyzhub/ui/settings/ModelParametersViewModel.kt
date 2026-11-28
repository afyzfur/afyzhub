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
            repository.settingsFlow.map { it.provider }.distinctUntilChanged().collect { mutableProvider.value = it }
        }
        viewModelScope.launch {
            repository.settingsFlow.map { it.generationParameters }.distinctUntilChanged().collect {
                if (pending == 0) mutableParameters.value = it
            }
        }
        viewModelScope.launch {
            val initial = repository.current().generationParameters
            if (pending == 0) mutableParameters.value = initial
            for (edit in edits) {
                try { withContext(writeDispatcher) { edit.persist() } }
                catch (e: Exception) {
                    if (e is CancellationException) throw e
                    mutableErrors.update { it + (edit.key to (e.message ?: "保存失败，请重试")) }
                }
                if (pending == 1) {
                    val confirmed = repository.current().generationParameters
                    if (pending == 1) mutableParameters.value = confirmed
                }
                pending--
            }
        }
    }

    private fun enqueue(key: String, next: GenerationParameters, persist: suspend () -> Unit) {
        if (mutableParameters.value == null) return
        mutableParameters.value = next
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
        enqueue(key, next) { repository.setGenerationParameter(key, value) }
    }

    fun setCustom(enabled: Boolean, raw: String) {
        val current = mutableParameters.value ?: return
        val problem = validateCustomParameters(raw)
        if (problem != null) { mutableErrors.update { it + ("custom" to problem) }; return }
        enqueue("custom", current.copy(customEnabled = enabled, customJson = raw)) { repository.setCustomGenerationParameters(enabled, raw) }
    }

    fun setUnit(unit: TokenUnit) {
        val current = mutableParameters.value ?: return
        enqueue("unit", current.copy(tokenUnit = unit)) { repository.setTokenUnit(unit) }
    }

    fun reset() { enqueue("reset", GenerationParameters()) { repository.resetGenerationParameters() } }
}
