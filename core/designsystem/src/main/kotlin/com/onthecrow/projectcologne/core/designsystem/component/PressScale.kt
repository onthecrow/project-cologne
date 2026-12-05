package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The app's buttons answer a press so: give the button [interactions] and this modifier. */
/**
 * Shrinks while pressed and comes back once let go, but only after shrinking all the way: a tap too short
 * to see still shows.
 */
@Composable
fun Modifier.pressScale(interactions: MutableInteractionSource): Modifier {
    val scale = remember { Animatable(1f) }
    var isPressed by remember { mutableStateOf(false) }
    LaunchedEffect(interactions) {
        var press: Job? = null
        interactions.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    isPressed = true
                    press?.cancel()
                    press = launch {
                        scale.animateTo(PRESSED_SCALE, tween(PRESS_MS))
                        snapshotFlow { isPressed }.first { !it }
                        scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 600f))
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> isPressed = false
            }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

private const val PRESSED_SCALE = 0.82f
private const val PRESS_MS = 110
