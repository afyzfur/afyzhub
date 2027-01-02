package com.afyzfur.afyzhub.ui.settings

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restore
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import com.afyzfur.afyzhub.ui.motionMillis
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.image.ImageStore
import com.afyzfur.afyzhub.data.repository.ChatRepository
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.domain.model.ConversationItem
import com.afyzfur.afyzhub.ui.theme.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable
internal fun conversationList():List<ConversationItem> {
    val flow=remember { org.koin.java.KoinJavaComponent.get<ChatRepository>(ChatRepository::class.java).getConversationItems() }
    return flow.collectAsState(initial=emptyList()).value
}

@Composable
internal fun SessionLook(id:Long,repo:SettingsRepository,prefs:UiPreferences,section:String?,open:(String)->Unit,back:()->Unit) {
    val name=conversationList().firstOrNull { it.id==id }?.title ?: "会话 $id"
    if(section==null) AppearanceHomeScreen(back,{ open(it.id) },prefs,id,name)
    else StudioPage(AppearanceSection.fromId(section),repo,prefs,id,{},name,back)
}

// Start a new material surface only at a change of purpose, not for each field.
private fun sectionBreak(group:String,key:String):String? = when(group) {
    "motion" -> when(key) { "fade"->"流式文字"; "modelTick"->"触感反馈"; else->null }
    "type" -> when(key) { "scale"->"字号与比例"; "leading"->"正文排版"; else->null }
    "messages" -> when(key) { "aiBubble"->"AI 气泡"; "translationMode"->"翻译结果"; "userInk"->"颜色与透明度"; else->null }
    "avatars" -> if(key=="aiVisible") "AI 头像" else null
    "info" -> if(key=="copy") "快捷操作" else null
    "input" -> when(key) { "floating"->"输入栏"; "titleInk"->"文字与控件颜色"; else->null }
    "layout" -> if(key=="drawerWidth") "会话抽屉" else null
    "background" -> when(key) { "start"->"颜色与渐变"; "fit"->"图片显示"; else->null }
    "opacity" -> when(key) { "topSee"->"透视强度"; "userAlpha"->"消息不透明度"; else->null }
    "inks" -> when(key) { "page"->"基础界面"; "userInk"->"消息与信息"; "heading"->"Markdown 与内容"; "editInk"->"顶栏与输入"; else->null }
    else -> null
}

