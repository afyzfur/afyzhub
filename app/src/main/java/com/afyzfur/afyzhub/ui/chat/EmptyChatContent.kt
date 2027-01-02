package com.afyzfur.afyzhub.ui.chat

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

// Native Black weight and advances; rounded outlines are baked into the font,
// with no runtime path effects, extra text layers or blur passes.
private val GreetingSoftSans = FontFamily(Font(com.afyzhub.chat.R.font.greeting_soft_sans_black, weight = FontWeight.Black))

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

/** A compact greeting pair, with a quiet salutation and a single primary sentence. */
@Composable
fun EmptyChatContent(
    prompts: List<String>,
    shufflePrompts: Boolean = true,
    memoryTopics: List<String> = emptyList(),
    modifier: Modifier = Modifier,
    hasBackgroundImage: Boolean = false,
    avoidEditor: Boolean = false
) {
    val dayRotation = remember { (System.currentTimeMillis() / MILLIS_PER_DAY).toInt() }
    val greetingText = remember { greeting() }
    val greetingPrompt = remember(prompts, memoryTopics, dayRotation, shufflePrompts) {
        selectGreetingPrompt(prompts, memoryTopics, if (shufflePrompts) dayRotation else 0)
    }
    // Theme text can be nearly invisible over a photo. Use an explicit light foreground
    // and a restrained shadow only on photos; leave the background and input bar intact.
    val foreground = if (hasBackgroundImage) Color.White else MaterialTheme.colorScheme.onSurface
    val density = LocalDensity.current
    val shadow = if (hasBackgroundImage) with(density) {
        Shadow(color = Color.Black.copy(alpha = 0.65f), offset = Offset(0f, 1.dp.toPx()), blurRadius = 2.dp.toPx())
    } else null
    // Measure the complete greeting before placing it. With little space left above
    // the editor, fade the pair away rather than scrolling half a line into view.
    val scroll = rememberScrollState()
    val viewport = if (avoidEditor) Modifier else Modifier.verticalScroll(scroll)
    androidx.compose.ui.layout.Layout(modifier=modifier.fillMaxSize().then(viewport).padding(horizontal=32.dp),content={
            Column(
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GreetingText(
                    text = greetingText, tag = "time-greeting",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = GreetingSoftSans, fontSize = 26.sp, lineHeight = 36.sp,
                        fontWeight = FontWeight.Black, fontSynthesis = FontSynthesis.None, letterSpacing = 0.sp, shadow = shadow
                    ),
                    color = foreground
                )
                greetingPrompt?.let { prompt ->
                    Spacer(Modifier.height(8.dp))
                    GreetingText(
                        text = prompt, tag = "daily-greeting",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = GreetingSoftSans, fontSize = 34.sp, lineHeight = 46.sp,
                            fontWeight = FontWeight.Black, fontSynthesis = FontSynthesis.None, letterSpacing = 0.sp, shadow = shadow
                        ),
                        color = foreground
                    )
                }
            }
    }) { children,c ->
        val pair=children.single().measure(c.copy(minWidth=0,minHeight=0,maxHeight=androidx.compose.ui.unit.Constraints.Infinity))
        val height=if(c.hasBoundedHeight) c.maxHeight else maxOf(c.minHeight,pair.height+40.dp.roundToPx())
        val room=height-pair.height
        layout(c.maxWidth,height) {
            if(room>=0) pair.placeRelativeWithLayer((c.maxWidth-pair.width)/2,(room*.38f).toInt()) {
                alpha=if(avoidEditor) (room/32.dp.toPx()).coerceIn(0f,1f) else 1f
            }
        }
    }
}

@Composable
private fun GreetingText(text: String, tag: String, style: TextStyle, color: Color) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        style = style,
        color = color,
        textAlign = TextAlign.Center
    )
}

/** 按当前时段返回问候语 */
private fun greeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..10 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_e548bb9ff768)
        in 11..13 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_73873269282e)
        in 14..17 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_38fbe77e8438)
        in 18..22 -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_509f35e0ee20)
        else -> com.afyzfur.afyzhub.util.AppText.get(com.afyzhub.chat.R.string.ui_4759e7511ccb)
    }
}

// 问候词默认值已移至 data/settings/UiPreferences.kt 的 DefaultQuickPrompts，
// 由设置页管理，此处不再硬编码。
