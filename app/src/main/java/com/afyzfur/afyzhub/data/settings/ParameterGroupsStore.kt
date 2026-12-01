package com.afyzfur.afyzhub.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ParameterGroup(val id: String, val name: String, val parameters: GenerationParameters = GenerationParameters())
@Serializable
data class ParameterGroupStore(
    /** Normalized existing API-profile group name -> generation settings. */
    val values: Map<String, GenerationParameters> = emptyMap(),
    /** Legacy fields are read only to migrate previous app builds. */
    val groups: List<ParameterGroup> = emptyList(),
    val bindings: Map<String, String> = emptyMap()
) {
    fun parametersFor(key: String): GenerationParameters = values[normalizeApiGroup(key)] ?: GenerationParameters()
}

internal fun normalizeApiGroup(value: String?): String = value.orEmpty().trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
private val parameterJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val groupsKey = stringPreferencesKey("parameter_groups_v1")
private val legacyKey = stringPreferencesKey("generation_parameters_v1")

internal fun apiProfiles(prefs: Preferences): ApiProfileStore = try {
    prefs[stringPreferencesKey(Constants.KEY_API_PROFILES)]?.let { parameterJson.decodeFromString(ApiProfileStore.serializer(), it) } ?: ApiProfileStore()
} catch (_: Exception) { ApiProfileStore() }

fun profileParameterKey(profile: com.afyzfur.afyzhub.domain.model.ApiProfile): String =
    profile.group.trim().takeIf { it.isNotEmpty() }?.let(::normalizeApiGroup) ?: profile.id

internal fun parameterBindingKey(prefs: Preferences): String {
    val active = apiProfiles(prefs).active
    return active?.let(::profileParameterKey) ?: "legacy:${AiProvider.fromId(prefs[stringPreferencesKey(Constants.KEY_PROVIDER)]).id}"
}

internal fun readParameterGroups(prefs: Preferences): ParameterGroupStore {
    prefs[groupsKey]?.let { raw ->
        val old = parameterJson.decodeFromString(ParameterGroupStore.serializer(), raw)
        val values = old.values.toMutableMap()
        val profiles = apiProfiles(prefs)
        old.groups.forEach { legacy -> old.bindings.filterValues { it == legacy.id }.keys.forEach { binding ->
            val profile = profiles.profiles.firstOrNull { it.id == binding }
            val key = profile?.let(::profileParameterKey) ?: binding
            val normalizedKey = normalizeApiGroup(key)
            val existing = values[normalizedKey]
            values[normalizedKey] = if (existing == null) legacy.parameters else existing.copy(
                values = existing.values + legacy.parameters.values,
                savedValues = existing.savedValues + legacy.parameters.savedValues,
                customEnabled = existing.customEnabled || legacy.parameters.customEnabled,
                customJson = if (legacy.parameters.customEnabled) legacy.parameters.customJson else existing.customJson,
                tokenUnit = legacy.parameters.tokenUnit
            )
        } }
        if (prefs[legacyKey] != null) {
            val key = parameterBindingKey(prefs)
            if (key !in values) runCatching { parameterJson.decodeFromString(GenerationParameters.serializer(), prefs[legacyKey].orEmpty()) }
                .getOrNull()?.takeIf { it.validate() == null }?.let { values[key] = it }
        }
        require(values.values.all { it.validate() == null })
        return ParameterGroupStore(values = values)
    }
    val old = runCatching { prefs[legacyKey]?.let { parameterJson.decodeFromString(GenerationParameters.serializer(), it) } }
        .getOrNull()?.takeIf { it.validate() == null } ?: GenerationParameters()
    val key = parameterBindingKey(prefs)
    return ParameterGroupStore(if (prefs[legacyKey] == null && old == GenerationParameters()) emptyMap() else mapOf(key to old))
}

interface ParameterGroupsAccess {
    val parameterGroupsFlow: Flow<ParameterGroupStore>
    suspend fun currentParameterGroups(): ParameterGroupStore
    suspend fun setGenerationParameter(key: String, value: Double?, groupId: String? = null)
    suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String? = null)
    suspend fun setTokenUnit(unit: TokenUnit, groupId: String? = null)
    suspend fun resetGenerationParameters(groupId: String? = null)
}

internal class ParameterGroupsStore(private val dataStore: DataStore<Preferences>) : ParameterGroupsAccess {
    override val parameterGroupsFlow: Flow<ParameterGroupStore> = dataStore.data.map { readParameterGroups(it) }.distinctUntilChanged().flowOn(Dispatchers.Default)
    override suspend fun currentParameterGroups(): ParameterGroupStore = parameterGroupsFlow.first()
    private suspend fun update(key: String, transform: (GenerationParameters) -> GenerationParameters) {
        dataStore.edit { prefs ->
            val bucket = normalizeApiGroup(key).ifBlank { parameterBindingKey(prefs) }
            val current = readParameterGroups(prefs)
            val next = transform(current.parametersFor(bucket))
            require(next.validate() == null) { next.validate().orEmpty() }
            prefs[groupsKey] = parameterJson.encodeToString(ParameterGroupStore.serializer(), current.copy(values = current.values + (bucket to next), groups = emptyList(), bindings = emptyMap()))
        }
    }
    override suspend fun setGenerationParameter(key: String, value: Double?, groupId: String?) = update(groupId.orEmpty()) { current ->
        current.copy(values = current.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) }, savedValues = current.savedValues.toMutableMap().apply { current.values[key]?.let { put(key, it) }; if (value != null) put(key, value) })
    }
    override suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String?) = update(groupId.orEmpty()) { it.copy(customEnabled = enabled, customJson = raw) }
    override suspend fun setTokenUnit(unit: TokenUnit, groupId: String?) = update(groupId.orEmpty()) { it.copy(tokenUnit = unit) }
    override suspend fun resetGenerationParameters(groupId: String?) = update(groupId.orEmpty()) { GenerationParameters() }
}
