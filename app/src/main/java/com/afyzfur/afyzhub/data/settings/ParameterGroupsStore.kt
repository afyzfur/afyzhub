package com.afyzfur.afyzhub.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.afyzfur.afyzhub.domain.model.AiProvider
import com.afyzfur.afyzhub.domain.model.ApiProfileStore
import com.afyzfur.afyzhub.util.Constants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
data class ParameterGroup(
    val id: String,
    val name: String,
    val parameters: GenerationParameters = GenerationParameters()
)

@Serializable
data class ParameterGroupStore(
    val groups: List<ParameterGroup> = emptyList(),
    /** API profile ids or legacy:<provider> -> parameter group id. No global fallback. */
    val bindings: Map<String, String> = emptyMap()
) {
    fun groupFor(bindingKey: String): ParameterGroup? = groups.firstOrNull { it.id == bindings[bindingKey] }
    fun parametersFor(bindingKey: String): GenerationParameters = groupFor(bindingKey)?.parameters ?: GenerationParameters()
}

private val groupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
private val groupsKey = stringPreferencesKey("parameter_groups_v1")
private val legacyKey = stringPreferencesKey("generation_parameters_v1")

internal fun parameterBindingKey(prefs: Preferences): String {
    val profiles = try {
        prefs[stringPreferencesKey(Constants.KEY_API_PROFILES)]?.let { groupJson.decodeFromString(ApiProfileStore.serializer(), it) }
    } catch (_: IllegalArgumentException) { null }
    return profiles?.active?.id ?: "legacy:${AiProvider.fromId(prefs[stringPreferencesKey(Constants.KEY_PROVIDER)]).id}"
}

/** The old global values migrate once, to the active API only. Other APIs use model defaults. */
internal fun readParameterGroups(prefs: Preferences): ParameterGroupStore {
    prefs[groupsKey]?.let {
        return groupJson.decodeFromString(ParameterGroupStore.serializer(), it).also { store ->
            require(store.groups.map { group -> group.id }.distinct().size == store.groups.size)
            require(store.groups.all { group -> group.parameters.validate() == null })
        }
    }
    val old = try {
        prefs[legacyKey]?.let { groupJson.decodeFromString(GenerationParameters.serializer(), it) }
            ?.takeIf { it.validate() == null } ?: GenerationParameters()
    } catch (_: IllegalArgumentException) { GenerationParameters() }
    return ParameterGroupStore(
        groups = listOf(ParameterGroup("migrated-parameters", if (prefs[legacyKey] == null) "默认参数" else "原有参数", old)),
        bindings = mapOf(parameterBindingKey(prefs) to "migrated-parameters")
    )
}

interface ParameterGroupsAccess {
    val parameterGroupsFlow: Flow<ParameterGroupStore>
    suspend fun currentParameterGroups(): ParameterGroupStore
    suspend fun addParameterGroup(name: String, copyFrom: String? = null, id: String = UUID.randomUUID().toString()): String
    suspend fun renameParameterGroup(id: String, name: String)
    suspend fun deleteParameterGroup(id: String)
    suspend fun bindParameterGroup(bindingKey: String, groupId: String?)
    suspend fun setGenerationParameter(key: String, value: Double?, groupId: String? = null)
    suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String? = null)
    suspend fun setTokenUnit(unit: TokenUnit, groupId: String? = null)
    suspend fun resetGenerationParameters(groupId: String? = null)
}

internal class ParameterGroupsStore(private val dataStore: DataStore<Preferences>) : ParameterGroupsAccess {
    override val parameterGroupsFlow = dataStore.data.map { readParameterGroups(it) }.distinctUntilChanged().flowOn(Dispatchers.Default)
    override suspend fun currentParameterGroups(): ParameterGroupStore = parameterGroupsFlow.first()

    private suspend fun editStore(transform: (ParameterGroupStore, Preferences) -> ParameterGroupStore) {
        dataStore.edit { prefs ->
            val next = transform(readParameterGroups(prefs), prefs)
            prefs[groupsKey] = groupJson.encodeToString(ParameterGroupStore.serializer(), next)
            // Keep the original legacy value for rollback; it is never read after groupsKey exists.
        }
    }

    override suspend fun addParameterGroup(name: String, copyFrom: String?, id: String): String {
        require(name.trim().isNotEmpty()) { "请输入分组名称" }
        editStore { store, _ ->
            require(store.groups.none { it.id == id })
            val parameters = if (copyFrom == null) GenerationParameters()
                else requireNotNull(store.groups.firstOrNull { it.id == copyFrom }) { "原分组已删除" }.parameters
            store.copy(groups = store.groups + ParameterGroup(id, name.trim(), parameters))
        }
        return id
    }

    override suspend fun renameParameterGroup(id: String, name: String) {
        require(name.trim().isNotEmpty()) { "请输入分组名称" }
        editStore { store, _ ->
            require(store.groups.any { it.id == id }) { "分组已删除" }
            store.copy(groups = store.groups.map { if (it.id == id) it.copy(name = name.trim()) else it })
        }
    }

    override suspend fun deleteParameterGroup(id: String) {
        editStore { store, _ -> store.copy(groups = store.groups.filterNot { it.id == id }, bindings = store.bindings.filterValues { it != id }) }
    }

    override suspend fun bindParameterGroup(bindingKey: String, groupId: String?) {
        editStore { store, _ ->
            require(groupId == null || store.groups.any { it.id == groupId }) { "分组已删除，请重新选择" }
            store.copy(bindings = store.bindings.toMutableMap().apply { if (groupId == null) remove(bindingKey) else put(bindingKey, groupId) })
        }
    }

    private suspend fun editParameters(groupId: String?, transform: (GenerationParameters) -> GenerationParameters) {
        editStore { store, prefs ->
            val targetId = groupId ?: store.groupFor(parameterBindingKey(prefs))?.id
            require(targetId != null && store.groups.any { it.id == targetId }) { "请先选择参数分组" }
            store.copy(groups = store.groups.map { group ->
                if (group.id != targetId) group else {
                    val next = transform(group.parameters)
                    require(next.validate() == null) { next.validate().orEmpty() }
                    group.copy(parameters = next)
                }
            })
        }
    }

    override suspend fun setGenerationParameter(key: String, value: Double?, groupId: String?) = editParameters(groupId) { current ->
        current.copy(
            values = current.values.toMutableMap().apply { if (value == null) remove(key) else put(key, value) },
            savedValues = current.savedValues.toMutableMap().apply { current.values[key]?.let { put(key, it) }; if (value != null) put(key, value) }
        )
    }
    override suspend fun setCustomGenerationParameters(enabled: Boolean, raw: String, groupId: String?) =
        editParameters(groupId) { it.copy(customEnabled = enabled, customJson = raw) }
    override suspend fun setTokenUnit(unit: TokenUnit, groupId: String?) = editParameters(groupId) { it.copy(tokenUnit = unit) }
    override suspend fun resetGenerationParameters(groupId: String?) = editParameters(groupId) { GenerationParameters() }
}
