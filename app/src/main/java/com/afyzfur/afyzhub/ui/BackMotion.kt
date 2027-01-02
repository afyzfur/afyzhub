package com.afyzfur.afyzhub.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.afyzfur.afyzhub.ui.theme.LocalLook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun motionMillis(ms:Int):Int {
    val look=LocalLook.current
    return if(look["animation"]=="none") 0 else (ms/look.fraction("speed")).toInt()
}

/** Navigation owns page pops. Only transient modes and dialog windows intercept back. */
@Composable
internal fun localBack(enabled:Boolean=true, onBack:()->Unit): Modifier {
    val progress=remember { Animatable(0f) }
    var sign by remember { mutableFloatStateOf(1f) }
    val scope=rememberCoroutineScope()
    var settling by remember { mutableStateOf<Job?>(null) }
    val duration=motionMillis(145)
    val finish by rememberUpdatedState(onBack)
    LaunchedEffect(enabled) { if(!enabled) { settling?.cancel(); progress.snapTo(0f) } }
    PredictiveBackHandler(enabled=enabled) { events ->
        settling?.cancel()
        try {
            events.collect { event ->
                sign=if(event.swipeEdge==BackEventCompat.EDGE_RIGHT) -1f else 1f
                if(duration>0) progress.snapTo(event.progress.coerceIn(0f,1f))
            }
        } catch (cancel:CancellationException) {
            settling=scope.launch { progress.animateTo(0f,tween(duration)) }
            throw cancel
        }
        finish()
        progress.snapTo(0f)
    }
    return Modifier.graphicsLayer {
        val amount=progress.value
        translationX=sign*24.dp.toPx()*amount
        scaleX=1f-.07f*amount
        scaleY=scaleX
        alpha=1f-.35f*amount
    }
}
