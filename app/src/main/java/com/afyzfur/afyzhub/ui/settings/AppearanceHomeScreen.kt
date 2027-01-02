package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.theme.*
import com.afyzhub.chat.R

val LocalOpenLook = staticCompositionLocalOf<((Long)->Unit)?> { null }

enum class AppearanceSection(val id:String,val title:String,val icon:ImageVector,val titleRes:Int=R.string.ui_cd4994e50397) {
    COLORS("colors","主题配色",Icons.Default.Palette,R.string.appearance_colors),
    INKS("inks","界面颜色",Icons.Default.ColorLens), TYPE("type","字体与排版",Icons.Default.TextFields),
    MESSAGES("messages","消息与气泡",Icons.Default.ChatBubbleOutline,R.string.appearance_messages),
    INFO("info","消息信息",Icons.Default.Info), AVATARS("avatars","头像与模型标识",Icons.Default.AccountCircle,R.string.appearance_avatars),
    BACKGROUND("background","聊天背景",Icons.Default.Image,R.string.appearance_background),
    INPUT("input","顶栏与输入栏",Icons.Default.Tune,R.string.appearance_input),
    OPACITY("opacity","凝光与透视",Icons.Default.Opacity,R.string.opacity_category),
    LAYOUT("layout","布局与间距",Icons.Default.SpaceDashboard), MOTION("motion","动画与反馈",Icons.Default.Animation),
    PLANS("plans","我的主题方案",Icons.Default.CollectionsBookmark), SESSIONS("sessions","独立会话外观",Icons.Default.Forum),
    TRANSFER("transfer","导入与导出",Icons.Default.SwapVert), RESET("reset","恢复默认设置",Icons.Default.RestartAlt);
    companion object { fun fromId(id:String?) = entries.firstOrNull { it.id==id } ?: COLORS }
}

@Composable
fun AppearanceHomeScreen(onNavigateBack:()->Unit,onOpenSection:(AppearanceSection)->Unit,prefs:UiPreferences=UiPreferences(),session:Long?=null,name:String?=null) {
    val dark=LocalLook.current.dark
    val resolved=remember(prefs,session,dark) { prefs.resolve(session,dark) }
    val l = resolved.look
    val state = prefs.studio
    val groups = listOf("主题与色彩" to 0..2,"聊天外观" to 3..6,"界面与效果" to 7..10,"方案与管理" to 11..14)
    val font = state.fonts[l["font"]] ?: l["font"].substringAfterLast('/')
    val summaries = listOf(if(l.dynamic && android.os.Build.VERSION.SDK_INT>=31) "系统动态取色" else l.palette.label,
        "${fields.count { it.kind=="color" && l[it.key].isNotEmpty() }} 处自定义颜色", "$font · AI ${l.n("aiSize")}sp",
        "我 · ${resolved.chatAppearance.userBubble.label}　AI · ${resolved.chatAppearance.assistantBubble.label}",
        "时间 · ${l["date"]}　统计与快捷操作", "我 ${l.n("userAvatar")}dp · AI ${l.n("aiAvatar")}dp",l[l.side+"bg"],
        if(l.on("floating")) "双气泡 · 悬浮输入" else "双气泡 · 通栏输入", "${if(l.on("glass")) "凝光" else "普通"} · 输入透视 ${l.n("inputSee")}%",
        "消息间距 ${l.n("gap")}dp · 页边距 ${l.n("edge")}dp", "页面速度 ${l.n("speed")}% · 触感反馈",
        "内置 12 · 个人 ${state.plans.size}", "${state.sessions.size} 条已定制", "本地 .afyztheme 主题包",if(session==null) "仅重置全局外观" else "仅此会话恢复跟随全局")
    StudioCanvas(resolved) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            StudioHeader(if(session==null) "个性化" else "此会话 · ${name.orEmpty()}",onNavigateBack)
            Column(Modifier.weight(1f).navigationBarsPadding().clipToBounds().verticalScroll(rememberScrollState())) {
                StudioPreview(resolved)
                val accent=studioAccent()
                val colors=MaterialTheme.colorScheme
                val overrides=state.overrides(session)
                for ((title,range) in groups) {
                    StudioHeading(title,Modifier.padding(start=16.dp,top=9.dp,bottom=6.dp))
                    StudioGroup(Modifier.padding(horizontal=16.dp).testTag("studio-group-${range.first}")) {
                        for (i in range) {
                            val item=AppearanceSection.entries[i]
                            if(session!=null && item==AppearanceSection.SESSIONS) continue
                            val count=overrides.keys.count { schema[it]?.group==item.id && (session!=null || l[it]!=defaults[it]) }
                            Row(Modifier.fillMaxWidth().testTag("studio-${item.id}").settingsRowClickable { onOpenSection(item) }
                                .padding(horizontal=15.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
                                Icon(item.icon,null,Modifier.size(22.dp),tint=LocalLook.current.ink("icon",accent))
                                Column(Modifier.weight(1f).padding(horizontal=13.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                                    Text(if(session!=null && item==AppearanceSection.RESET) "恢复跟随全局" else item.title,
                                        style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.Medium)
                                    Text(summaries[i],style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                                }
                                if(count>0) Text(if(session==null) "已调整" else "独立 $count",color=accent,
                                    style=MaterialTheme.typography.labelSmall,modifier=Modifier.widthIn(max=70.dp))
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
