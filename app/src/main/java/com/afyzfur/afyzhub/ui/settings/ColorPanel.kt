package com.afyzfur.afyzhub.ui.settings

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectDragGestures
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
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val held by press.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if(held) .94f else 1f,androidx.compose.animation.core.tween(com.afyzfur.afyzhub.ui.motionMillis(120)),label="color-press")
    Box(Modifier.size(38.dp).clip(CircleShape).clickable(interactionSource=press,indication=null,onClick=onClick).padding(4.dp).graphicsLayer { scaleX=scale;scaleY=scale }.background(color,CircleShape)
        .border(1.dp,MaterialTheme.colorScheme.outlineVariant,CircleShape))
}

@Composable
internal fun ColorPanel(field:Field,prefs:UiPreferences,preview:(String)->Unit,save:(String,Boolean)->Unit,reset:()->Unit,cancel:()->Unit) {
    val key=field.key.substringAfter('.')
    val look=prefs.look
    val colors=MaterialTheme.colorScheme
    val background=when(key) {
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
    val plate=key in listOf("page","card","userPlate","aiPlate","start","middle","end","mask","inputBg","codeBg","inlineBg","thinkBg","searchBg","send","selection","selected")
    val initial=remember(field) { look.ink(key,when(key) {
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
    val ratio=if(plate) contrast(when(key) {
        "userPlate" -> look.ink("userInk",colors.onPrimaryContainer)
        "aiPlate" -> look.ink("aiInk",colors.onSurface)
        "inputBg" -> look.ink("editInk",colors.onSurface)
        else -> colors.onSurface
    },current.compositeOver(background)) else contrast(current,background)
    AlertDialog(onDismissRequest=cancel,title={ Text(field.title) },text={
        val pressedDuration = com.afyzfur.afyzhub.ui.motionMillis(130)
        var opened by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { opened=true }
        val show by androidx.compose.animation.core.animateFloatAsState(if(opened) 1f else 0f,androidx.compose.animation.core.tween(pressedDuration),label="picker-content")
        Column(com.afyzfur.afyzhub.ui.localBack(onBack=cancel).graphicsLayer { this.alpha=show }.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Swatch(initial) { select(initial) }; Swatch(current) {}
                Text("示例 Aa 123",Modifier.background(if(plate) current else background,RoundedCornerShape(10.dp)).padding(8.dp),color=if(plate) colors.onSurface else current)
            }
            Text(if(ratio<4.5f) "对比偏低，建议恢复推荐色" else "对比度 %.1f : 1".format(ratio),style=MaterialTheme.typography.bodySmall)
            Text("图片、渐变与透视请结合实际预览判断",style=MaterialTheme.typography.labelSmall)
            Canvas(Modifier.fillMaxWidth().height(116.dp).clip(RoundedCornerShape(16.dp))
                .pointerInput(field) { detectTapGestures { saturation=(it.x/size.width).coerceIn(0f,1f);brightness=1f-(it.y/size.height).coerceIn(0f,1f);update() } }
                .pointerInput(field) { detectDragGestures { change,_ -> change.consume();saturation=(change.position.x/size.width).coerceIn(0f,1f);brightness=1f-(change.position.y/size.height).coerceIn(0f,1f);update() } }) {
                drawRect(Brush.horizontalGradient(listOf(Color.White,Color.hsv(hue,1f,1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black)))
                val center=androidx.compose.ui.geometry.Offset(saturation*size.width,(1f-brightness)*size.height)
                drawCircle(Color.White,7.dp.toPx(),center); drawCircle(current,5.dp.toPx(),center)
            }
            Text("色相 ${hue.toInt()}°"); Slider(hue,{ hue=it;update() },valueRange=0f..360f)
            Text("不透明度 ${(alpha*100).toInt()}%"); Slider(alpha,{ alpha=it;update() })
            TextField(hex,{ raw ->
                hex=raw.take(9)
                hexColor(hex)?.let { select(it);hex=raw.take(9) }
            },singleLine=true,isError=hexColor(hex)==null,label={Text("#RRGGBB / #AARRGGBB")})
            Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(star,{star=it});Text("收藏此颜色") }
            listOf("收藏" to prefs.studio.stars,"最近" to prefs.studio.recent,"预设" to (listOf("#FFFFFF","#000000")+ThemePalette.entries.map { it.swatch.hex() })).forEach { (name,palette) ->
                if(palette.isNotEmpty()) { Text(name); Row(Modifier.horizontalScroll(rememberScrollState())) { palette.forEach { raw -> hexColor(raw)?.let { Swatch(it) { select(it) } } } } }
            }
        }
    },confirmButton={ TextButton(enabled=hexColor(hex)!=null,onClick={ save(current.hex(),star) }) { Text("保存") } },dismissButton={
        TextButton(onClick=reset) { Text("恢复推荐") }; TextButton(onClick=cancel) { Text("取消") }
    })
}
