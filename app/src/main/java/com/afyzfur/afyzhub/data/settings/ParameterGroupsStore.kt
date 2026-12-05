package com.afyzfur.afyzhub.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.domain.model.ThinkingEffort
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
    /** Per-API-configuration values. Group names are labels only, never storage keys. */
    val values: Map<String, GenerationParameters> = emptyMap(),
    /** Legacy fields retained for one-time migration from older app versions. */
    val groups: List<ParameterGroup> = emptyList(),
    val bindings: Map<String, String> = emptyMap()
) {
    fun parametersFor(key: String): GenerationParameters = values[key] ?: GenerationParameters()
}

internal fun normalizeApiGroup(value: String?): String = value.orEmpty().trim().lowercase(java.util.Locale.ROOT).replace(Regex("\\s+"), " ")
private val parameterJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val groupsKey = stringPreferencesKey("parameter_groups_v1")
private val legacyKey = stringPreferencesKey("generation_parameters_v1")

internal fun apiProfiles(prefs: Preferences): ApiProfileStore = try {
    prefs[stringPreferencesKey(Constants.KEY_API_PROFILES)]?.let { parameterJson.decodeFromString(ApiProfileStore.serializer(), it) } ?: ApiProfileStore()
} catch (_: Exception) { ApiProfileStore() }

fun profileParameterKey(profile: ApiProfile): String = profile.id

internal fun parameterBindingKey(prefs: Preferences): String {
    val active = apiProfiles(prefs).active
    return active?.id ?: "legacy:${AiProvider.fromId(prefs[stringPreferencesKey(Constants.KEY_PROVIDER)]).id}"
}

private fun GenerationParameters.mergeLegacy(legacy: GenerationParameters) = copy(
    values = values + legacy.values,
    savedValues = savedValues + legacy.savedValues,
    customEnabled = customEnabled || legacy.customEnabled,
    customJson = if (legacy.customEnabled) legacy.customJson else customJson,
    tokenUnit = legacy.tokenUnit,
    thinkingEnabled = thinkingEnabled || legacy.thinkingEnabled,
    thinkingEffort = if (thinkingEffort != ThinkingEffort.DEFAULT) thinkingEffort else legacy.thinkingEffort
)

internal fun readParameterGroups(prefs: Preferences): ParameterGroupStore {
    val profiles = apiProfiles(prefs)
    val legacyThinkingEnabled = prefs[booleanPreferencesKey("thinking_enabled")]
        ?: (ThinkingEffort.legacyThinkingEnabled(prefs[stringPreferencesKey(Constants.KEY_THINKING_EFFORT)]) ?: false)
    val legacyThinkingEffort = ThinkingEffort.fromId(prefs[stringPreferencesKey(Constants.KEY_THINKING_EFFORT)])
    val oldStore = prefs[groupsKey]?.let { parameterJson.decodeFromString(ParameterGroupStore.serializer(), it) }
    val values = oldStore?.values?.toMutableMap() ?: mutableMapOf()

    // Previous releases stored generation settings under normalized group labels.
    // Copy old values to every member profile; after an edit they diverge by ID.
    val oldSharedValues = values.toMap()
    profiles.profiles.forEach { profile ->
        val groupKey = normalizeApiGroup(profile.group)
        if (profile.id !in values) {
            val oldShared = oldSharedValues[groupKey]
            if (oldShared != null) values[profile.id] = oldShared.copy(
                thinkingEnabled = oldShared.thinkingEnabled || legacyThinkingEnabled,
                thinkingEffort = if (oldShared.thinkingEffort != ThinkingEffort.DEFAULT) oldShared.thinkingEffort else legacyThinkingEffort
            )
        }
        if (profiles.profiles.none { it.id == groupKey }) values.remove(groupKey)
    }

    // Migrate explicit old parameter groups without making similarly named API
    // profiles share a key.
    oldStore?.groups.orEmpty().forEach { legacy ->
        oldStore?.bindings.orEmpty().filterValues { it == legacy.id }.keys.forEach { binding ->
            val profileId = profiles.profiles.firstOrNull { it.id == binding }?.id ?: binding
            val target = values[profileId] ?: GenerationParameters(thinkingEnabled = legacyThinkingEnabled, thinkingEffort = legacyThinkingEffort)
            values[profileId] = target.mergeLegacy(legacy.parameters)
        }
    }

    val legacy = runCatching { prefs[legacyKey]?.let { parameterJson.decodeFromString(GenerationParameters.serializer(), it) } }
        .getOrNull()?.takeIf { it.validate() == null } ?: GenerationParameters()
    val fallbackKey = parameterBindingKey(prefs)
    val migratedFallback = legacy.copy(
        thinkingEnabled = legacy.thinkingEnabled || legacyThinkingEnabled,
        thinkingEffort = if (legacy.thinkingEffort != ThinkingEffort.DEFAULT) legacy.thinkingEffort else legacyThinkingEffort
    )

    return if (oldStore == null) {
        ParameterGroupStore(if (prefs[legacyKey] == null && migratedFallback == GenerationParameters()) emptyMap() else mapOf(fallbackKey to migratedFallback))
    } else {
        if (profiles.profiles.isEmpty() && fallbackKey !in values && migratedFallback != GenerationParameters()) values[fallbackKey] = migratedFallback
        require(values.values.all { it.validate() == null })
        ParameterGroupStore(values = values)
    }
}

