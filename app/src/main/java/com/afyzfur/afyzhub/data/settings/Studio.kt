package com.afyzfur.afyzhub.data.settings

import androidx.datastore.preferences.core.stringPreferencesKey
import com.afyzfur.afyzhub.ui.theme.ThemePalette
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

typealias Fields = Map<String, String>
internal val studioKey = stringPreferencesKey("appearance.studio.v1")
internal fun readStudio(raw: String?): Studio {
    if(raw==null) return Studio()
    val stored=Json.decodeFromString<Studio>(raw)
    // Old presets/reset wrote the entire input group, whereas a manual slider edit
    // writes a sparse override. Preserve ambiguous values and saved personal themes.
    fun migrate(values:Fields):Fields {
        if(values["expanded"] !in listOf("42","70") || "translationMode" in values) return values
        val baseline=defaults.filterKeys { !it.contains("translation") && it!="expanded" }
        if(!baseline.all { values[it.key]==it.value }) return values
        return values+("expanded" to defaults.getValue("expanded"))
    }
    return stored.copy(global=migrate(stored.global),sessions=stored.sessions.mapValues { migrate(it.value) })
}

@Serializable
data class Studio(
    val global: Fields = emptyMap(),
    val sessions: Map<Long, Fields> = emptyMap(),
    val plans: Map<String, Fields> = emptyMap(),
    val fonts: Map<String, String> = emptyMap(),
    val recent: List<String> = emptyList(),
    val stars: List<String> = emptyList(),
    // Acknowledge optimistic UI changes only once the matching DataStore emission is visible.
    val revision: Long = 0L
) {
    fun encode() = Json.encodeToString(this)
    fun overrides(id: Long?) = if (id == null) global else sessions[id].orEmpty()
    fun change(id: Long?, add: Fields = emptyMap(), remove: Set<String> = emptySet()): Studio {
        val updated = overrides(id) - remove + add
        return when {
            id == null -> copy(global = updated)
            updated.isEmpty() -> copy(sessions = sessions - id)
            else -> copy(sessions = sessions + (id to updated))
        }
    }
    fun uses(path: String) = global.containsValue(path) || sessions.values.any { it.containsValue(path) } || plans.values.any { it.containsValue(path) }
}

