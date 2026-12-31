package com.example.callcrm.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Shared luxury motion specs for Ran Lanka CRM.
 * All motion stays smooth (180–350ms, 60fps via graphicsLayer) and respects system "Remove animations".
 */
object RanLankaMotion {
    const val STAGGER_DELAY_MS = 40L
    const val MAX_STAGGER_ITEMS = 8
    const val STANDARD_DURATION_MS = 260
    const val COUNT_UP_DURATION_MS = 700
    const val CELEBRATION_DURATION_MS = 1200L

    fun <T> defaultSpring() = spring<T>(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> snappySpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> defaultTween(durationMillis: Int = STANDARD_DURATION_MS) = tween<T>(
        durationMillis = durationMillis,
        easing = FastOutSlowInEasing
    )
}

/**
 * Returns true when the user enabled "Remove animations" (animator_duration_scale == 0).
 */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale == 0f
        }.getOrDefault(false)
    }
}

/**
 * Reusable spring press-scale effect (scales to 0.965 on touch down, springs back on release)
 * using graphicsLayer so layout and sibling recompositions are untouched.
 */
fun Modifier.pressScale(
    enabled: Boolean = true,
    targetScale: Float = 0.965f
): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    if (!enabled || reduceMotion) return@composed this

    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) targetScale else 1f,
        animationSpec = RanLankaMotion.snappySpring(),
        label = "pressScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled) {
            awaitPointerEventScope {
                while (true) {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressed = true
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    pressed = false
                }
            }
        }
}

/**
 * Smooth spring staggered slide-up + subtle scale (0.96 -> 1) + fade entrance for list items.
 * Uses graphicsLayer so it stays silky at 60fps.
 */
fun Modifier.staggeredEntrance(index: Int): Modifier = composed {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion || index >= RanLankaMotion.MAX_STAGGER_ITEMS) return@composed this

    val progress = remember { Animatable(0f) }
    val slideOffsetPx = with(LocalDensity.current) { 22.dp.toPx() }

    LaunchedEffect(Unit) {
        delay(index * RanLankaMotion.STAGGER_DELAY_MS)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = RanLankaMotion.defaultSpring()
        )
    }

    this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1.04f)
        alpha = p.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * slideOffsetPx
        val s = 0.96f + (0.04f * progress.value)
        scaleX = s
        scaleY = s
    }
}

/**
 * Returns an animated horizontal pixel offset that performs a short crisp shake
 * whenever [errorTrigger] increments (> 0).
 */
@Composable
fun rememberShakeOffsetPx(errorTrigger: Int): Float {
    val reduceMotion = rememberReduceMotion()
    val offset = remember { Animatable(0f) }
    val amplitude = with(LocalDensity.current) { 8.dp.toPx() }

    LaunchedEffect(errorTrigger) {
        if (errorTrigger > 0 && !reduceMotion) {
            offset.snapTo(0f)
            val pattern = listOf(1f, -0.9f, 0.7f, -0.5f, 0.25f, 0f)
            for (step in pattern) {
                offset.animateTo(
                    targetValue = step * amplitude,
                    animationSpec = tween(durationMillis = 42, easing = FastOutSlowInEasing)
                )
            }
        }
    }
    return offset.value
}
