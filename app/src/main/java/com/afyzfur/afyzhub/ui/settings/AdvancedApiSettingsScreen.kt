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
import com.afyzfur.afyzhub.ui.theme.AppShapeTokens
import org.koin.androidx.compose.koinViewModel

private val categories=listOf("生成长度","采样控制","重复控制","自定义参数")

@Composable
fun AdvancedApiSettingsScreen(profileId:String,onNavigateBack:()->Unit,viewModel:ModelParametersViewModel=koinViewModel()) {
    val profiles by viewModel.profiles.collectAsState()
    val profile=profiles.profiles.firstOrNull{it.id==profileId}
    val category by viewModel.category.collectAsState()
    val params by viewModel.parameters.collectAsState()
    val customJson by viewModel.customJson.collectAsState()
    val errors by viewModel.errors.collectAsState()
    LaunchedEffect(profile?.id){ profile?.let{viewModel.selectApi(it.id)} }
    Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceContainer){
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){
            SettingsPageHeader("高级设置",onNavigateBack)
            val parameters=params
            if(profile==null) Text("此 API 配置已不存在",Modifier.padding(24.dp))
            else if(parameters==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else Content(parameters,profile,category?.takeIf { it in categories.indices } ?: 0,customJson,errors,viewModel)
        }
    }
}

@Composable
private fun Content(p:GenerationParameters,profile:ApiProfile,category:Int,customJson:String,errors:Map<String,String>,vm:ModelParametersViewModel){
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom=24.dp)){
        SettingsIntroCard(title="专属参数",body="参数仅作用于当前 API 配置；同组其他配置互不影响。",icon=Icons.Default.Tune)
        Spacer(Modifier.height(4.dp))
        Surface(shape=RoundedCornerShape(18.dp),color=MaterialTheme.colorScheme.surfaceContainerLowest,modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp, vertical=4.dp)){
            Row(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
                Icon(Icons.Default.Tune,null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(20.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)){
                    Text(profile.displayName,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(profile.provider.displayName+" · "+profile.group.trim().ifBlank { "未分组" },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingsCategoryTitle("参数类别")
        Spacer(Modifier.height(4.dp))
        SettingsGroup(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.padding(vertical = 4.dp)
        ) {
            SettingsDropdownItem(Icons.Default.Tune,"选择类别",categories[category],categories.indices.toList(),category,{categories[it]},vm::selectCategory)
        }
        Spacer(Modifier.height(8.dp))
        when(category){
            3 -> {
                SectionHeading("自定义参数","以 JSON 对象形式添加协议支持的扩展字段")
                Spacer(Modifier.height(4.dp))
                SettingsGroup(color = MaterialTheme.colorScheme.surfaceContainerLowest) { Column(Modifier.padding(16.dp)){
                    SettingsSwitchItem(Icons.Default.Tune,"启用自定义参数","随当前 API 请求发送",p.customEnabled,vm::setCustomEnabled)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(customJson,vm::setCustomJson,label={Text("JSON 对象")},minLines=4,modifier=Modifier.fillMaxWidth().keepEditorVisible().testTag("advanced-custom-json"),shape=RoundedCornerShape(18.dp))
                    errors["custom"]?.let{Text(it,color=MaterialTheme.colorScheme.error,modifier=Modifier.padding(top=8.dp))}
                } }
            }
            else -> {
                val cat=when(category){0->0;1->1;else->2}
                GenerationParameter.entries.filter{it.category==cat}.forEach{spec->
                    val active=p.values[spec.apiName]; val isTokens=spec==GenerationParameter.MAX_TOKENS
                    var unit by remember(profile.id,spec.apiName,p.tokenUnit){ mutableStateOf(p.tokenUnit) }
                    var text by remember(profile.id,spec.apiName,active,unit){ mutableStateOf(if(isTokens) active?.let{unit.display(it)}.orEmpty() else active?.toString().orEmpty()) }
                    val number=if(isTokens) unit.parse(text) else text.toDoubleOrNull()
                    val enableValue=number ?: if(text.isBlank()) spec.initial else null
                    SectionHeading(spec.title,spec.description)
                    Spacer(Modifier.height(4.dp))
                    SettingsGroup(color = MaterialTheme.colorScheme.surfaceContainerLowest) { Column(Modifier.padding(16.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text(if(active==null) "关闭" else "已启用",style=MaterialTheme.typography.labelLarge,color=if(active==null)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,modifier=Modifier.weight(1f))
                            Switch(checked=active!=null,onCheckedChange={on->if(on){enableValue?.let { value -> if(isTokens) text=unit.display(value) else text=value.toString(); vm.setParameter(spec.apiName,value) }}else vm.setParameter(spec.apiName,null)},modifier=Modifier.testTag("advanced-switch-${spec.apiName}"))
                        }
                        if(isTokens){
                            var unitMenu by remember(profile.id,spec.apiName) { mutableStateOf(false) }
                            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("计数单位", style=MaterialTheme.typography.titleSmall)
                                    Text("1 K = 1,000 · 1 M = 1,000,000", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box {
                                    Surface(onClick={unitMenu=true},color=MaterialTheme.colorScheme.surfaceContainerHighest,shape=AppShapeTokens.DropdownButton) {
                                        Row(Modifier.padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically) {
                                            Text(unit.name,style=MaterialTheme.typography.labelLarge)
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Default.Tune,null,modifier=Modifier.size(16.dp))
                                        }
                                    }
                                    DropdownMenu(expanded=unitMenu,onDismissRequest={unitMenu=false}) {
                                        TokenUnit.entries.forEach { next -> DropdownMenuItem(text={Text(next.name)},onClick={unit.parse(text)?.let{text=next.display(it)};unit=next;vm.setUnit(next);unitMenu=false}) }
                                    }
                                }
                            }
                        }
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
    Column(Modifier.fillMaxWidth().padding(start=32.dp,end=32.dp,bottom=8.dp,top=2.dp)){
        Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
        if(subtitle.isNotBlank()) { Spacer(Modifier.height(3.dp)); Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}