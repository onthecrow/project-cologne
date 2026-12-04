package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What follows the end of a track, as the repeat button shows it. */
enum class RepeatButtonMode { Off, All, One }

/**
 * A player's controls in a row, as players have them: shuffle, previous, play or pause, next, repeat.
 * Shuffle and repeat are in [inactiveColor] when off, faded as the part of a waveform yet to play, and
 * in [activeColor] when on, either way of repeating.
 *
 * A button pressed shrinks and comes back, all the way however short the touch. One whose icon changes
 * with it (play and pause, shuffle, repeat) lets the old icon fade out and the new one fade in, growing.
 */
@Composable
fun PlaybackControlsView(
    isPlaying: Boolean,
    isShuffled: Boolean,
    repeatMode: RepeatButtonMode,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onRepeatClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = LocalContentColor.current,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    inactiveColor: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(
            onClick = onShuffleClick,
            icon = ControlIcon(
                R.drawable.ic_shuffle,
                if (isShuffled) R.string.designsystem_shuffle_on else R.string.designsystem_shuffle_off,
                if (isShuffled) activeColor else inactiveColor,
            ),
        )
        ControlButton(
            onClick = onPreviousClick,
            enabled = hasPrevious,
            icon = ControlIcon(R.drawable.ic_skip_previous, R.string.designsystem_previous, contentColor),
            iconSize = SKIP_ICON_SIZE,
        )
        PlayPauseButton(isPlaying, onPlayPauseClick)
        ControlButton(
            onClick = onNextClick,
            enabled = hasNext,
            icon = ControlIcon(R.drawable.ic_skip_next, R.string.designsystem_next, contentColor),
            iconSize = SKIP_ICON_SIZE,
        )
        ControlButton(
            onClick = onRepeatClick,
            icon = when (repeatMode) {
                RepeatButtonMode.Off -> ControlIcon(R.drawable.ic_repeat, R.string.designsystem_repeat_off, inactiveColor)
                RepeatButtonMode.All -> ControlIcon(R.drawable.ic_repeat, R.string.designsystem_repeat_all, activeColor)
                RepeatButtonMode.One -> ControlIcon(R.drawable.ic_repeat_one, R.string.designsystem_repeat_one, activeColor)
            },
        )
    }
}

/** An icon of a button: what it shows, what it says, and its colour. Another of these is another icon. */
private data class ControlIcon(val drawable: Int, val description: Int, val color: Color)

@Composable
private fun ControlButton(
    onClick: () -> Unit,
    icon: ControlIcon,
    enabled: Boolean = true,
    iconSize: Dp = ICON_SIZE,
) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactions,
        modifier = Modifier
            .size(BUTTON_SIZE)
            .pressScale(interactions),
    ) {
        ChangingIcon(icon, iconSize)
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    FilledIconButton(
        onClick = onClick,
        interactionSource = interactions,
        modifier = Modifier
            .size(72.dp)
            .pressScale(interactions),
    ) {
        ChangingIcon(
            ControlIcon(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) R.string.designsystem_pause else R.string.designsystem_play,
                // The filled button's own.
                Color.Unspecified,
            ),
            size = 40.dp,
        )
    }
}

/** [icon], and when it changes, the old one fading out, then the new one fading in as it grows. */
@Composable
private fun ChangingIcon(icon: ControlIcon, size: Dp) {
    AnimatedContent(
        targetState = icon,
        transitionSpec = {
            (fadeIn(tween(ICON_IN_MS, delayMillis = ICON_OUT_MS)) + scaleIn(tween(ICON_IN_MS, delayMillis = ICON_OUT_MS), initialScale = 0.6f))
                .togetherWith(fadeOut(tween(ICON_OUT_MS)))
        },
        contentAlignment = Alignment.Center,
        label = "icon",
    ) { shown ->
        Icon(
            painter = painterResource(shown.drawable),
            contentDescription = stringResource(shown.description),
            tint = if (shown.color == Color.Unspecified) LocalContentColor.current else shown.color,
            modifier = Modifier.size(size),
        )
    }
}

/**
 * Shrinks while pressed and comes back once let go, but only after shrinking all the way: a tap too short
 * to see still shows.
 */
@Composable
private fun Modifier.pressScale(interactions: MutableInteractionSource): Modifier {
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

private val BUTTON_SIZE = 56.dp
private val ICON_SIZE = 28.dp
private val SKIP_ICON_SIZE = 40.dp
private const val PRESSED_SCALE = 0.82f
private const val PRESS_MS = 110
private const val ICON_OUT_MS = 110
private const val ICON_IN_MS = 220

@Preview(showBackground = true)
@Composable
private fun PlaybackControlsViewPreview() {
    CologneTheme {
        PlaybackControlsView(
            isPlaying = true,
            isShuffled = true,
            repeatMode = RepeatButtonMode.One,
            hasPrevious = true,
            hasNext = false,
            onPlayPauseClick = {},
            onPreviousClick = {},
            onNextClick = {},
            onShuffleClick = {},
            onRepeatClick = {},
        )
    }
}