/** Schema is shared by the controls, reset operations and package whitelist. */
data class Field(val group: String, val key: String, val title: String, val initial: String,
                 val range: IntRange? = null, val choices: List<String> = emptyList(), val kind: String = "number") {
    val local get() = !key.startsWith("drawer") && key !in setOf("animation", "speed", "scale", "font", "mode")
    fun accepts(value: String): Boolean = when (kind) {
        "number" -> value.toIntOrNull()?.let { range?.contains(it) } == true
        "color" -> value.isEmpty() || value.matches(Regex("#[A-Fa-f0-9]{8}"))
        "font" -> value in familyNames
        "image" -> value.isEmpty()
        "palette" -> ThemePalette.entries.any { it.id == value }
        else -> value in choices
    }
}
val familyNames = listOf("跟随", "系统", "无衬线", "衬线", "等宽")
val sides = listOf("light.", "dark.")
val fields = buildList<Field> {
    var group = "colors"
    fun n(k: String, t: String, d: Int, r: IntRange) { add(Field(group,k,t,d.toString(),r)) }
    fun pick(k: String, t: String, values: String, d: String = values.substringBefore('|')) {
        add(Field(group,k,t,d,choices=values.split('|'),kind="pick"))
    }
    fun flag(k: String, t: String, on: Boolean = true) { add(Field(group,k,t,if (on) "1" else "0",choices=listOf("0","1"),kind="flag")) }
    fun resource(k: String, t: String) { add(Field(group,k,t,"",kind="image")) }
    fun colors(names: String) { names.split(' ').forEach { item -> sides.forEach { side ->
        add(Field(group,side + item.substringBefore(':'),item.substringAfter(':'),"",kind="color"))
    } } }
    pick("mode","颜色模式","system|light|dark")
    sides.forEach { side ->
        flag(side+"dynamic","Android 12+ 动态取色")
        add(Field(group,side+"palette","内置配色","graphite",kind="palette"))
    }
    group = "inks"
    colors("page:页面 card:卡片 text:主要文字 sub:辅助文字 icon:通用图标 accent:强调色 selected:选中区域")
    colors("userInk:用户正文 userPlate:用户气泡 userTime:用户时间 aiInk:AI正文 aiPlate:AI气泡 aiTime:AI时间 modelInk:模型名 userAction:用户操作 action:AI操作 stats:统计")
    colors("heading:标题 link:链接 quote:引用 rule:引用线 inline:行内代码 inlineBg:行内底色 codeInk:代码 codeBg:代码底色 head:表头 cell:表格正文 grid:表格分隔 thinkInk:思考文字 thinkBg:思考背景 searchInk:搜索文字 searchBg:搜索背景")
    colors("editInk:输入正文 hint:占位提示 cursor:光标 handle:选区手柄 selection:选区背景 effort:思考档位 plus:附件 expand:展开收起 send:发送底色 arrow:发送箭头 stop:停止按钮 inputBg:输入底色 titleInk:顶栏标题 summaryInk:顶栏摘要")
    group = "type"
    for ((k,t) in mapOf("" to "全局", "user" to "用户", "ai" to "AI", "edit" to "输入", "think" to "思考", "code" to "代码")) {
        add(Field(group,k+"font",t+"字体",when(k){"code" -> "等宽"; "" -> "无衬线"; else -> "跟随"},kind="font"))
    }
    n("scale","全局缩放 %",100,85..130)
    n("userSize","用户 sp",16,12..28); n("aiSize","AI sp",16,12..28); n("editSize","输入 sp",16,12..24)
    n("thinkSize","思考 sp",13,11..24); n("modelSize","模型 sp",15,12..20); n("timeSize","时间 sp",12,10..16)
    n("statsSize","统计 sp",11,10..16); n("codeSize","代码 sp",13,10..22)
    n("leading","正文行高 %",163,115..200); n("para","段距 dp",6,0..24); n("tracking","字距 × 0.1sp",0,-5..20)
    pick("weight","正文字重","细体|常规|中等|半粗|粗体","常规")
    group = "messages"
    for ((k,t) in mapOf("user" to "用户", "ai" to "AI")) {
        flag(k+"Bubble",t+"气泡"); flag(k+"Mirror",t+"非对称",false)
        n(k+"Corner",t+"圆角",20,0..32); n(k+"X",t+"横向内边距",18,0..32); n(k+"Y",t+"纵向内边距",13,0..28)
        n(k+"Width",t+"最大宽度 dp（0 自动）",if(k=="user") 320 else 0,0..960)
    }
    pick("translationMode","显示方式","追加到下方|替换原文")
    flag("translationBubble","显示译文气泡")
    colors("translationPlate:译文背景色 translationInk:译文文字颜色")
    n("translationAlpha","气泡不透明度 %",100,0..100)
    n("translationSize","译文字号 sp",16,12..28)
    n("translationCorner","气泡圆角 dp",18,0..36)
    n("translationPadding","内容内边距 dp",12,0..28)
    n("translationGap","与原文间距 dp",8,0..32)
    group = "info"
    pick("date","时间格式","完整含秒|完整无秒|月日时分|时分|时分秒|智能|隐藏")
    for ((k,t) in mapOf("prompt" to "输入 Token", "output" to "输出 Token", "rate" to "生成速度", "latency" to "回复耗时", "cache" to "缓存量", "hit" to "命中率", "compact" to "精简数值", "copy" to "复制", "retry" to "重新生成", "speech" to "朗读", "translate" to "翻译")) flag(k,t)
    group = "avatars"
    for ((k,t) in mapOf("user" to "用户", "ai" to "AI")) {
        flag(k+"Visible",t+"头像"); resource(k+"Image",t+"图片"); n(k+"Avatar",t+"尺寸",if(k=="user")32 else 30,20..56)
        pick(k+"Shape",t+"形状","圆形|圆角方形|方形|自定义"); n(k+"Radius",t+"自定义圆角",10,0..28); n(k+"Blur",t+"模糊 %",0,0..100)
    }
    n("avatarGap","头像与文字间距",7,4..20)
    group = "background"
    sides.forEach { side ->
        pick(side+"bg","背景类型","跟随主题|图片|纯色|线性渐变|径向渐变")
        resource(side+"wall","聊天壁纸")
    }
    colors("start:起始/纯色 middle:中间色 end:结束色 mask:遮罩颜色")
    pick("direction","渐变方向","纵向|横向|左上至右下|右上至左下")
    pick("fit","图片填充","裁切|适应|拉伸"); pick("position","图片位置","居中|上|下|左|右")
    pick("effect","图片效果","dim|blur|both"); n("blur","模糊 %",40,0..100); n("dim","遮罩 %",35,0..100)
    n("black","深色页面亮度",0,0..48)
    group = "input"
    flag("topClear","顶栏透明"); flag("summary","显示摘要"); n("topSize","顶栏最小高度",48,44..80)
    n("titleSize","标题 sp（0 自动）",0,0..24); n("summarySize","摘要 sp",13,10..20); n("titleGap","标题摘要间距",0,0..12)
    n("topX","顶栏左右留白",14,0..32); n("topGap","双气泡距离",8,0..24)
    flag("floating","悬浮输入栏",false); n("inputRadius","输入圆角（-1 自动）",-1,-1..40)
    n("inputX","左右外边距（-1 自动）",-1,-1..36); n("inputY","底部距离（-1 自动）",-1,-1..40)
    n("inset","文字留白",20,8..32); n("lines","最大行数",6,1..12); n("expanded","展开高度 %",28,20..90)
    n("tool","工具尺寸 %",100,80..120); n("toolGap","工具间距",8,0..16)
    group = "opacity"
    flag("glass","凝光"); flag("clear","输入透视",false); flag("deep","增强透视",false)
    n("soft","底板柔化 %",100,0..150); n("rim","边缘高光 %",100,0..120); flag("spring","拖动回弹")
    n("topSee","顶栏透视 %",49,0..100); n("inputSee","输入透视 %",35,0..100); n("modelSee","模型浮层透视 %",35,0..100); n("thinkSee","思考浮层透视 %",35,0..100)
    n("userAlpha","用户气泡不透明度 %",100,0..100); n("aiAlpha","AI气泡不透明度 %",100,0..100); n("thought","思考不透明度 %",100,0..100); n("search","搜索不透明度 %",100,0..100)
    group = "layout"
    n("maxWidth","聊天最大宽度（0 自动）",0,0..1400); n("gap","消息间距",16,0..40); n("edge","页面边距",16,0..40)
    n("headerGap","头像栏与正文",6,0..24); n("actionsGap","正文与操作栏",2,0..24); n("actionGap","操作图标间距",0,0..16)
    n("safeTop","顶部留白",12,0..40); n("safeBottom","底部留白",24,0..56)
    n("drawerWidth","抽屉宽度 %",80,65..95); n("drawerCorner","卡片圆角",22,0..36); n("drawerGap","卡片间距",8,0..24)
    n("drawerTitle","会话标题 sp",16,12..22); n("drawerNote","简介 sp",13,10..18); n("drawerX","卡片横向留白",17,8..28); n("drawerY","卡片纵向留白",11,4..24); flag("drawerSummary","显示简介")
    group = "motion"
    pick("animation","页面过渡","fade|slide|zoom|none"); n("speed","页面速度 %",100,50..200)
    flag("fade","流式新增文字渐显"); n("duration","渐显时长 ms",144,40..600); n("visible","初始可见 %",40,0..100)
    flag("modelTick","模型选择触感"); flag("thinkTick","思考档位触感"); flag("inputTick","输入操作触感")
}
val schema = fields.associateBy { it.key }
val defaults = fields.associate { it.key to it.initial }

