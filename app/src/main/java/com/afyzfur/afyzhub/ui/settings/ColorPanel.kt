package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.afyzfur.afyzhub.ui.motionMillis
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.testTag
import com.afyzfur.afyzhub.ui.components.keepEditorVisible
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.data.settings.*
import com.afyzfur.afyzhub.ui.theme.*

internal fun Color.hex() = "#%08X".format(java.util.Locale.ROOT,toArgb())

@Composable
internal fun Swatch(color:Color,onClick:()->Unit) {
    val input=remember { MutableInteractionSource() }
    val held by input.collectIsPressedAsState()
    val scale by animateFloatAsState(if(held) .96f else 1f,tween(motionMillis(if(held) 75 else 135)),label="swatch-press")
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(interactionSource=input,indication=null,onClick=onClick).padding(8.dp).graphicsLayer { scaleX=scale;scaleY=scale }.background(color,CircleShape)
        .border(1.dp,MaterialTheme.colorScheme.outlineVariant,CircleShape))
}

@Composable
internal fun ColorPanel(field:Field,prefs:UiPreferences,preview:(String)->Unit,save:(String,Boolean)->Unit,reset:()->Unit,cancel:()->Unit) {
    val key=field.key.substringAfter('.')
    val look=prefs.look
    val colors=MaterialTheme.colorScheme
    val background=when(key) {
        "translationInk" -> if(look.on("translationBubble")) look.translationBackground(colors) else colors.surfaceContainer
        "userInk" -> if(look.on("userBubble")) look.ink("userPlate",colors.primaryContainer).copy(alpha=look.fraction("userAlpha")) else colors.surfaceContainer
        "aiInk","heading","link","quote" -> if(look.on("aiBubble")) look.ink("aiPlate",colors.surfaceContainerHigh).copy(alpha=look.fraction("aiAlpha")) else colors.surfaceContainer
        "hint","editInk","effort","plus","expand" -> look.ink("inputBg",colors.surfaceContainerHigh)
        "codeInk" -> look.ink("codeBg",colors.surfaceContainerHigh)
        "inline" -> look.ink("inlineBg",colors.surfaceContainerHighest)
        "thinkInk" -> look.ink("thinkBg",colors.surfaceContainerHigh)
        "searchInk" -> look.ink("searchBg",colors.surfaceContainerHigh)
        "arrow" -> look.ink("send",colors.primaryContainer)
        "text","sub","icon" -> colors.surfaceContainerLowest
        else -> colors.surfaceContainer
    }.compositeOver(colors.surfaceContainer)
    val plate=key in listOf("translationPlate","page","card","userPlate","aiPlate","start","middle","end","mask","inputBg","codeBg","inlineBg","thinkBg","searchBg","send","selection","selected")
    val initial=remember(field) { look.ink(key,when(key) {
        "translationPlate" -> colors.secondaryContainer
        "page","start" -> colors.surfaceContainer
        "card" -> colors.surfaceContainerLowest
        "userPlate","end","send","selected" -> colors.primaryContainer
        "userInk","arrow" -> colors.onPrimaryContainer
        "accent","link","cursor","handle" -> colors.primary
        "selection" -> colors.primary.copy(alpha=.24f)
        "hint","sub","icon","stats","action","aiTime","userTime" -> colors.onSurfaceVariant
        else -> if(plate) colors.surfaceContainerHigh else colors.onSurface
    }) }
    val hsv=remember(field) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(),it) } }
    var hue by remember { mutableFloatStateOf(hsv[0]) }
    var saturation by remember { mutableFloatStateOf(hsv[1]) }
    var brightness by remember { mutableFloatStateOf(hsv[2]) }
    var alpha by remember { mutableFloatStateOf(initial.alpha) }
    var hex by remember { mutableStateOf(initial.hex()) }
    var star by remember { mutableStateOf(initial.hex() in prefs.studio.stars) }
    val current=Color.hsv(hue,saturation,brightness,alpha)
    fun update() { hex=Color.hsv(hue,saturation,brightness,alpha).hex(); preview(hex) }
    fun select(color:Color) {
        android.graphics.Color.colorToHSV(color.toArgb(),hsv)
        hue=hsv[0];saturation=hsv[1];brightness=hsv[2];alpha=color.alpha;update()
        star=hex in prefs.studio.stars
    }
    val shell=if(key=="translationPlate") colors.surfaceContainer else background
    val ratio=if(plate) contrast(when(key) {
        "userPlate" -> look.ink("userInk",colors.onPrimaryContainer)
        "aiPlate" -> look.ink("aiInk",colors.onSurface)
        "translationPlate" -> look.ink("translationInk",colors.onSurface)
        "inputBg" -> look.ink("editInk",colors.onSurface)
        else -> colors.onSurface
    },(if(key=="translationPlate") current.copy(alpha=current.alpha*look.fraction("translationAlpha")) else current).compositeOver(shell)) else contrast(current,background)
    AlertDialog(onDismissRequest=cancel,modifier=Modifier.imePadding(),shape=AppShapeTokens.SettingsGroup,
        containerColor=studioDialogColor(),title={ Text(field.title,style=MaterialTheme.typography.titleMedium) },text={
        val pressedDuration = motionMillis(130)
        var opened by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { opened=true }
        val show by androidx.compose.animation.core.animateFloatAsState(if(opened) 1f else 0f,androidx.compose.animation.core.tween(pressedDuration),label="picker-content")
        Column(com.afyzfur.afyzhub.ui.localBack(onBack=cancel).graphicsLayer { this.alpha=show }.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Swatch(initial) { select(initial) }; Swatch(current) {}
                Text("示例 Aa 123",Modifier.weight(1f).background(if(plate) current else background,RoundedCornerShape(10.dp)).padding(8.dp),color=if(plate) colors.onSurface else current,style=MaterialTheme.typography.bodyMedium)
            }
            Text(if(ratio<4.5f) "对比偏低，建议恢复推荐色" else "对比度 %.1f : 1".format(ratio),style=MaterialTheme.typography.bodySmall)
            Text("图片、渐变与透视请结合实际预览判断",style=MaterialTheme.typography.labelSmall)
            val changeColor by rememberUpdatedState { point:androidx.compose.ui.geometry.Offset ->
                saturation=point.x;brightness=1f-point.y;update()
            }
            // The same inset defines both the gradient endpoints and the touch coordinates.
            val inset=11.dp
            Canvas(Modifier.fillMaxWidth().height(116.dp).testTag("studio-hsv").clip(RoundedCornerShape(16.dp))
                .pointerInput(field) {
                    val edge=inset.toPx()
                    awaitEachGesture {
                        val down=awaitFirstDown()
                        var change=down
                        while(change.pressed) {
                            change.consume()
                            val x=(change.position.x-edge)/(size.width-2*edge).coerceAtLeast(1f)
                            val y=(change.position.y-edge)/(size.height-2*edge).coerceAtLeast(1f)
                            changeColor(androidx.compose.ui.geometry.Offset(x.coerceIn(0f,1f),y.coerceIn(0f,1f)))
                            change=awaitPointerEvent().changes.firstOrNull { it.id==down.id } ?: break
                        }
                    }
                }) {
                val edge=inset.toPx()
                val w=(size.width-2*edge).coerceAtLeast(1f)
                val h=size.height-2*edge
                drawRect(Brush.horizontalGradient(listOf(Color.White,Color.hsv(hue,1f,1f)),edge,edge+w))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black),edge,edge+h))
                val center=androidx.compose.ui.geometry.Offset(edge+saturation*w,edge+(1f-brightness)*h)
                drawCircle(Color.Black.copy(alpha=.35f),8.dp.toPx(),center)
                drawCircle(Color.White,7.dp.toPx(),center); drawCircle(current.copy(alpha=1f),5.dp.toPx(),center)
            }
            Text("色相 ${hue.toInt()}°",style=MaterialTheme.typography.labelLarge); StudioTrack(hue,{ hue=it;update() },0f..360f)
            Text("不透明度 ${(alpha*100).toInt()}%",style=MaterialTheme.typography.labelLarge); StudioTrack(alpha,{ alpha=it;update() },0f..1f)
            TextField(hex,{ raw ->
                hex=raw.take(9)
                hexColor(hex)?.let { select(it);hex=raw.take(9) }
            },modifier=Modifier.fillMaxWidth().keepEditorVisible(),singleLine=true,isError=hexColor(hex)==null,
                colors=editorColors(),shape=AppShapeTokens.InputField,label={Text("#RRGGBB / #AARRGGBB")})
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(star,{star=it});Text("收藏此颜色") }
            val presets=remember(prefs.studio.stars,prefs.studio.recent,look.dark) {
                listOf("收藏" to prefs.studio.stars,"最近" to prefs.studio.recent,"预设" to (listOf("#FFFFFF","#000000")+ThemePalette.entries.map { (if(look.dark) it.dark() else it.light()).primary.hex() }))
            }
            presets.forEach { (name,palette) ->
                if(palette.isNotEmpty()) { StudioHeading(name); Row(Modifier.horizontalScroll(rememberScrollState())) { palette.forEach { raw -> hexColor(raw)?.let { Swatch(it) { select(it) } } } } }
            }
        }
    },confirmButton={ FilledTonalButton(enabled=hexColor(hex)!=null,onClick={ save(current.hex(),star) },shape=RoundedCornerShape(13.dp)) { Text("保存") } },dismissButton={
        TextButton(onClick=reset,shape=RoundedCornerShape(12.dp)) { Text("恢复推荐") }; TextButton(onClick=cancel,shape=RoundedCornerShape(12.dp)) { Text("取消") }
    })
}
