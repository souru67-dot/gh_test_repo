package com.souru.koyomi.ui.common

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset

/**
 * The app's motion vocabulary, after Apple's fluid-interface guidance:
 * critically damped springs (no overshoot) with a ~0.32 s response, which
 * start at once and can be interrupted and reversed mid-flight.
 */
object Motion {
    /** (2π / 0.32 s)² — Apple's "response 0.32" expressed as stiffness. */
    const val STIFFNESS = 385f

    fun <T> spring(visibilityThreshold: T? = null): FiniteAnimationSpec<T> =
        androidx.compose.animation.core.spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = STIFFNESS,
            visibilityThreshold = visibilityThreshold,
        )

    /** For slide transitions (pixel offsets settle without a sub-pixel tail). */
    val slide: FiniteAnimationSpec<IntOffset> = spring(IntOffset.VisibilityThreshold)

    val fade: FiniteAnimationSpec<Float> = spring()

    /** Short, quiet fade used instead of movement when the user asked for less motion. */
    val reducedFade: FiniteAnimationSpec<Float> =
        androidx.compose.animation.core.tween(durationMillis = 150)
}

/**
 * True when the system "Remove animations" setting is on (animator duration
 * scale 0). Movement is then replaced by quick fades or skipped; feedback
 * that aids understanding (colour, a fade) stays.
 */
fun isReduceMotion(context: Context): Boolean =
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) { isReduceMotion(context) }
}
