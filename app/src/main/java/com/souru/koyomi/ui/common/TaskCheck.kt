package com.souru.koyomi.ui.common

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView

/**
 * A ToDo checkbox that answers completion: a confirm haptic on the same frame
 * the box ticks, and a small press-in-and-settle of the box itself. Unticking
 * stays quiet — feedback is kept for the moment that matters.
 */
@Composable
fun TaskCheck(checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val reduceMotion = rememberReduceMotion()
    val scale = remember { Animatable(1f) }
    var completions by remember { mutableIntStateOf(0) }
    LaunchedEffect(completions) {
        if (completions == 0 || reduceMotion) return@LaunchedEffect
        scale.snapTo(0.8f)
        scale.animateTo(1f, Motion.spring())
    }
    Checkbox(
        checked = checked,
        onCheckedChange = { nowChecked ->
            if (nowChecked) {
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30) {
                        HapticFeedbackConstants.CONFIRM
                    } else {
                        HapticFeedbackConstants.VIRTUAL_KEY
                    },
                )
                completions++
            }
            onToggle()
        },
        modifier = modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        },
    )
}
