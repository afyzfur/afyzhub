package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.theme.ink
import kotlinx.coroutines.*
import java.io.File

@Composable
private fun ToggleLine(title:String,value:Boolean,toggle:()->Unit) {
    val active=studioAccent()
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).toggleable(value,role=Role.Checkbox,onValueChange={toggle()}),
        verticalAlignment=Alignment.CenterVertically) {
        Checkbox(value,null,Modifier.padding(horizontal=12.dp),colors=CheckboxDefaults.colors(checkedColor=active))
        Text(title,Modifier.weight(1f).padding(end=12.dp,top=7.dp,bottom=7.dp),style=MaterialTheme.typography.bodyMedium,
            color=if(value) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun PlanTarget(list:List<com.afyzfur.afyzhub.domain.model.ConversationItem>,selected:Long?,locked:Boolean,choose:(Long?)->Unit) {
    var expanded by remember { mutableStateOf(false) }
    val title=if(selected==null) "全局" else list.firstOrNull { it.id==selected }?.title ?: "会话不可用"
    StudioHeading("应用目标")
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag("plan-target").then(if(locked) Modifier else Modifier.settingsRowClickable { expanded=true })
            .heightIn(min=48.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f).then(if(locked) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
            if(!locked) Icon(Icons.Default.KeyboardArrowDown,"选择应用目标",Modifier.size(20.dp))
        }
        DropdownMenu(expanded=expanded,onDismissRequest={expanded=false},modifier=Modifier.widthIn(max=292.dp).heightIn(max=300.dp)) {
            DropdownMenuItem(text={Text("全局")},onClick={choose(null);expanded=false})
            for(c in list) DropdownMenuItem(text={Text(c.title,style=MaterialTheme.typography.bodyMedium)},
                onClick={choose(c.id);expanded=false})
        }
    }
}
private fun Set<String>.toggle(key:String) = if(key in this) this-key else this+key

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlanPanel(group:String,repo:SettingsRepository,prefs:UiPreferences,id:Long?) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val state=prefs.studio
    val current=defaults+prefs.look.values
    val all=builtInPlans+state.plans
    var selection by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var imported by remember { mutableStateOf<Candidate?>(null) }
    val pending=imported
    DisposableEffect(pending) { onDispose { pending?.folder?.let { folder -> java.util.concurrent.ForkJoinPool.commonPool().execute { folder.deleteRecursively() } } } }
    val chosen=selection
    val data=pending?.values ?: chosen?.let { all[it] } ?: current
    val title=pending?.name ?: chosen ?: "当前外观"
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var resources by remember { mutableStateOf(emptySet<String>()) }
    var export by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf(id) }
    var applying by remember { mutableStateOf(false) }
    val docs=remember { fields.map { it.group }.distinct() }
    var categories by remember { mutableStateOf(docs.toSet()) }
    var images by remember { mutableStateOf(false) }
    fun runTask(task:suspend ()->String) {
        if(busy) return
        busy=true;status="处理中…"
        scope.launch {
            try { status=task() } catch(e:CancellationException) { throw e }
            catch(e:Exception) { status="操作未完成，请检查文件、版本及可用空间。${e.message.orEmpty().take(80)}" }
            finally { busy=false }
        }
    }
    fun persist(values:Fields,plan:String?) {
        runTask {
            withContext(Dispatchers.IO+NonCancellable) {
                val created=mutableListOf<File>()
                try {
                    val (installed,fonts)=pending?.install(context,values,created) ?: (values to emptyMap<String,String>())
                    repo.editStudio { s ->
                        val base=s.copy(fonts=s.fonts+fonts)
                        if(plan==null) base.change(destination,installed) else {
                            require(plan !in s.plans && plan !in builtInPlans)
                            base.copy(plans=s.plans+(plan to installed))
                        }
                    }
                } catch(e:Exception) { created.forEach { it.delete() };throw e }
            }
            selection=plan;imported=null;applying=false;writing=""
            if(plan==null) "已应用所选分类" else "已保存为 $plan"
        }
    }
    val save=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri -> if(uri!=null) runTask {
        withContext(Dispatchers.IO) {
            requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use { ThemeArchive.write(context.filesDir,it,title,data,resources) }
        };export=false;resources=emptySet();"主题已导出"
    } }
    val load=rememberLauncherForActivityResult(OpenDocument()) { uri -> if(uri!=null) runTask {
        imported=withContext(Dispatchers.IO) { requireNotNull(context.contentResolver.openInputStream(uri)).use { ThemeArchive.read(context.cacheDir,it) } }
        selection=null;"已验证，请预览并确认"
    } }
    if(status.isNotEmpty()) Text(status,color=studioAccent(),style=MaterialTheme.typography.bodyMedium)
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    fun ask(action:String,initial:String="") { writing=action;label=initial }
    val showingDetail=pending!=null || chosen!=null
    fun returnToList() { selection=null;imported=null;status="" }
    val detailBack = com.afyzfur.afyzhub.ui.localBack(showingDetail && !busy,::returnToList)
    val ms=com.afyzfur.afyzhub.ui.motionMillis(205)
    androidx.compose.animation.AnimatedContent(targetState=showingDetail,modifier=detailBack.fillMaxWidth(),transitionSpec={
        val direction=if(targetState) 1 else -1
        (androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(ms)) { direction*it/6 } +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(ms))) togetherWith
            (androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(ms)) { -direction*it/6 } +
                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(ms)))
    },label="plan-detail") { detail ->
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
    if(!detail) {
        if(group=="transfer") {
            StudioGroup(Modifier.testTag("theme-transfer")) {
                Text("只交换外观参数，不含凭据、聊天、会话信息或提示词。",Modifier.padding(horizontal=16.dp,vertical=12.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(horizontal=8.dp).horizontalScroll(rememberScrollState())) {
                    TextButton(onClick={load.launch(arrayOf("*/*"))},enabled=!busy) {Text("导入 .afyztheme",color=studioAccent())}
                    TextButton(onClick={export=true},enabled=!busy) {Text("导出当前外观")}
                }
            }
        } else TextButton(onClick={ask("保存")}) { Text("保存当前外观为新方案",color=studioAccent()) }
        for((heading,plans) in listOf("内置方案" to builtInPlans,"个人方案" to state.plans)) {
            if(plans.isEmpty()) continue
            StudioHeading(heading)
            StudioGroup {
                for((key,plan) in plans) {
                    val action=if(busy) Modifier else Modifier.settingsRowClickable { selection=key;status="" }
                    Row(Modifier.fillMaxWidth().then(action).testTag("plan-$key").heightIn(min=52.dp).padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        val theme = remember(plan,prefs.look) {
                            val values=prefs.look.values+plan
                            val night=when(values["mode"]) { "dark"->true; "light"->false; else->prefs.look.dark }
                            Look(values,night)
                        }
                        val scheme=com.afyzfur.afyzhub.ui.theme.lookColors(theme)
                        val match=remember(current,plan) { current==plan }
                        val page=when(theme[theme.side+"bg"]) {
                            "纯色","线性渐变","径向渐变" -> theme.ink("start",scheme.surfaceContainer)
                            else -> scheme.surfaceContainer
                        }
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(page)
                            .border(.7.dp,MaterialTheme.colorScheme.outline.copy(alpha=.24f),RoundedCornerShape(11.dp))
                            .testTag("scheme-$key")) {
                            Box(Modifier.padding(5.dp).fillMaxSize().background(scheme.surfaceContainerLowest,RoundedCornerShape(7.dp))) {
                                Box(Modifier.align(Alignment.TopStart).padding(4.dp).size(16.dp,7.dp).background(scheme.primary,RoundedCornerShape(4.dp)))
                                Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(12.dp,7.dp).background(theme.ink("userPlate",scheme.primaryContainer),RoundedCornerShape(4.dp)))
                            }
                        }
                        Text(key,Modifier.weight(1f).padding(horizontal=12.dp),style=MaterialTheme.typography.titleSmall)
                        Text(if(match) "当前 · 预览" else "预览",Modifier.background(studioAccent().copy(alpha=if(match) .15f else .07f),RoundedCornerShape(10.dp)).padding(horizontal=10.dp,vertical=6.dp),color=studioAccent(),style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    } else {
        // Keep the last displayed scheme intact while this branch animates out.
        var displayed by remember { mutableStateOf(title to data) }
        if(showingDetail) SideEffect { displayed=title to data }
        val (name,values)=if(showingDetail) title to data else displayed
        Text(name,style=MaterialTheme.typography.titleMedium)
        val previewDark=when(values["mode"]) { "dark"->true;"light"->false;else->prefs.look.dark }
        val preview=remember(prefs,values,previewDark) { prefs.resolve(null,previewDark,values) }
        StudioPreview(preview,"plan")
        if(pending!=null && pending.missing.isNotEmpty()) Text("未附带或缺失：${pending.missing.joinToString()}。应用时保留原值。")
        StudioGroup {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(enabled=!busy,onClick={applying=true;destination=id;images=false},shape=RoundedCornerShape(13.dp),contentPadding=PaddingValues(horizontal=12.dp,vertical=6.dp)) {Text("选择应用范围")}
                TextButton(enabled=!busy,onClick={ask("保存",if(pending==null) "$title 副本" else title)}) {Text(if(pending==null) "复制为个人方案" else "保存为新方案")}
                if(pending==null) TextButton(onClick={export=true}) { Text("导出此方案") }
            }
        }
        if(chosen!=null && chosen in state.plans) {
            Options(listOf("重命名","用当前外观更新","删除")) { ask(it,chosen) }
        }
        TextButton(enabled=!busy,onClick=::returnToList) {Text("返回列表")}
    }
    }
    }
    if(writing.isNotEmpty()) {
        val naming=writing=="保存" || writing=="重命名"
        val unique=label.trim().isNotEmpty() && label.trim() !in all
        AlertDialog(onDismissRequest={writing=""},shape=com.afyzfur.afyzhub.ui.theme.AppShapeTokens.SettingsGroup,containerColor=studioDialogColor(),title={Text(writing,style=MaterialTheme.typography.titleMedium)},text={
            if(naming) TextField(label,{label=it.take(48)},label={Text("不重复的方案名")},singleLine=true,colors=editorColors(),shape=MaterialTheme.shapes.small)
            else Text("确认对个人方案「$title」执行此操作？")
        },confirmButton={ TextButton(enabled=!busy && (!naming || unique),onClick={
            val newName=label.trim()
            if(writing=="保存") persist(data,newName) else {
                val op=writing
                runTask {
                    val key=requireNotNull(chosen)
                    repo.editStudio { s ->
                        val plans=when(op) {
                            "删除" -> s.plans-key
                            "重命名" -> (s.plans-key)+(newName to s.plans.getValue(key))
                            else -> s.plans+(key to current)
                        }
                        s.copy(plans=plans)
                    }
                    selection=null;writing="";"已$op"
                }
            }
        }) {Text("确认")} },dismissButton={TextButton(onClick={writing=""}) {Text("取消")}})
    }
    if(export) AlertDialog(onDismissRequest={export=false;resources=emptySet()},containerColor=studioDialogColor(),shape=MaterialTheme.shapes.medium,title={Text("导出 · $title",style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text("默认只包含参数。请确认所选文件可以分享。")
            Column(Modifier.clip(MaterialTheme.shapes.small).background(studioAccent().copy(alpha=.055f))) {
                for((key,text) in mapOf("wall" to "浅色与深色壁纸","userImage" to "用户头像","aiImage" to "AI 头像","fonts" to "本地字体（我有分享权限）")) {
                    ToggleLine(text,key in resources) {resources=resources.toggle(key)}
                }
            }
        }
    },confirmButton={TextButton(onClick={save.launch("AfyzHub.afyztheme")},enabled=!busy){Text("选择文件")}},dismissButton={TextButton(onClick={export=false;resources=emptySet()}){Text("取消")}})
    if(applying) {
        val list=conversationList()
        val selected=data.filter { (k,v) ->
            val f=schema.getValue(k)
            f.group in categories && (destination==null || f.local) && (f.kind!="image" || (images && v.isNotEmpty())) &&
                !(k.endsWith(".bg") && v=="图片" && (!images || data[k.replace(".bg",".wall")].isNullOrEmpty()))
        }
        AlertDialog(onDismissRequest={applying=false},containerColor=studioDialogColor(),shape=MaterialTheme.shapes.medium,title={Text("应用 · $title",style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)},text={
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PlanTarget(list,destination,id!=null) { destination=it }
                Spacer(Modifier.height(8.dp))
                val presets=mapOf("全部" to docs.toSet(),"仅配色" to setOf("colors","inks"),"仅排版" to setOf("type"))
                Options(presets.keys.toList(),presets.entries.firstOrNull { it.value==categories }?.key.orEmpty()) { categories=presets.getValue(it) }
                Column(Modifier.padding(vertical=8.dp).fillMaxWidth().clip(MaterialTheme.shapes.small)
                    .background(studioAccent().copy(alpha=.055f)).testTag("plan-categories")) {
                    docs.forEach { k -> ToggleLine(AppearanceSection.fromId(k).title,k in categories) {categories=categories.toggle(k)} }
                    ToggleLine("替换方案中附带的头像和壁纸",images){images=!images}
                }
                Text("仅更改所选分类的 ${selected.size} 项。未附带的图片文件保持不变；背景类型会随背景分类变化。",
                    modifier=Modifier.padding(top=4.dp,bottom=8.dp),style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={TextButton(enabled=!busy && selected.isNotEmpty() && (destination==null || list.any { it.id==destination }),onClick={persist(selected,null)}) {Text("确认应用")}},dismissButton={TextButton(onClick={applying=false}){Text("取消")}})
    }
}
