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
    private var apiId = ""
    private var bucket = ""
    private var parameterRevision = 0L
    private val mutableCustomJson = MutableStateFlow("{}")
    val customJson = mutableCustomJson.asStateFlow()
    private data class Edit(val key:String,val bucket:String,val save:suspend ()->Unit)
    private val edits = Channel<Edit>(Channel.UNLIMITED)
    private val pending = MutableStateFlow(0)
    internal suspend fun awaitPendingWrites() { pending.first { it == 0 } }
    init {
        viewModelScope.launch { repository.apiProfilesFlow.collect { mutableProfiles.value=it } }
        viewModelScope.launch { repository.settingsFlow.collect { settings ->
            if(apiId.isBlank()) {
                mutableProvider.value=settings.provider
                apiId=mutableProfiles.value.active?.id.orEmpty()
                val target=settings.parameterBindingKey
                bucket=target
                val revision=++parameterRevision
                val parameters=repository.currentParameterGroups().parametersFor(target)
                if(bucket==target && parameterRevision==revision) {
                    mutableParameters.value=parameters
                    mutableCustomJson.value=parameters.customJson
                    mutableThinkingEnabled.value=parameters.thinkingEnabled
                    mutableThinkingEffort.value=parameters.thinkingEffort
                }
            }
        } }
        viewModelScope.launch { for(edit in edits) {
            try { withContext(writeDispatcher) { edit.save() } }
            catch(e:Exception) { if(e is CancellationException) throw e; if(bucket==edit.bucket) mutableErrors.update { it+(edit.key to (e.message ?: "保存失败，请重试")) } }
            if(pending.value==1 && bucket==edit.bucket) {
                val revision=parameterRevision
                val refreshed=repository.currentParameterGroups().parametersFor(edit.bucket)
                if(bucket==edit.bucket && parameterRevision==revision && pending.value==1) {
                    mutableParameters.value=refreshed
                    mutableThinkingEnabled.value=refreshed.thinkingEnabled
                    mutableThinkingEffort.value=refreshed.thinkingEffort
                }
            }
            pending.value--
        } }
    }
    fun selectApi(profileId:String) {
        val profile=mutableProfiles.value.profiles.firstOrNull { it.id==profileId } ?: return
        val target=profileParameterKey(profile)
        val revision=++parameterRevision
        apiId=profile.id; bucket=target; mutableProvider.value=profile.provider; mutableParameters.value=null
        mutableErrors.value=emptyMap()
        mutableCustomJson.value="{}"
        mutableThinkingEnabled.value=false; mutableThinkingEffort.value=ThinkingEffort.DEFAULT
        viewModelScope.launch {
            val loaded=repository.currentParameterGroups().parametersFor(target)
            if(bucket!=target || parameterRevision!=revision) return@launch
            mutableParameters.value=loaded
            mutableCustomJson.value=loaded.customJson
            mutableThinkingEnabled.value=loaded.thinkingEnabled
            mutableThinkingEffort.value=loaded.thinkingEffort
        }
    }
    fun selectCategory(value:Int) { mutableCategory.value=value }
    private fun enqueue(key:String,next:GenerationParameters,save:suspend ()->Unit) {
        val target=bucket; parameterRevision++; mutableParameters.value=next; pending.value++
        mutableErrors.update { it-key }
        check(edits.trySend(Edit(key,target,save)).isSuccess)
    }
    fun setParameter(key:String,value:Double?) {
        val current=mutableParameters.value ?: return
        val next=current.copy(values=current.values.toMutableMap().apply { if(value==null) remove(key) else put(key,value) },savedValues=current.savedValues.toMutableMap().apply { current.values[key]?.let { put(key,it) }; if(value!=null) put(key,value) })
        next.validate()?.let { error -> mutableErrors.update { it+(key to error) }; return }
        val target=bucket; enqueue(key,next) { repository.setGenerationParameter(key,value,target) }
    }
    fun setCustom(enabled:Boolean,raw:String) {
        val current=mutableParameters.value ?: return
        validateCustomParameters(raw)?.let { error -> mutableErrors.update { it+("custom" to error) }; return }
        val target=bucket; enqueue("custom",current.copy(customEnabled=enabled,customJson=raw)) { repository.setCustomGenerationParameters(enabled,raw,target) }
    }
    fun setUnit(unit:TokenUnit) { val current=mutableParameters.value ?: return; val target=bucket; enqueue("unit",current.copy(tokenUnit=unit)) { repository.setTokenUnit(unit,target) } }
    fun reset() { val target=bucket; mutableCustomJson.value="{}"; mutableErrors.value=emptyMap(); enqueue("reset",GenerationParameters()) { repository.resetGenerationParameters(target) } }
    fun setThinkingEnabled(value:Boolean) {
        mutableThinkingEnabled.value=value
        mutableParameters.value?.copy(thinkingEnabled=value)?.let { mutableParameters.value=it; val target=bucket; enqueue("thinking",it) { repository.setThinkingEnabledForApi(value,target) } }
    }
    fun setThinkingEffort(value:ThinkingEffort) {
        mutableThinkingEffort.value=value
        mutableParameters.value?.copy(thinkingEffort=value)?.let { mutableParameters.value=it; val target=bucket; enqueue("thinking-effort",it) { repository.setThinkingEffortForApi(value,target) } }
    }
    fun setCustomEnabled(value:Boolean) { mutableParameters.value?.let { setCustom(value,mutableCustomJson.value) } }
    fun setCustomJson(value:String) {
        val current=mutableParameters.value ?: return
        // An incomplete object is a valid editor draft, not a persistable setting.
        parameterRevision++
        mutableCustomJson.value=value
        setCustom(current.customEnabled,value)
    }
}