interface ParameterGroupsAccess {
    val parameterGroupsFlow: Flow<ParameterGroupStore>
    suspend fun currentParameterGroups(): ParameterGroupStore
    suspend fun setGenerationParameter(key: String, value: Double?, groupId: String? = null)
    suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String? = null)
    suspend fun setTokenUnit(unit: TokenUnit, groupId: String? = null)
    suspend fun setThinkingEnabledForApi(enabled: Boolean, profileId: String? = null)
    suspend fun setThinkingEffortForApi(effort: ThinkingEffort, profileId: String? = null)
    suspend fun resetGenerationParameters(groupId: String? = null)
}

internal class ParameterGroupsStore(private val dataStore: DataStore<Preferences>) : ParameterGroupsAccess {
    override val parameterGroupsFlow: Flow<ParameterGroupStore> = dataStore.data.map { readParameterGroups(it) }.distinctUntilChanged().flowOn(Dispatchers.Default)
    override suspend fun currentParameterGroups(): ParameterGroupStore = parameterGroupsFlow.first()

    private suspend fun update(key: String, transform: (GenerationParameters) -> GenerationParameters) {
        dataStore.edit { prefs ->
            val bucket = key.ifBlank { parameterBindingKey(prefs) }
            val current = readParameterGroups(prefs)
            val next = transform(current.parametersFor(bucket))
            require(next.validate() == null) { next.validate().orEmpty() }
            prefs[groupsKey] = parameterJson.encodeToString(ParameterGroupStore.serializer(), current.copy(values = current.values + (bucket to next), groups = emptyList(), bindings = emptyMap()))
        }
    }

    override suspend fun setGenerationParameter(key: String, value: Double?, groupId: String?) = update(groupId.orEmpty()) { current ->
        current.copy(
            values = current.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) },
            savedValues = current.savedValues.toMutableMap().apply { current.values[key]?.let { put(key, it) }; if (value != null) put(key, value) }
        )
    }
    override suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String?) = update(groupId.orEmpty()) { it.copy(customEnabled = enabled, customJson = raw) }
    override suspend fun setTokenUnit(unit: TokenUnit, groupId: String?) = update(groupId.orEmpty()) { it.copy(tokenUnit = unit) }
    override suspend fun setThinkingEnabledForApi(enabled: Boolean, profileId: String?) = update(profileId.orEmpty()) { it.copy(thinkingEnabled = enabled) }
    override suspend fun setThinkingEffortForApi(effort: ThinkingEffort, profileId: String?) = update(profileId.orEmpty()) { it.copy(thinkingEffort = effort) }
    override suspend fun resetGenerationParameters(groupId: String?) = update(groupId.orEmpty()) { GenerationParameters() }
}