data class Look(val values: Fields = emptyMap(), val dark: Boolean = false) {
    val side get() = if (dark) "dark." else "light."
    operator fun get(k: String) = values[k] ?: defaults.getValue(k)
    fun n(k: String) = get(k).toInt()
    fun on(k: String) = get(k) == "1"
    fun fraction(k: String) = n(k) / 100f
    val palette get() = ThemePalette.fromId(get(side+"palette"))
    val dynamic get() = on(side+"dynamic")
}

/** Read legacy preferences as the bottom layer until a field is deliberately replaced. */
internal fun UiPreferences.withStudio(state: Studio): UiPreferences {
    val legacy = buildMap<String,String> {
        fun flag(k:String,v:Boolean) { put(k,if(v) "1" else "0") }
        fun percent(k:String,v:Float) { put(k,(v.coerceIn(0f,1f)*100+.5f).toInt().toString()) }
        put("mode",colorMode.id)
        with(messageDisplay) {
            if (!showTimestamp) put("date","隐藏")
            for (k in listOf("copy","retry","speech","translate")) flag(k,showActions)
            for (k in listOf("prompt","output","cache","hit")) flag(k,showTokenUsage)
            flag("rate",showSpeed); flag("latency",showLatency)
        }
        with(chatAppearance) {
            sides.forEach { s ->
                flag(s+"dynamic",dynamicColor); put(s+"palette",palette.id)
                put(s+"bg",if (hasBackgroundImage) "图片" else "跟随主题"); put(s+"wall",backgroundPath.orEmpty())
            }
            put("animation",animation.id); flag("glass",condensedGlass)
            flag("userBubble",userBubble == BubbleStyle.BUBBLE); flag("aiBubble",assistantBubble == BubbleStyle.BUBBLE)
            flag("userVisible",showUserAvatar); flag("aiVisible",showAssistantAvatar)
            if (avatarMode == AvatarMode.CUSTOM) { put("userImage", userAvatarPath.orEmpty()); put("aiImage",assistantAvatarPath.orEmpty()) }
            percent("userBlur",avatarBlur); percent("aiBlur",avatarBlur)
            flag("topClear",transparentTopBar); flag("clear",transparentInputBar); flag("deep",inputBarDeepSeeThrough); flag("floating",inputBarFloating)
            percent("inputSee",inputBarSeeThrough); percent("modelSee",modelPanelSeeThrough); percent("thinkSee",thinkingPanelSeeThrough)
            percent("dim",backgroundDim); percent("blur",backgroundBlur); put("effect",backgroundEffect.id)
            percent("thought",thinkingOpacity); percent("search",searchOpacity); percent("userAlpha",bodyOpacity); percent("aiAlpha",bodyOpacity)
        }
    }
    return copy(studio=state,look=Look((legacy.filter { defaults[it.key]!=it.value }) + state.global),
        colorMode=ColorMode.fromId(state.global["mode"] ?: colorMode.id))
}

