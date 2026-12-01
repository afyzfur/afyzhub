package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import org.koin.androidx.compose.koinViewModel

private val categories=listOf("生成参数","创造性参数","重复控制","自定义参数","协议与思考")
@Composable
fun AdvancedApiSettingsScreen(profileId:String,onNavigateBack:()->Unit,viewModel:ModelParametersViewModel=koinViewModel()) {
 val profiles by viewModel.profiles.collectAsState(); val profile=profiles.profiles.firstOrNull{it.id==profileId}; val category by viewModel.category.collectAsState(); val params by viewModel.parameters.collectAsState(); val errors by viewModel.errors.collectAsState(); val thinking by viewModel.thinkingEnabled.collectAsState(); val effort by viewModel.thinkingEffort.collectAsState()
 LaunchedEffect(profile?.id,profile?.group,profile?.provider){ profile?.let{viewModel.selectApi(it.id)} }
 Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceContainer){ Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){ SettingsPageHeader("高级设置",onNavigateBack); if(profile==null) Text("此 API 配置已不存在",Modifier.padding(24.dp)) else if(params==null) LinearProgressIndicator(Modifier.fillMaxWidth()) else Content(params!!,profile,category,errors,thinking,effort,viewModel) } }
}
@Composable
private fun Content(p:GenerationParameters,profile:ApiProfile,category:Int?,errors:Map<String,String>,thinking:Boolean,effort:com.afyzfur.afyzhub.domain.model.ThinkingEffort,vm:ModelParametersViewModel){
 Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=24.dp)){
  SettingsIntroCard(title="高级设置",body="复用 API 配置中的分组：同组 API 共用参数，未分组配置彼此独立。",icon=Icons.Default.Tune,accent=SettingsIntroAccent.SECONDARY)
  SettingsCategoryTitle("当前配置"); SettingsGroup { Text("${profile.displayName} · ${profile.provider.displayName}",Modifier.padding(20.dp)); Text("API 分组：${profile.group.trim().ifBlank { "未分组 · 仅此 API" }}",Modifier.padding(start=20.dp,bottom=16.dp),color=MaterialTheme.colorScheme.primary) }
  SettingsCategoryTitle("高级设置"); SettingsGroup { SettingsDropdownItem(Icons.Default.Tune,"参数类别",categories[category?:0],categories.indices.toList(),category?:0,{categories[it]},vm::selectCategory) }
  when(category?:0){
   3 -> { SettingsCategoryTitle("自定义参数"); SettingsGroup { Column(Modifier.padding(20.dp)){ SettingsSwitchItem(Icons.Default.Tune,"启用自定义参数","按当前协议合并 JSON 扩展字段",p.customEnabled,vm::setCustomEnabled); OutlinedTextField(p.customJson,vm::setCustomJson,label={Text("JSON 对象")},minLines=4,modifier=Modifier.fillMaxWidth().keepEditorVisible().testTag("advanced-custom-json")); errors["custom"]?.let{Text(it,color=MaterialTheme.colorScheme.error)} } } }
   4 -> { SettingsCategoryTitle("思考"); SettingsGroup { SettingsSwitchItem(Icons.Default.Tune,"启用思考","跟随模型协议发送思考配置",thinking,vm::setThinkingEnabled); SettingsItemDivider(); SettingsDropdownItem(Icons.Default.Tune,"思考强度",effort.label,com.afyzfur.afyzhub.domain.model.ThinkingEffort.entries,effort,{it.label},vm::setThinkingEffort) } }
   else -> { val cat=when(category?:0){0->0;1->1;else->2}; GenerationParameter.entries.filter{it.category==cat}.forEach{spec->
    val active=p.values[spec.apiName]; val isTokens=spec==GenerationParameter.MAX_TOKENS
    var unit by remember(profile.id,spec.apiName,p.tokenUnit){ mutableStateOf(p.tokenUnit) }
    var text by remember(profile.id,spec.apiName,active,unit){ mutableStateOf(if(isTokens) active?.let{unit.display(it)}.orEmpty() else active?.toString().orEmpty()) }
    val number=if(isTokens) unit.parse(text) else text.toDoubleOrNull()
    SettingsCategoryTitle(spec.title); SettingsGroup { Column(Modifier.padding(20.dp)){
     Text(spec.description,style=MaterialTheme.typography.bodySmall)
     Switch(active!=null,{on-> if(on){ if(number!=null) vm.setParameter(spec.apiName,number) }else vm.setParameter(spec.apiName,null)},modifier=Modifier.testTag("advanced-switch-${spec.apiName}"))
     if(isTokens) SettingsDropdownItem(Icons.Default.Tune,"计数单位","1 K = 1,000 · 1 M = 1,000,000",TokenUnit.entries,unit,{it.name},{next->unit.parse(text)?.let{text=next.display(it)};unit=next;vm.setUnit(next)})
     OutlinedTextField(text,{text=it},label={Text(if(isTokens) "最大生成 Token 数（${unit.name}）" else spec.title)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(spec.integer) KeyboardType.Number else KeyboardType.Decimal),modifier=Modifier.fillMaxWidth().keepEditorVisible().testTag("advanced-value-${spec.apiName}"))
     FilledTonalButton(onClick={number?.let{vm.setParameter(spec.apiName,it)}},enabled=number!=null,modifier=Modifier.align(Alignment.End).testTag("advanced-save-${spec.apiName}")){Text("保存并启用")}
     errors[spec.apiName]?.let{Text(it,color=MaterialTheme.colorScheme.error)}
    } }
   } }
  }
 }
}
