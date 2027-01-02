package com.afyzfur.afyzhub.ui.settings

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Restore
import com.afyzfur.afyzhub.data.settings.Field
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.UiPreferences
import com.afyzfur.afyzhub.ui.components.ChatBackgroundLayer
import com.afyzfur.afyzhub.ui.motionMillis
import com.afyzfur.afyzhub.ui.theme.*
import com.afyzhub.chat.R

private val LocalFrost = compositionLocalOf { false }

@Composable
internal fun studioAccent(): Color = MaterialTheme.colorScheme.primary

/** A single stationary background pass, not one blur per row. The preview owns its
 * own sampling state; neither the scrolling controls nor dialogs enter this pass. */
@Composable
internal fun StudioCanvas(prefs: UiPreferences, content: @Composable () -> Unit) {
    val glass = prefs.chatAppearance.condensedGlass
    val page = MaterialTheme.colorScheme.surfaceContainer
    CompositionLocalProvider(LocalFrost provides glass, LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(Modifier.fillMaxSize().background(page)) {
            if (glass) {
                val accent = studioAccent()
                val appearance = prefs.chatAppearance
                val mode = prefs.look[prefs.look.side+"bg"]
                val gpu = Build.VERSION.SDK_INT >= 31
                if (appearance.hasBackgroundImage || mode !in listOf("跟随主题", "图片")) {
                    Box(Modifier.matchParentSize().graphicsLayer { alpha = if (gpu) .18f else .07f }
                        .then(if (gpu) Modifier.blur(28.dp) else Modifier)) {
                        CompositionLocalProvider(LocalLook provides prefs.look) {
                            ChatBackgroundLayer(appearance, Modifier.fillMaxSize())
                        }
                    }
                }
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                    accent.copy(alpha=.095f), accent.copy(alpha=0f)),endY=with(LocalDensity.current) { 310.dp.toPx() })))
            }
            content()
        }
    }
}

@Composable
internal fun Modifier.studioEdge(enabled: Boolean = LocalFrost.current): Modifier {
    if (!enabled) return this
    val dark = MaterialTheme.colorScheme.surfaceContainer.luminance() < .45f
    val edge = if (dark) Color.White else MaterialTheme.colorScheme.primary
    return border(.65.dp, Brush.linearGradient(listOf(edge.copy(alpha=if(dark) .17f else .12f),
        edge.copy(alpha=.025f),edge.copy(alpha=.075f))),AppShapeTokens.SettingsGroup)
}

@Composable
internal fun StudioGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors=MaterialTheme.colorScheme
    val glass=LocalFrost.current
    val card=colors.surfaceContainerLowest
    val fill=if(glass) card.copy(alpha=card.alpha*.76f) else card.copy(alpha=1f)
    Column(modifier.fillMaxWidth().clip(AppShapeTokens.SettingsGroup).background(fill).studioEdge(),content=content)
}

@Composable
internal fun studioDialogColor(): Color {
    val colors=MaterialTheme.colorScheme
    return if (LocalFrost.current) lerp(colors.surfaceContainerLowest,studioAccent(),.046f).copy(alpha=.98f)
        else colors.surfaceContainerHigh
}

@Composable
internal fun StudioHeader(title:String,back:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).settingsRowClickable(back),contentAlignment=Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft,stringResource(R.string.ui_11d024154013),Modifier.size(27.dp))
        }
        Text(title,Modifier.weight(1f).padding(start=4.dp,end=12.dp).horizontalScroll(rememberScrollState()),
            style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,maxLines=1,softWrap=false)
    }
}

@Composable
internal fun StudioHeading(title:String,modifier:Modifier=Modifier) {
    Text(title,modifier.padding(start=5.dp,top=6.dp,bottom=1.dp),color=studioAccent(),
        style=MaterialTheme.typography.labelLarge,fontWeight=FontWeight.Medium)
}