@Composable
internal fun StudioPage(section:AppearanceSection,repo:SettingsRepository,prefs:UiPreferences,id:Long?,open:(Long)->Unit,name:String?=null,back:()->Unit) {
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val actualDark=LocalLook.current.dark
    var dark by rememberSaveable { mutableStateOf(actualDark) }
    var forced by rememberSaveable { mutableStateOf(false) }
    val previewDark=if(forced) dark else actualDark
    val side=if(previewDark) "dark." else "light."
    val writes = remember(id) { mutableStateListOf<PendingLook>() }
    val state=prefs.studio
    val pending = writes.filter { it.revision > state.revision }
    val optimistic = remember(prefs,id,pending) {
        val values = prefs.look.values
        var changes = state.overrides(id)
        for (edit in pending) changes = changes - edit.remove + edit.add
        if (id == null) prefs.copy(look=prefs.look.copy(values=values+changes),studio=state.copy(global=changes))
        else prefs.copy(studio=state.copy(sessions=state.sessions+(id to changes)))
    }
    val stored=remember(optimistic,id,previewDark) { optimistic.resolve(id,previewDark) }
    var draft by remember { mutableStateOf<Fields>(emptyMap()) }
    var target by remember { mutableStateOf(section.id) }
    val previewState=remember(stored) { derivedStateOf { if(draft.isEmpty()) stored else stored.resolve(null,previewDark,draft) } }
    val sample by previewState
    var color by remember { mutableStateOf<Field?>(null) }
    var shown by rememberSaveable { mutableStateOf(true) }
    var notice by remember { mutableStateOf("") }
    var replay by remember { mutableIntStateOf(0) }
    val group=section.id
    val local=id!=null
    val controls=remember(group,local) { fields.filter { it.group==group && (!local || it.local) } }
    val visibleFields=remember(group,local,side) {
        val shared=when(group) {
            "messages" -> listOf("userInk","userPlate","aiInk","aiPlate","userAlpha","aiAlpha")
            "input" -> listOf("titleInk","summaryInk","editInk","hint","cursor","handle","selection","effort","plus","expand","send","arrow","stop","inputBg")
            else -> emptyList()
        }.map { schema.getValue(if(it.endsWith("Alpha")) it else side+it) }
        (controls+shared).filter { field ->
            val k=field.key
            (!k.contains('.') || k.startsWith(side)) && (k!="black" || previewDark)
        }
    }
    val sections=remember(visibleFields) {
        var heading=""
        visibleFields.groupBy { field ->
            sectionBreak(group,field.key.substringAfter('.'))?.let { heading=it }
            heading
        }
    }
    LaunchedEffect(state.revision,writes.toList()) { writes.removeAll { it.revision <= state.revision } }
    fun commit(add:Fields,remove:Set<String> = emptySet(),decorate:(Studio)->Studio={it}) {
        val visible=optimistic.studio.overrides(id)
        val allowed=add.filterKeys { !local || schema[it]?.local==true }
        if(remove.isEmpty() && allowed.isNotEmpty() && allowed.all { visible[it.key]==it.value } && color==null) {
            draft=emptyMap()
            return
        }
        val edit=PendingLook(allowed,remove)
        writes.add(edit)
        val result=repo.saveStudio { decorate(it.change(id,allowed,remove)) }
        draft=emptyMap()
        scope.launch {
            try {
                val revision=result.await()
                val index=writes.indexOf(edit)
                if(index>=0) writes[index]=PendingLook(allowed,remove,revision)
            } catch(cancel:CancellationException) { throw cancel }
            catch(_:Exception) { writes.remove(edit);notice="外观保存失败，已恢复上次保存的设置" }
        }
    }
    fun reset(keys:Set<String>) {
        if(local) commit(emptyMap(),keys) else commit(defaults.filterKeys { it in keys })
    }
    fun set(key:String,value:String) {
        target=previewTarget(group,key)
        val updates=mutableMapOf(key to value)
        if(key.endsWith(".palette")) updates[side+"dynamic"]="0"
        if(key=="black" && previewDark && stored.look["dark.page"].isNotEmpty()) updates["dark.page"]=""
        if(key=="mode") forced=false
        if(key=="clear" && value=="0") updates["deep"]="0"
        if(key=="deep" && value=="1") updates["clear"]="1"
        commit(updates)
    }
    var imageKey by rememberSaveable { mutableStateOf("") }
    var crop by remember { mutableStateOf(false) }
    fun purpose()=when(imageKey) { "userImage" -> ImageStore.Purpose.USER_AVATAR; "aiImage" -> ImageStore.Purpose.ASSISTANT_AVATAR; else -> ImageStore.Purpose.CHAT_BACKGROUND }
    fun image(result:ImageStore.Result) {
        when(result) {
            is ImageStore.Result.Failure -> notice=result.reason
            is ImageStore.Result.Success -> commit(if(imageKey.endsWith("wall")) mapOf(imageKey to result.path,imageKey.replace("wall","bg") to "图片") else mapOf(imageKey to result.path))
        }
    }
    val pickImage=rememberLauncherForActivityResult(GetContent()) { uri -> if(uri!=null) scope.launch { image(ImageStore(context).save(uri,purpose())) } }
    if(crop) ImageCropDialog(stored.look[imageKey],0L,{a,b,c,d ->
        crop=false;scope.launch { image(ImageStore(context).crop(purpose(),a,b,c,d,stored.look[imageKey])) }
    },{crop=false})
    val pickFont=rememberLauncherForActivityResult(OpenDocument()) { uri -> if(uri!=null) scope.launch {
        try {
            val font=withContext(Dispatchers.IO) { importFont(context,uri) }
            repo.editStudio { it.copy(fonts=it.fonts+font) }; notice="已导入 ${font.second}，请在对应区域选择"
        } catch(e:Exception) { notice="字体未导入：${e.message}" }
    } }
    val action=if(local) "跟随全局" else "恢复默认"
    var confirm by remember { mutableStateOf<String?>(null) }
    val canvas=if(previewDark==actualDark) stored else remember(optimistic,id,actualDark) { optimistic.resolve(id,actualDark) }
    StudioCanvas(canvas) {
    confirm?.let { operation ->
        val used=state.uses(operation)
        AlertDialog(onDismissRequest={confirm=null},shape=AppShapeTokens.SettingsGroup,containerColor=studioDialogColor(),title={Text(when(operation) {
            "reset" -> if(local) "此会话全部跟随全局？" else "重置全部全局外观？"
            "group" -> "${section.title} · $action？"
            else -> if(used) "字体仍被引用，不能删除" else "删除 ${state.fonts[operation]}？"
        })},text={ Text(if(used) "请先更换全局、独立会话及已保存方案中的字体。" else "不会修改聊天、模型或已存主题方案。") },confirmButton={
            if(!used) TextButton(onClick={
                confirm=null
                when(operation) {
                    "reset" -> reset(schema.keys)
                    "group" -> reset(controls.map { it.key }.toSet())
                    else -> scope.launch {
                        repo.editStudio { check(!it.uses(operation));it.copy(fonts=it.fonts-operation) }
                        withContext(Dispatchers.IO) { java.io.File(operation).delete() }
                    }
                }
            }) { Text("确认") }
        },dismissButton={TextButton(onClick={confirm=null}) { Text("取消") }})
    }
        val fontScale=androidx.compose.ui.platform.LocalDensity.current.fontScale
        val narrow=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp/fontScale < 350
        val short=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp/fontScale < 510
        val pageScroll=rememberScrollState()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            StudioHeader(if(local) "${section.title} · $name" else section.title,back)
            if(local) Text("仅此会话 · 未单独设置的项目跟随全局",Modifier.padding(horizontal=20.dp),style=MaterialTheme.typography.bodySmall)
            // In landscape / large type let the whole group scroll, never compress the
            // preview or leave an unreachable list below a fixed header.
            Column(Modifier.weight(1f).clipToBounds().then(if(short) Modifier.verticalScroll(pageScroll) else Modifier)) {
            if(controls.isNotEmpty()) {
                LivePreview(previewState,target,shown,{shown=!shown},action) { confirm="group" }
            }
            val noticeMs=motionMillis(165)
            val list=if(short) Modifier else Modifier.weight(1f).clipToBounds().verticalScroll(pageScroll)
            Column(list.fillMaxWidth().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                AnimatedVisibility(notice.isNotEmpty(),enter=fadeIn(tween(noticeMs))+expandVertically(tween(noticeMs)),exit=fadeOut(tween(noticeMs))+shrinkVertically(tween(noticeMs))) {
                    Text(notice,color=MaterialTheme.colorScheme.primary)
                }
                when(group) {
                    "sessions" -> {
                        val list=conversationList().sortedByDescending { it.id in state.sessions }
                        if(list.isEmpty()) Text("暂无会话")
                        for(item in list) key(item.id) {
                            SessionCard(item.id,item.title,state.sessions[item.id]?.size ?: 0,open)
                        }
                    }
                    "plans","transfer" -> PlanPanel(group,repo,stored,id)
                    "reset" -> StudioGroup {
                        Column(Modifier.fillMaxWidth().settingsRowClickable { confirm="reset" }.padding(16.dp)) {
                            Text(if(local) "此会话全部跟随全局" else "恢复全部全局外观",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.titleSmall)
                            Text("不会修改聊天、模型或已存主题方案。",Modifier.padding(top=4.dp),color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                        }
                    }
                    "colors","inks","background" -> {
                        Options(listOf("浅色","深色"),if(previewDark) "深色" else "浅色") { dark=it=="深色";forced=true }
                        if(group=="colors") {
                            Text("区域自选颜色优先，其次为 Android 12+ 动态色，最后为内置配色。选择配色自动关闭该侧动态色。",style=MaterialTheme.typography.bodySmall)
                            TextButton(onClick={
                                val other=if(previewDark) "light." else "dark."
                                commit(fields.filter { it.key.startsWith(side) && it.group in setOf("colors","inks") }.associate { other+it.key.removePrefix(side) to stored.look[it.key] })
                            }) { Text("复制此侧配色到另一侧") }
                        }
                        if(group=="background") {
                            val gradients=if(previewDark) listOf("#FF171B2F" to "#FF392C43","#FF102D2F" to "#FF182625","#FF322421" to "#FF201F26") else listOf("#FFE8F0FF" to "#FFFFEDF6","#FFEDFAEB" to "#FFE1F4F9","#FFFFEADD" to "#FFF4F3FE")
                            val labels=listOf("暮光","青岚","暖霞")
                            val look=stored.look
                            val active=gradients.indexOfFirst { (start,end) -> look[side+"bg"]=="线性渐变" && look[side+"middle"].isBlank() && look[side+"start"]==start && look[side+"end"]==end }
                            Options(labels,labels.getOrNull(active) ?: "自定义") { val pair=gradients[labels.indexOf(it)];commit(mapOf(side+"bg" to "线性渐变",side+"start" to pair.first,side+"end" to pair.second,side+"middle" to "")) }
                            if(previewDark) {
                                val levels=mapOf("纯黑" to "0","近黑" to "10","深灰" to "24","柔灰" to "38")
                                val level=levels.entries.firstOrNull { look["dark.page"].isBlank() && it.value==look["black"] }?.key
                                Options(levels.keys.toList(),level ?: "自定义") { commit(mapOf("black" to levels.getValue(it),"dark.page" to "")) }
                            }
                        }
                    }
                    "type" -> {
                        val reading=readingStyles.entries.firstOrNull { e -> e.value.all { stored.look[it.key]==it.value } }?.key ?: "自定义"
                        Options(readingStyles.keys.toList(),reading) { target="type";commit(readingStyles.getValue(it)) }
                        TextButton(onClick={pickFont.launch(arrayOf("*/*"))}) { Text("导入 TTF / OTF · 最大 24 MB") }
                        Text("中文缺字由系统回退。选择字体即可在上方预览。",style=MaterialTheme.typography.bodySmall)
                        if(state.fonts.isNotEmpty()) StudioGroup {
                            state.fonts.forEach { (path,label) ->
                                Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                    LookTheme(stored.look.copy(values=stored.look.values+("font" to path))) {
                                        Text("$label · 中文 Aa 0123，。",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
                                    }
                                    TextButton(onClick={confirm=path}) { Text("删除") }
                                }
                            }
                        }
                    }
                    "messages" -> StudioGroup {
                        Column(Modifier.padding(horizontal=14.dp,vertical=8.dp)) {
                            for(prefix in listOf("user","ai")) {
                                StudioHeading(if(prefix=="user") "用户气泡" else "AI 气泡")
                                val shapes=listOf("默认圆润","小圆角","大圆角","轻直角","非对称","纯文字")
                                val radii=listOf(20,10,30,3,20,20)
                                val selected=when {
                                    !stored.look.on(prefix+"Bubble") -> "纯文字"
                                    stored.look.on(prefix+"Mirror") -> "非对称"
                                    else -> shapes.getOrNull(radii.indexOf(stored.look.n(prefix+"Corner"))) ?: "自定义"
                                }
                                Options(shapes,selected) {
                                    target="messages"
                                    commit(mapOf(prefix+"Bubble" to if(it=="纯文字") "0" else "1",prefix+"Mirror" to if(it=="非对称") "1" else "0",prefix+"Corner" to radii[shapes.indexOf(it)].toString()))
                                }
                            }
                        }
                    }
                    "layout" -> Options(densities.keys.toList(),densities.entries.firstOrNull { e -> e.value.all { stored.look[it.key]==it.value } }?.key ?: "自定义") { commit(densities.getValue(it)) }
                    "motion" -> StudioGroup(Modifier.testTag("motion-demo")) {
                        if(!local) Box(Modifier.padding(horizontal=10.dp).padding(top=5.dp)) {
                            val presets=mapOf("快速" to "145","标准" to "100","舒缓" to "70")
                            val speed=sample.look["speed"]
                            Options(presets.keys.toList(),presets.entries.firstOrNull { it.value==speed }?.key ?: "自定义") {
                                set("speed",presets.getValue(it));replay++
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(start=16.dp,end=6.dp,bottom=3.dp),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f).clipToBounds()) { MotionSample(sample.look,replay) }
                            TextButton(onClick={replay++}) {
                                Icon(Icons.Default.Replay,null,Modifier.size(17.dp),tint=studioAccent())
                                Text("重播示例",Modifier.padding(start=4.dp),color=studioAccent(),style=MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                if(group=="messages") Options(listOf("浅色","深色"),if(previewDark) "深色" else "浅色") { dark=it=="深色";forced=true }
                for((heading,items) in sections) {
                    if(heading.isNotEmpty()) StudioHeading(heading)
                    StudioGroup(Modifier.testTag("studio-block-${items.first().key}")) {
                    for(field in items) key(field.key) {
                        val k=field.key
                        val value by remember(k,stored) { derivedStateOf { draft[k] ?: stored.look[k] } }
                        val own=k in optimistic.studio.overrides(id)
                        Column(Modifier.fillMaxWidth().testTag("look-$k")) {
                            StudioFieldHeader(field,value,own,local,narrow,
                                reset={target=previewTarget(group,k);reset(setOf(k))},
                                chooseColor={target=previewTarget(group,k);color=field},
                                toggle={set(k,if(it) "1" else "0")})
                            if(field.kind!="flag" && field.kind!="color") Column(Modifier.fillMaxWidth().padding(horizontal=14.dp).padding(bottom=5.dp)) {
                            when(field.kind) {
                                "number" -> StudioSlider(field,value,{ number ->
                                    target=previewTarget(group,k);draft=mapOf(k to number.toString())
                                },{ draft[k]?.let {set(k,it)} },{if(k in draft) draft=emptyMap()})
                                "pick" -> Options(field.choices,value,{ labels[it] ?: it }) { set(k,it) }
                                "palette" -> StudioPalette(value,previewDark) { set(k,it) }
                                "image" -> Row(Modifier.horizontalScroll(rememberScrollState())) {
                                    TextButton(onClick={imageKey=k;pickImage.launch("image/*")}) { Text(if(value.isEmpty()) "选择图片" else "更换") }
                                    if(value.isNotEmpty()) {
                                        TextButton(onClick={imageKey=k;crop=true}) { Text("裁剪副本") }
                                        TextButton(onClick={set(k,"")}) { Text("移除") }
                                    }
                                }
                                "font" -> Options(familyNames.filter { k!="font" || it!="跟随" } + state.fonts.keys,value,{ state.fonts[it] ?: it }) {set(k,it)}
                            }
                            }
                        }
                    }
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
            }
        }
    color?.let { field ->
        fun close() { color=null;draft=emptyMap() }
        LookTheme(sample.look) {
                ColorPanel(field,stored,{draft=mapOf(field.key to it)},{value,star ->
                commit(mapOf(field.key to value)) { old -> old.copy(
                    recent=(listOf(value)+old.recent).distinct().take(16),stars=if(star) (old.stars+value).distinct() else old.stars-value) }
                close()
            },{reset(setOf(field.key));close()},::close)
        }
    }
    }
}
private val labels=mapOf("dim" to "遮罩","blur" to "模糊","both" to "模糊与遮罩","system" to "跟随系统","light" to "浅色","dark" to "深色","fade" to "渐隐","slide" to "滑入","zoom" to "缩放淡入","none" to "无动画")

@Composable
private fun MotionSample(look:Look,replay:Int) {
    val mode=look["animation"]
    val progress=remember { Animatable(1f) }
    val ink=remember { Animatable(1f) }
    LaunchedEffect(replay,mode,look.on("fade")) {
        if(mode=="none") {
            progress.snapTo(1f);ink.snapTo(1f)
        } else {
            progress.snapTo(0f)
            ink.snapTo(if(look.on("fade")) look.fraction("visible") else 1f)
            launch { progress.animateTo(1f,tween((320/look.fraction("speed")).toInt())) }
            if(look.on("fade")) ink.animateTo(1f,tween(look.n("duration")))
        }
    }
    Text("新的文字正在出现…",Modifier.graphicsLayer {
        val remaining=1f-progress.value
        translationX=if(mode=="slide") -size.width*remaining else 0f
        scaleX=if(mode=="zoom") 1f-remaining*.08f else 1f
        scaleY=scaleX
        alpha=if(mode=="none") 1f else ink.value*(if(mode=="slide") 1f else progress.value)
    },style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
}

private class PendingLook(val add:Fields,val remove:Set<String>,val revision:Long=Long.MAX_VALUE)

internal fun previewTarget(group:String,key:String):String = when(val field=key.substringAfter('.')) {
    "modelSee","thinkSee","hint","stop","expanded","lines" -> field
    "translationMode","translationBubble","translationPlate","translationInk","translationAlpha","translationSize","translationCorner","translationPadding","translationGap" -> "translation"
    "actionsGap","actionGap" -> "info"
    "userAction" -> "userActions"
    "drawerWidth","drawerTitle","drawerNote","drawerSummary","drawerGap","drawerCorner","drawerX","drawerY" -> "drawer"
    "safeTop","safeBottom","edge","maxWidth","gap","headerGap" -> "layout"
    "titleSize","topClear","summary","topSize","summarySize","titleGap","topX","topGap","floating","inputRadius","inputX","inputY","inset","tool","toolGap" -> "input"
    "userfont","userSize","userInk","userPlate","userAlpha","userTime" -> "user"
    "editfont","editSize","editInk","inputBg","inputSee","effort","plus","send","arrow","expand","cursor","handle","selection","titleInk","summaryInk","topSee","clear","deep" -> "input"
    "codefont","codeSize","inline","inlineBg","heading","codeBg","codeInk" -> "code"
    "thinkfont","thinkSize","thought","thinkBg","thinkInk" -> "think"
    "search","searchInk","searchBg" -> "search"
    "link","rule","quote" -> "quote"
    "cell","head","grid" -> "table"
    "aiAlpha","aiPlate","aiInk" -> "messages"
    "stats","action","aiTime","statsSize","timeSize","modelSize","modelInk" -> "info"
    "accent","selected","page","card","text","sub","icon" -> "colors"
    else -> group
}

// Observe continuous drafts here, not in the screen that builds the entire field list.
@Composable
private fun LivePreview(state:State<UiPreferences>,target:String,shown:Boolean,toggle:()->Unit,action:String,reset:()->Unit) {
    CollapsiblePreview(state.value,target,shown,toggle,action,reset)
}

@Composable
internal fun CollapsiblePreview(sample:UiPreferences,target:String,shown:Boolean,toggle:()->Unit,action:String,reset:()->Unit) {
    val duration=motionMillis(210)
    val rotation by animateFloatAsState(if(shown) 180f else 0f,tween(duration),label="preview-toggle")
    AnimatedVisibility(visible=shown,enter=expandVertically(tween(duration),expandFrom=Alignment.Top)+fadeIn(tween(duration)),
        exit=shrinkVertically(tween(duration),shrinkTowards=Alignment.Top)+fadeOut(tween(duration))) {
        StudioPreview(sample,target)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
        TextButton(onClick=toggle,modifier=Modifier.testTag("studio-toggle"),contentPadding=PaddingValues(horizontal=8.dp)) {
            Icon(Icons.Default.KeyboardArrowDown,null,Modifier.size(18.dp).rotate(rotation),tint=studioAccent())
            Text(if(shown) "收起预览" else "展开预览",style=MaterialTheme.typography.labelLarge,color=studioAccent())
        }
        Spacer(Modifier.weight(1f))
        val ink=MaterialTheme.colorScheme.onSurfaceVariant
        val shape = RoundedCornerShape(12.dp)
        TextButton(onClick=reset,shape=shape,colors=ButtonDefaults.textButtonColors(containerColor=ink.copy(alpha=.055f)),contentPadding=PaddingValues(horizontal=10.dp,vertical=5.dp)) {
            Icon(Icons.Default.Restore,null,Modifier.size(16.dp),tint=ink)
            Text(action,Modifier.padding(start=4.dp),style=MaterialTheme.typography.labelMedium,color=ink)
        }
    }
}

@Composable
internal fun SessionCard(id:Long,title:String,count:Int,open:(Long)->Unit) {
    StudioGroup(Modifier.testTag("appearance-session-$id")) {
        Column(Modifier.fillMaxWidth().settingsRowClickable { open(id) }.padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(if(count>0) "独立 $count 项" else "跟随全局",style=MaterialTheme.typography.bodySmall,
                color=if(count>0) studioAccent() else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun StudioSlider(field:Field,value:String,preview:(Int)->Unit,commit:()->Unit,cancel:()->Unit) {
    val range=checkNotNull(field.range)
    val source=remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    var dragging by remember { mutableStateOf(false) }
    var displayed by remember { mutableFloatStateOf(value.toFloat()) }
    var lastDrag by remember { mutableStateOf<Int?>(null) }
    val onCancel by rememberUpdatedState(cancel)
    val onCommit by rememberUpdatedState(commit)
    var cancelled by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.collect { interaction ->
            when(interaction) {
                is androidx.compose.foundation.interaction.DragInteraction.Start -> { dragging=true;cancelled=false }
                is androidx.compose.foundation.interaction.DragInteraction.Stop -> dragging=false
                is androidx.compose.foundation.interaction.DragInteraction.Cancel -> { dragging=false;lastDrag=null;cancelled=true;onCancel() }
                is androidx.compose.foundation.interaction.PressInteraction.Press -> { cancelled=false;lastDrag=null }
            }
        }
    }
    // A drag owns the rendered value through release. Animate only discrete changes;
    // there is no second thumb position waiting to catch up when the drag stops.
    val ms=motionMillis(105)
    val direct=dragging || lastDrag==value.toInt()
    val goal=if(direct) null else value.toFloat()
    LaunchedEffect(goal,ms) {
        if(goal==null) return@LaunchedEffect
        if(ms==0) displayed=goal
        else if(displayed!=goal) animate(displayed,goal,animationSpec=tween(ms)) { position,_ -> displayed=position }
    }
    StudioTrack(if(direct) value.toFloat() else displayed,{ raw ->
        val k=field.key
        val number=raw.roundToInt().let {
            if(k.endsWith("Width") && k!="drawerWidth" && it in 1..159) (if(it<80) 0 else 160)
            else if(k=="titleSize" && it in 1..9) (if(it<5) 0 else 10) else it
        }
        if(dragging) {
            lastDrag=number
            displayed=number.toFloat()
        }
        if(number!=value.toInt()) preview(number)
    },range.first.toFloat()..range.last.toFloat(),source) {
        if(!cancelled) onCommit()
    }
}