fun UiPreferences.resolve(id: Long?, dark: Boolean, preview: Fields = emptyMap()): UiPreferences {
    val l = Look(look.values + (id?.let { studio.sessions[it] }.orEmpty()) + preview,dark)
    fun bubble(key:String) = if(l.on(key)) BubbleStyle.BUBBLE else BubbleStyle.PLAIN
    val user = l["userImage"].ifBlank { null }
    val ai = l["aiImage"].ifBlank { null }
    val wall = l[l.side+"wall"].ifBlank { null }
    return copy(look=l,palette=l.palette,dynamicColor=l.dynamic,
        messageDisplay=messageDisplay.copy(showTimestamp=l["date"]!="隐藏",showActions=true,
            showTokenUsage=listOf("prompt","output","cache","hit").any(l::on),showSpeed=l.on("rate"),showLatency=l.on("latency")),
        chatAppearance=chatAppearance.copy(
            animation=ChatAnimation.fromId(l["animation"]),condensedGlass=l.on("glass"),
            userBubble=bubble("userBubble"),assistantBubble=bubble("aiBubble"),
            showUserAvatar=l.on("userVisible"),showAssistantAvatar=l.on("aiVisible"),
            userAvatarPath=user,assistantAvatarPath=ai,avatarMode=if(user!=null || ai!=null) AvatarMode.CUSTOM else AvatarMode.BUILTIN,
            backgroundPath=wall,backgroundMode=if(l[l.side+"bg"]=="图片") ChatBackgroundMode.IMAGE else ChatBackgroundMode.NONE,
            backgroundDim=l.fraction("dim"),backgroundBlur=l.fraction("blur"),backgroundEffect=ChatBackgroundEffect.fromId(l["effect"]),
            transparentTopBar=l.on("topClear"),transparentInputBar=l.on("clear"),inputBarDeepSeeThrough=l.on("deep"),inputBarFloating=l.on("floating"),
            inputBarSeeThrough=l.fraction("inputSee"),modelPanelSeeThrough=l.fraction("modelSee"),thinkingPanelSeeThrough=l.fraction("thinkSee"),
            searchOpacity=l.fraction("search"),thinkingOpacity=l.fraction("thought"),bodyOpacity=l.fraction("aiAlpha")))
}