@Composable
internal fun Options(items:List<String>,selected:String="",label:(String)->String={it},choose:(String)->Unit) {
    val colors=MaterialTheme.colorScheme
    val accent=studioAccent()
    val ms=motionMillis(145)
    val glass=LocalFrost.current
    val shape=RoundedCornerShape(13.dp)
    val titles=items.map(label)
    val choiceMode=selected.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer=androidx.compose.ui.text.rememberTextMeasurer()
        val style=MaterialTheme.typography.labelLarge.copy(fontWeight=FontWeight.SemiBold)
        val density=LocalDensity.current
        val fit=items.size<=4 && remember(titles,style,measurer,density,maxWidth) {
            val widest=titles.maxOfOrNull { measurer.measure(it,style=style,maxLines=1,softWrap=false).size.width } ?: 0
            with(density) { maxWidth >= (maxOf(widest.toDp()+20.dp,52.dp)+3.dp)*items.size }
        }
        Row(Modifier.fillMaxWidth().then(if(fit) Modifier else Modifier.horizontalScroll(rememberScrollState())),
            horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            items.forEachIndexed { index,item ->
                val chosen=item==selected
                val source=remember { MutableInteractionSource() }
                val held by source.collectIsPressedAsState()
                val base=if(glass) colors.onSurface.copy(alpha=.05f) else colors.surfaceContainerHigh
                val active=if(glass) accent.copy(alpha=.18f) else colors.secondaryContainer
                val fill by animateColorAsState(when { held -> accent.copy(alpha=.24f); chosen -> active; else -> base },
                    tween(ms),label="option-fill")
                val ink by animateColorAsState(if(chosen) (if(glass) accent else colors.onSecondaryContainer) else colors.onSurfaceVariant,
                    tween(ms),label="option-ink")
                val action=if(choiceMode) Modifier.selectable(chosen,interactionSource=source,indication=null,
                    role=Role.RadioButton,onClick={choose(item)}) else Modifier.clickable(interactionSource=source,
                    indication=null,role=Role.Button,onClick={choose(item)})
                Box((if(fit) Modifier.weight(1f) else Modifier.widthIn(min=52.dp)).heightIn(min=48.dp)
                    .then(action)
                    .padding(vertical=5.dp).clip(shape).background(fill).padding(horizontal=9.dp,vertical=7.dp),
                    contentAlignment=Alignment.Center) {
                    Text(titles[index],style=MaterialTheme.typography.labelLarge,color=ink,maxLines=1,
                        softWrap=false,fontWeight=if(chosen) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
internal fun StudioPalette(value:String,choose:(String)->Unit) {
    val colors=MaterialTheme.colorScheme
    val accent=studioAccent()
    val columns=if(LocalDensity.current.fontScale>1.3f) 2 else 3
    val swatches=remember(columns) { ThemePalette.entries.chunked(columns) }
    for(row in swatches) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
        for(p in row) {
            val chosen=p.id==value
            val source=remember { MutableInteractionSource() }
            val pressed by source.collectIsPressedAsState()
            val fill by animateColorAsState(accent.copy(alpha=when { pressed -> .21f; chosen -> .14f; else -> 0f }),
                tween(motionMillis(145)),label="palette-fill")
            Column(Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(fill)
                .testTag("palette-${p.id}").selectable(chosen,interactionSource=source,indication=null,role=Role.RadioButton,onClick={choose(p.id)})
                .padding(vertical=7.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.size(30.dp).background(p.swatch,CircleShape),contentAlignment=Alignment.Center) {
                    if(chosen) Icon(Icons.Default.Check,null,Modifier.size(18.dp),tint=if(p.swatch.luminance()>.18f) Color.Black else Color.White)
                }
                Text(p.label,Modifier.padding(top=3.dp),style=MaterialTheme.typography.labelLarge,
                    color=if(chosen) accent else colors.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StudioTrack(value:Float,change:(Float)->Unit,range:ClosedFloatingPointRange<Float>,
    source:MutableInteractionSource=remember { MutableInteractionSource() },finish:(()->Unit)?=null) {
    val accent=studioAccent()
    val glass=LocalFrost.current
    val pressed by source.collectIsPressedAsState()
    val dragged by source.collectIsDraggedAsState()
    val amount by animateFloatAsState(if(pressed || dragged) 1f else 0f,tween(motionMillis(115)),label="thumb-pressure")
    val inactive=MaterialTheme.colorScheme.onSurface.copy(alpha=.14f)
    val motion=motionMillis(105)
    var last by remember { mutableFloatStateOf(value) }
    var pull by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(value,dragged) {
        pull=if(dragged) ((value-last)*14f/(range.endInclusive-range.start)).coerceIn(-1f,1f) else 0f
        last=value
        if(pull!=0f) { kotlinx.coroutines.delay(65);pull=0f }
    }
    val stretch by animateFloatAsState(pull,tween(if(pull==0f) motion else motion/3),label="thumb-stretch")
    Slider(value=value,onValueChange=change,valueRange=range,interactionSource=source,onValueChangeFinished=finish,
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),thumb={
            Canvas(Modifier.size(34.dp).testTag("studio-thumb")) {
                if(!glass) {
                    drawCircle(accent,(9f+amount).dp.toPx())
                    return@Canvas
                }
                val direction=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) -stretch else stretch
                val radius=(12.5f+amount*1.4f).dp.toPx()
                val extra=1.3.dp.toPx()*kotlin.math.abs(direction)
                val pos=center+Offset(direction*.9.dp.toPx(),0f)
                val origin=pos-Offset(radius+extra,radius)
                val extent=androidx.compose.ui.geometry.Size(2*(radius+extra),2*radius)
                val bead=lerp(accent,Color.White,.72f)
                drawOval(Color.Black.copy(alpha=.15f),origin+Offset(0f,1.3.dp.toPx()),extent)
                drawOval(Brush.verticalGradient(listOf(lerp(bead,Color.White,.55f),lerp(accent,bead,.77f)),origin.y,origin.y+extent.height),origin,extent)
                drawOval(accent.copy(alpha=.45f),origin,extent,style=androidx.compose.ui.graphics.drawscope.Stroke(.8.dp.toPx()))
            }
        },track={ state ->
            Canvas(Modifier.fillMaxWidth().height(if(glass) 14.dp else 5.dp)) {
                val progress=((state.value-range.start)/(range.endInclusive-range.start)).coerceIn(0f,1f)
                val rtl=layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl
                val start=Offset(if(rtl) size.width else 0f,center.y)
                val end=Offset(size.width-start.x,center.y)
                val at=Offset(size.width*(if(rtl) 1f-progress else progress),center.y)
                val thickness=size.height+if(glass) amount*1.5.dp.toPx() else 0f
                drawLine(inactive,start,end,thickness,StrokeCap.Round)
                if(glass && size.width>0f) {
                    drawLine(Brush.linearGradient(listOf(accent.copy(alpha=.55f),accent.copy(alpha=.94f)),start,end),start,at,thickness,StrokeCap.Round)
                } else drawLine(accent,start,at,thickness,StrokeCap.Round)
            }
        })
}

@Composable
internal fun StudioSwitch(checked:Boolean) {
    val colors=MaterialTheme.colorScheme
    val accent=studioAccent()
    val glass=LocalFrost.current
    val fraction by animateFloatAsState(if(checked) 1f else 0f,tween(motionMillis(155)),label="switch-position")
    val off=lerp(colors.surfaceContainerLowest,colors.onSurface,.19f)
    val onInk=if(accent.luminance()>.18f) Color.Black else Color.White
    Canvas(Modifier.size(42.dp,25.dp)) {
        val x=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) 1f-fraction else fraction
        val at=Offset(center.y+x*(size.width-size.height),center.y)
        drawRoundRect(lerp(off,accent,fraction),cornerRadius=androidx.compose.ui.geometry.CornerRadius(center.y))
        if(glass) drawCircle(Color.Black.copy(alpha=.1f),9.5.dp.toPx(),at+Offset(0f,1.dp.toPx()))
        drawCircle(lerp(colors.onSurfaceVariant,onInk,fraction),(7.5f+fraction*1.5f).dp.toPx(),at)
    }
}

@Composable
internal fun StudioFieldHeader(field:Field,value:String,own:Boolean,local:Boolean,narrow:Boolean,
    reset:()->Unit,chooseColor:()->Unit,toggle:(Boolean)->Unit) {
    val colors=MaterialTheme.colorScheme
    val accent=studioAccent()
    val flag=field.kind=="flag"
    val color=field.kind=="color"
    val unit=field.title.substringAfterLast(' ',"").takeIf { it in listOf("%","sp","dp","ms") }
    val title=if(unit!=null) field.title.substringBeforeLast(' ') else field.title
    val customized=if(local) own else value!=field.initial
    val minWidth=if(narrow && field.range!=null && LocalDensity.current.fontScale>1.3f) 60 else 74
    val split=(color && (narrow || local || title.length>5)) || (field.range!=null && narrow && title.length>5)
    val interaction=remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val level by animateFloatAsState(if(pressed) .055f else 0f,tween(motionMillis(110)),label="toggle-press")
    val action=if(flag) Modifier.toggleable(value=="1",interactionSource=interaction,indication=null,
        role=Role.Switch,onValueChange=toggle).testTag("studio-switch-${field.key}").background(accent.copy(alpha=level)) else Modifier
    val label: @Composable ()->Unit = {
        Column {
            Text(title,style=MaterialTheme.typography.titleSmall)
            if(local && own) Text("独立",color=accent,style=MaterialTheme.typography.labelSmall)
        }
    }
    if(split) Box(Modifier.padding(start=16.dp,top=9.dp)) { label() }
    Row(Modifier.fillMaxWidth().then(action).heightIn(min=if(flag) 54.dp else 48.dp)
        .padding(start=16.dp,end=if(flag) 16.dp else 8.dp),verticalAlignment=Alignment.CenterVertically) {
        if(!split) Box(Modifier.weight(1f).padding(vertical=4.dp)) { label() }
        if(field.range!=null) {
            if(split) Spacer(Modifier.weight(1f))
            Row(Modifier.width((minWidth*LocalDensity.current.fontScale.coerceIn(1f,1.8f)).dp),
                horizontalArrangement=Arrangement.End,verticalAlignment=Alignment.CenterVertically) {
                Text(value,color=accent,style=MaterialTheme.typography.titleSmall.copy(fontFeatureSettings="tnum"),maxLines=1)
                if(unit!=null) Text(unit,Modifier.padding(start=3.dp),color=accent,style=MaterialTheme.typography.labelSmall)
            }
        }
        if(color) TextButton(onClick=chooseColor,modifier=if(split) Modifier.weight(1f,fill=false) else Modifier,
            contentPadding=PaddingValues(horizontal=4.dp)) {
            hexColor(value)?.let { Box(Modifier.padding(end=6.dp).size(18.dp).background(it,CircleShape)) }
            Text(value.ifBlank { "跟随主题" },maxLines=1,modifier=Modifier.horizontalScroll(rememberScrollState()),color=accent)
        }
        if(split) Spacer(Modifier.width(4.dp))
        Box(Modifier.size(48.dp),contentAlignment=Alignment.Center) {
            if(customized) IconButton(onClick=reset) {
                Icon(Icons.Default.Restore,if(local) "跟随全局" else "重置",Modifier.size(18.dp),tint=colors.onSurfaceVariant)
            }
        }
        if(flag) StudioSwitch(value=="1")
    }
}
