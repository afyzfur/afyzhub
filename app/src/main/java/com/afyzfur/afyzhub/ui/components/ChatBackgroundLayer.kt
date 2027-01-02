package com.afyzfur.afyzhub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import com.afyzfur.afyzhub.data.settings.ChatAppearance
import com.afyzfur.afyzhub.ui.theme.*

@Composable
fun ChatBackgroundLayer(appearance: ChatAppearance, modifier: Modifier = Modifier) {
    val l = LocalLook.current
    val c = MaterialTheme.colorScheme
    val mode = l[l.side+"bg"]
    if(mode !in listOf("图片","跟随主题")) {
        val start = l.ink("start",c.surfaceContainer)
        val colors = listOfNotNull(start,hexColor(l[l.side+"middle"]),l.ink("end",c.primaryContainer))
        val fill = when(mode) {
            "纯色" -> modifier.background(start)
            "径向渐变" -> modifier.background(Brush.radialGradient(colors))
            else -> modifier.background(when(l["direction"]) {
                "横向" -> Brush.horizontalGradient(colors)
                "左上至右下" -> Brush.linearGradient(colors)
                "右上至左下" -> Brush.linearGradient(colors, Offset(Float.POSITIVE_INFINITY,0f),Offset(0f,Float.POSITIVE_INFINITY))
                else -> Brush.verticalGradient(colors)
            })
        }
        Box(fill)
        return
    }
    if (!appearance.hasBackgroundImage) return
    val effect = appearance.backgroundEffect
    Box(modifier.clipToBounds().background(c.surfaceContainer)) {
        LocalImage(path = appearance.backgroundPath.orEmpty(), version = appearance.imageVersion, contentDescription = null,
            contentScale = when(l["fit"]) { "适应" -> ContentScale.Fit; "拉伸" -> ContentScale.FillBounds; else -> ContentScale.Crop },
            alignment = when(l["position"]) { "上" -> Alignment.TopCenter; "下" -> Alignment.BottomCenter; "左" -> Alignment.CenterStart; "右" -> Alignment.CenterEnd; else -> Alignment.Center },
            blur = if(effect.usesBlur) appearance.backgroundBlur else 0f, modifier = Modifier.fillMaxSize())
        if (effect.usesDim) Box(Modifier.fillMaxSize().background(l.ink("mask",c.surface).copy(alpha=appearance.backgroundDim)))
    }
}