val readingStyles = mapOf("默认均衡" to listOf(16,163,6),"紧凑阅读" to listOf(15,140,4),"舒适阅读" to listOf(17,170,10),
    "大字阅读" to listOf(21,165,10),"长文阅读" to listOf(18,185,16),"编程阅读" to listOf(15,150,6)).mapValues { (name,v) ->
    mapOf("userSize" to v[0].toString(),"aiSize" to v[0].toString(),"leading" to v[1].toString(),"para" to v[2].toString(),
        "aifont" to if(name=="编程阅读") "等宽" else "跟随", "codeSize" to if(name=="编程阅读") "14" else "13")
}
val densities = mapOf("紧凑" to listOf(10,10,4,7),"标准" to listOf(16,16,8,11),"舒展" to listOf(24,20,14,17)).mapValues { (_,v) ->
    listOf("gap","edge","drawerGap","drawerY").zip(v.map { it.toString() }).toMap()
}
val builtInPlans: Map<String,Fields> by lazy {
    fun preset(palette:String, vararg changes:Pair<String,String>) = defaults + mapOf("light.dynamic" to "0","dark.dynamic" to "0",
        "light.palette" to palette,"dark.palette" to palette) + changes.toMap()
    mapOf("原生默认" to defaults, "极夜" to preset("graphite","mode" to "dark","dark.page" to "#FF000000","dark.card" to "#FF151515","dark.text" to "#FFE8E8E8","dark.selected" to "#FF393939"),
        "雪境" to preset("ice","mode" to "light","light.page" to "#FFF3F8FC","light.card" to "#FFFFFFFF","light.userPlate" to "#FFD9EEF9") + densities.getValue("舒展"),
        "深海" to preset("sea","mode" to "dark","dark.page" to "#FF071728","dark.card" to "#FF10263A","dark.aiPlate" to "#FF132C42","clear" to "1"),
        "森林" to preset("forest","light.page" to "#FFEFF5EE","dark.page" to "#FF0B1812","dark.card" to "#FF15291F","light.userPlate" to "#FFD5EAD9"),
        "暮色" to preset("dusk","dark.bg" to "线性渐变","dark.start" to "#FF292337","dark.end" to "#FF141520","light.bg" to "线性渐变","light.start" to "#FFF5EFFF","light.end" to "#FFEBEFF9"),
        "奶咖" to preset("latte","light.page" to "#FFF8F2E9","light.card" to "#FFFFFCF7","light.userPlate" to "#FFF1DECB","dark.page" to "#FF211B18","dark.card" to "#FF302722") + readingStyles.getValue("舒适阅读"),
        "樱雾" to preset("sakura","light.page" to "#FFFCF2F5","dark.page" to "#FF231920","dark.card" to "#FF32242D","light.userPlate" to "#FFF6DCE6"),
        "极简" to preset("graphite","aiBubble" to "0","userBubble" to "0","date" to "隐藏","cache" to "0","hit" to "0","userVisible" to "0","aiVisible" to "0","rim" to "45"),
        "专注阅读" to preset("fog","aiBubble" to "0","aiVisible" to "0","userVisible" to "0","edge" to "22","maxWidth" to "680","light.page" to "#FFF6F8FA","dark.page" to "#FF151A20") + readingStyles.getValue("长文阅读"),
        "开发者" to preset("ink","dark.codeBg" to "#FF151A29","dark.codeInk" to "#FFD2DEFF","light.codeBg" to "#FFE9EEFA","light.codeInk" to "#FF253659","light.inline" to "#FF3F4687","dark.inline" to "#FFC6D2FF") + readingStyles.getValue("编程阅读"),
        "紧凑" to preset("moon","userX" to "12","aiX" to "12","userY" to "8","aiY" to "8","headerGap" to "4") + densities.getValue("紧凑") + readingStyles.getValue("紧凑阅读"))
}
