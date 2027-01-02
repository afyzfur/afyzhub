package com.afyzfur.afyzhub.ui.settings

import android.os.Build
import kotlinx.coroutines.flow.first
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
    val shape=RoundedCornerShape(11.dp)
    val titles=items.map(label)
    val choiceMode=selected.isNotEmpty()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer=androidx.compose.ui.text.rememberTextMeasurer()
        val style=MaterialTheme.typography.labelLarge.copy(fontWeight=FontWeight.SemiBold)
        val density=LocalDensity.current
        val rows=remember(titles,style,measurer,density,maxWidth) {
            val available=with(density) { maxWidth.roundToPx() }
            val gap=with(density) { 5.dp.roundToPx() }
            val widths=titles.map { title ->
                val text=measurer.measure(title,style=style,maxLines=1,softWrap=false).size.width
                with(density) { maxOf(48.dp.roundToPx(),text+18.dp.roundToPx()) }
            }
            // Balance rows using actual label widths, including the selected weight.
            val groups=mutableListOf<MutableList<Int>>()
            var used=0
            for ((index,w) in widths.withIndex()) {
                if(groups.isEmpty() || used+w>available) { groups.add(mutableListOf());used=0 }
                groups.last().add(index)
                used+=w+gap
            }
            for(i in groups.lastIndex downTo 1) {
                val a=groups[i-1];val b=groups[i]
                while(a.size>b.size+1 && widths[a.last()]+b.sumOf { widths[it]+gap }<=available) b.add(0,a.removeAt(a.lastIndex))
            }
            groups.map { row ->
                val free=(available-gap*(row.size-1)-row.sumOf { widths[it] }).coerceAtLeast(0)
                val even=row.maxOf { widths[it] }*row.size+gap*(row.size-1)<=available
                row.map { it to if(even) 1f else widths[it]+free.toFloat()/row.size }
            }
        }
        Column {
        for(line in rows) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            for((index,weight) in line) key(items[index]) {
                val item=items[index]
                val chosen=item==selected
                val source=remember { MutableInteractionSource() }
                val held by source.collectIsPressedAsState()
                val base=if(glass) colors.onSurface.copy(alpha=.038f) else colors.surfaceContainerHigh
                val active=if(glass) accent.copy(alpha=.15f) else colors.secondaryContainer
                val fill by animateColorAsState(when { held -> accent.copy(alpha=.22f); chosen -> active; else -> base },
                    tween(ms),label="option-fill")
                val selectedInk=if(!glass) colors.onSecondaryContainer else if(contrast(accent,active.compositeOver(colors.surfaceContainerLowest))>=4.5f) accent else colors.onSurface
                val ink by animateColorAsState(if(chosen) selectedInk else colors.onSurfaceVariant,tween(ms),label="option-ink")
                val pressure=animateFloatAsState(if(held) 1f else 0f,tween(motionMillis(105)),label="option-contact")
                val action=if(choiceMode) Modifier.selectable(chosen,interactionSource=source,indication=null,
                    role=Role.RadioButton,onClick={choose(item)}) else Modifier.clickable(interactionSource=source,
                    indication=null,role=Role.Button,onClick={choose(item)})
                Box(Modifier.weight(weight).heightIn(min=48.dp).then(action).padding(vertical=6.dp)
                    .graphicsLayer { scaleX=1f-pressure.value*.025f;scaleY=1f-pressure.value*.045f }
                    .clip(shape).background(fill)
                    .then(if(glass && chosen) Modifier.background(Brush.linearGradient(listOf(Color.White.copy(alpha=.095f),Color.Transparent))) else Modifier)
                    .padding(horizontal=7.dp,vertical=6.dp),contentAlignment=Alignment.Center) {
                    Text(titles[index],style=MaterialTheme.typography.labelLarge,color=ink,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center,fontWeight=if(chosen) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        }
    }
}

@Composable
internal fun StudioPalette(value:String,night:Boolean=LocalLook.current.dark,choose:(String)->Unit) {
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
                val material=if(night) p.dark() else p.light()
                Box(Modifier.size(34.dp).clip(CircleShape).background(material.primaryContainer),contentAlignment=Alignment.Center) {
                    Box(Modifier.size(26.dp).background(material.primary,CircleShape),contentAlignment=Alignment.Center) {
                        if(chosen) Icon(Icons.Default.Check,null,Modifier.size(17.dp),tint=material.onPrimary)
                    }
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
    val dark=MaterialTheme.colorScheme.surfaceContainer.luminance()<.45f
    val inactive=MaterialTheme.colorScheme.onSurface.copy(alpha=if(dark) .16f else .115f)
    val motion=motionMillis(115)
    val position by rememberUpdatedState(value)
    var pull by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dragged,glass,motion,range) {
        if(!glass || motion==0) { pull=0f;return@LaunchedEffect }
        var last=position
        if(dragged) {
            while(true) {
                snapshotFlow { position }.first { it!=last }
                do {
                    withFrameNanos {
                        val delta=(position-last)/(range.endInclusive-range.start)
                        last=position
                        pull=if(delta!=0f) (delta*28f).coerceIn(-1f,1f) else pull*.68f
                    }
                } while(kotlin.math.abs(pull)>.01f)
                pull=0f
            }
        } else if(pull!=0f) androidx.compose.animation.core.animate(pull,0f,animationSpec=tween(motion)) { x,_ -> pull=x }
    }
    Slider(value=value,onValueChange=change,valueRange=range,interactionSource=source,onValueChangeFinished=finish,
        modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),thumb={
            Canvas(Modifier.size(34.dp).testTag("studio-thumb")) {
                if(!glass) {
                    drawCircle(accent,(9f+amount).dp.toPx())
                    return@Canvas
                }
                val direction=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) -pull else pull
                val radius=(11.8f+amount*1.65f).dp.toPx()
                val extra=1.3.dp.toPx()*kotlin.math.abs(direction)
                val pos=center+Offset(direction*.9.dp.toPx(),0f)
                val origin=pos-Offset(radius+extra,radius)
                val extent=androidx.compose.ui.geometry.Size(2*(radius+extra),2*radius)
                val bead=lerp(accent,Color.White,if(dark) .22f else .34f)
                drawOval(Color.Black.copy(alpha=if(dark) .23f else .12f),origin+Offset(0f,1.dp.toPx()),extent)
                drawOval(Brush.linearGradient(listOf(lerp(bead,Color.White,.48f),bead,accent),origin,origin+Offset(extent.width,extent.height)),origin,extent)
                drawOval(Brush.verticalGradient(listOf(Color.White.copy(alpha=.62f),accent.copy(alpha=.26f)),origin.y,origin.y+extent.height),origin,extent,style=androidx.compose.ui.graphics.drawscope.Stroke(.7.dp.toPx()))
            }
        },track={ state ->
            Canvas(Modifier.fillMaxWidth().height(if(glass) 11.dp else 5.dp)) {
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
