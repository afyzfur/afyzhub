package com.afyzfur.afyzhub.ui.theme

import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import com.afyzfur.afyzhub.data.settings.Look
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalLook = compositionLocalOf { Look() }
private val LocalScaleBase = staticCompositionLocalOf<Density?> { null }
private val LocalFonts = staticCompositionLocalOf<Map<String,FontFamily>> { emptyMap() }
private val fontCache by lazy { android.util.LruCache<String,FontFamily>(12) }
fun hexColor(raw: String): Color? {
    val digits = raw.trim().removePrefix("#")
    if (digits.length !in listOf(6,8) || !digits.all { it.digitToIntOrNull(16) != null }) return null
    return Color((if (digits.length == 6) "FF$digits" else digits).toLong(16).toInt())
}
fun contrast(fg:Color,bg:Color):Float {
    val base = bg.compositeOver(Color.White)
    val a = fg.compositeOver(base).luminance()+.05f
    val b = base.luminance()+.05f
    return maxOf(a,b)/minOf(a,b)
}
fun Look.ink(key:String, fallback:Color) = hexColor(this[side+key]) ?: fallback
internal fun Look.translationBackground(colors:androidx.compose.material3.ColorScheme):Color {
    val base=ink("translationPlate",colors.secondaryContainer)
    return base.copy(alpha=base.alpha*fraction("translationAlpha"))
}
fun Look.avatar(key:String) = when(this[key+"Shape"]) {
    "圆形" -> RoundedCornerShape(50)
    "方形" -> RoundedCornerShape(0.dp)
    "自定义" -> RoundedCornerShape(n(key+"Radius").dp)
    else -> RoundedCornerShape(25)
}
@Composable
fun lookStyle(key:String, base:TextStyle):TextStyle {
    val look = LocalLook.current
    val size = look.n(key+"Size")
    val body = key=="user" || key=="ai"
    val weight = if(body) listOf(FontWeight.Light,FontWeight.Normal,FontWeight.Medium,FontWeight.SemiBold,FontWeight.Bold)[
        listOf("细体","常规","中等","半粗","粗体").indexOf(look["weight"]).coerceAtLeast(0)] else base.fontWeight
    val height = when {
        body -> if(look.n("leading")==163) 1.625f else look.fraction("leading")
        key=="edit" -> 1.5f
        else -> 20f/13
    }
    return base.copy(fontSize=size.sp,lineHeight=(size*height).sp,fontWeight=weight,
        letterSpacing=if(body && look.n("tracking")!=0) (look.n("tracking")/10f).sp else base.letterSpacing,
        fontFamily=LocalFonts.current[look[key+"font"]] ?: base.fontFamily)
}

@Composable
fun LookTheme(look: Look, content: @Composable ()->Unit) {
    val base = LocalScaleBase.current ?: LocalDensity.current
    val fonts = remember(look) { listOf("","ai","user","edit","code","think").map { look[it+"font"] }.filter { it.startsWith('/') }.distinct() }
    val families by produceState(mapOf<String,FontFamily>("等宽" to FontFamily.Monospace,"系统" to FontFamily.Default,"衬线" to FontFamily.Serif,"无衬线" to FontFamily.SansSerif),fonts) {
        val loaded = withContext(Dispatchers.IO) {
            fonts.mapNotNull { path -> runCatching {
                val file = File(path)
                check(file.isFile)
                path to (fontCache.get(path) ?: FontFamily(checkNotNull(Typeface.Builder(file).build())).also { fontCache.put(path,it) })
            }.getOrNull() }.toMap()
        }
        value = value.filterKeys { !it.startsWith('/') } + loaded
    }
    val typography = remember(families,look["font"]) {
        val family = families[look["font"]] ?: FontFamily.SansSerif
        fun TextStyle.f() = copy(fontFamily=family)
        with(AppTypography) { copy(bodyLarge=bodyLarge.f(),bodyMedium=bodyMedium.f(),bodySmall=bodySmall.f(),
            labelSmall=labelSmall.f(),labelMedium=labelMedium.f(),labelLarge=labelLarge.f(),titleLarge=titleLarge.f(),
            titleMedium=titleMedium.f(),titleSmall=titleSmall.f(),headlineSmall=headlineSmall.f(),headlineMedium=headlineMedium.f(),
            headlineLarge=headlineLarge.f(),displayLarge=displayLarge.f(),displaySmall=displaySmall.f(),displayMedium=displayMedium.f()) }
    }
    val scheme = lookColors(look)
    CompositionLocalProvider(LocalLook provides look,LocalFonts provides families,LocalScaleBase provides base,
        LocalDensity provides Density(base.density,base.fontScale*look.fraction("scale"))) {
        MaterialTheme(colorScheme=scheme,typography=typography,shapes=AppShapes,content=content)
    }
}

@Composable
internal fun lookColors(look: Look): androidx.compose.material3.ColorScheme {
    val context = LocalContext.current
    // Typography, geometry and panel sliders must not invalidate the platform palette.
    val paletteKey = listOf("dynamic","palette","page","card","text","sub","accent","selected").map { look[look.side+it] }
    val scheme = remember(look.dark,look.n("black"),paletteKey,context) {
        val original = when {
            Build.VERSION.SDK_INT>=31 && look.dynamic -> if (look.dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            look.dark -> look.palette.dark()
            else -> look.palette.light()
        }.let { if(look.dark) it.blackPages() else it }
        with(original) {
            val black = look.n("black")
            val page = look.ink("page",if(look.dark && black>0) Color(black,black,black) else surfaceContainer)
            val lifted = if(look.dark && black>0) lerp(page,Color.White,.10f) else surfaceContainerLowest
            val card = look.ink("card",lifted)
            copy(surfaceContainer=page,background=look.ink("page",if(look.dark) page else background),
                surface=look.ink("page",if(look.dark) page else surface),surfaceContainerLowest=card,
                surfaceContainerHigh=if(look.dark && black>0) lerp(page,Color.White,.15f) else surfaceContainerHigh,
                primary=look.ink("accent",primary),onSurface=look.ink("text",onSurface),onSurfaceVariant=look.ink("sub",onSurfaceVariant),
                primaryContainer=look.ink("selected",primaryContainer),secondaryContainer=look.ink("selected",secondaryContainer))
        }
    }
    return scheme
}
