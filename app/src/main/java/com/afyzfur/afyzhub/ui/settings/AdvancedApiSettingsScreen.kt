package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ApiProfile
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import org.koin.androidx.compose.koinViewModel

private val categories=listOf("生成长度","采样控制","重复控制","自定义参数","协议与思考")

@Composable
fun AdvancedApiSettingsScreen(profileId:String,onNavigateBack:()->Unit,viewModel:ModelParametersViewModel=koinViewModel()) {
    val profiles by viewModel.profiles.collectAsState()
    val profile=profiles.profiles.firstOrNull{it.id==profileId}
    val category by viewModel.category.collectAsState()
    val params by viewModel.parameters.collectAsState()
    val errors by viewModel.errors.collectAsState()
    val thinking by viewModel.thinkingEnabled.collectAsState()
    val effort by viewModel.thinkingEffort.collectAsState()
    LaunchedEffect(profile?.id){ profile?.let{viewModel.selectApi(it.id)} }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceContainerLow){
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){
            SettingsPageHeader("高级设置",onNavigateBack)
            if(profile==null) Text("此 API 配置已不存在",Modifier.padding(24.dp))
            else if(params==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Content(params!!,profile,category,errors,thinking,effort,viewModel)
        }
    }
}

@Composable
private fun Content(p:GenerationParameters,profile:ApiProfile,category:Int?,errors:Map<String,String>,thinking:Boolean,effort:com.afyzfur.afyzhub.domain.model.ThinkingEffort,vm:ModelParametersViewModel){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=16.dp).padding(bottom=32.dp)){
        SettingsIntroCard(title="专属参数",body="这里只影响当前 API 配置。其他配置（即使分在同一组）拥有各自独立的参数，需要时请分别设置。",icon=Icons.Default.Tune,accent=SettingsIntroAccent.SECONDARY)
        Spacer(Modifier.height(8.dp))
        Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.secondaryContainer.copy(alpha=.55f),modifier=Modifier.fillMaxWidth()){
            Row(Modifier.padding(horizontal=18.dp,vertical=16.dp),verticalAlignment=Alignment.CenterVertically){
                Surface(shape=RoundedCornerShape(14.dp),color=MaterialTheme.colorScheme.secondary.copy(alpha=.14f)){
                    Icon(Icons.Default.Tune,null,tint=MaterialTheme.colorScheme.secondary,modifier=Modifier.padding(11.dp).size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)){
                    Text(profile.displayName,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(profile.provider.displayName+" · "+profile.group.trim().ifBlank { "未分组" },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("参数类别",style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(start=4.dp,bottom=8.dp))
        SettingsGroup { SettingsDropdownItem(Icons.Default.Tune,"选择类别",categories[category?:0],categories.indices.toList(),category?:0,{categories[it]},vm::selectCategory) }
        Spacer(Modifier.height(18.dp))
        when(category?:0){
            3 -> {
                SectionHeading("自定义参数","以 JSON 对象形式添加协议支持的扩展字段")
                SettingsGroup { Column(Modifier.padding(18.dp)){
                    SettingsSwitchItem(Icons.Default.Tune,"启用自定义参数","随当前 API 请求发送",p.customEnabled,vm::setCustomEnabled)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(p.customJson,vm::setCustomJson,label={Text("JSON 对象")},minLines=4,modifier=Modifier.fillMaxWidth().keepEditorVisible().testTag("advanced-custom-json"),shape=RoundedCornerShape(18.dp))
                    errors["custom"]?.let{Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(top=8.dp))}
                } }
            }
            4 -> {
                SectionHeading("思考配置","单独保存于当前 API 配置")
                SettingsGroup {
                    SettingsSwitchItem(Icons.Default.Tune,"启用思考","向支持的模型发送思考设置",thinking,vm::setThinkingEnabled)
                    SettingsItemDivider()
                    SettingsDropdownItem(Icons.Default.Tune,"思考强度",effort.label,com.afyzfur.afyzhub.domain.model.ThinkingEffort.entries,effort,{it.label},vm::setThinkingEffort)
                }
            }
            else -> {
                val cat=when(category?:0){0->0;1->1;else->2}
                GenerationParameter.entries.filter{it.category==cat}.forEach{spec->
                    val active=p.values[spec.apiName]; val isTokens=spec==GenerationParameter.MAX_TOKENS
                    var unit by remember(profile.id,spec.apiName,p.tokenUnit){ mutableStateOf(p.tokenUnit) }
                    var text by remember(profile.id,spec.apiName,active,unit){ mutableStateOf(if(isTokens) active?.let{unit.display(it)}.orEmpty() else active?.toString().orEmpty()) }
                    val number=if(isTokens) unit.parse(text) else text.toDoubleOrNull()
                    SectionHeading(spec.title,spec.description)
                    SettingsGroup { Column(Modifier.padding(18.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(if(active==null) "关闭" else "已启用",style=MaterialTheme.typography.labelLarge,color=if(active==null)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f))
                            Switch(checked=active!=null,onCheckedChange={on->if(on){if(number!=null)vm.setParameter(spec.apiName,number)}else vm.setParameter(spec.apiName,null)},modifier=Modifier.testTag("advanced-switch-${spec.apiName}"))
                        }
                        if(isTokens){ Spacer(Modifier.height(8.dp)); SettingsDropdownItem(Icons.Default.Tune,"计数单位","1 K = 1,000 · 1 M = 1,000,000",TokenUnit.entries,unit,{it.name},{next->unit.parse(text)?.let{text=next.display(it)};unit=next;vm.setUnit(next)}) }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(text,{text=it},label={Text(if(isTokens) "最大生成 Token 数（${unit.name}）" else spec.title)},singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(spec.integer) KeyboardType.Number else KeyboardType.Decimal),modifier=Modifier.fillMaxWidth().keepEditorVisible().testTag("advanced-value-${spec.apiName}"),shape=RoundedCornerShape(18.dp))
                        Spacer(Modifier.height(10.dp))
                        FilledTonalButton(onClick={number?.let{vm.setParameter(spec.apiName,it)}},enabled=number!=null,modifier=Modifier.align(Alignment.End).testTag("advanced-save-${spec.apiName}")){Text("保存参数")}
                        errors[spec.apiName]?.let{Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(top=8.dp))}
                    } }
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title:String,subtitle:String){
    Column(Modifier.padding(start=4.dp,bottom=8.dp,top=2.dp)){
        Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        if(subtitle.isNotBlank()) { Spacer(Modifier.height(3.dp)); Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}