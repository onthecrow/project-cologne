package com.onthecrow.projectcologne.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.R
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme

/** What follows the end of a track, as the repeat button shows it. */
enum class RepeatButtonMode { Off, All, One }

/**
 * A player's controls in a row, as players have them: shuffle, previous, play or pause, next, repeat.
 * All but play alike in size, all evenly apart across the width (no further apart than [MAX_GAP], the
 * row then in the middle), so play stands in the middle however wide it is.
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
    /** Laid on the previous, play and next buttons together, for what holds them to follow them. */
    transportModifier: Modifier = Modifier,
    /** How see-through shuffle and repeat are, fading on their own. */
    sideButtonsAlpha: Float = 1f,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val gap = ((maxWidth - FullSizes.button * 4 - FullSizes.play) / 4).coerceIn(0.dp, MAX_GAP)
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton(
                modifier = Modifier.alpha(sideButtonsAlpha),
                buttonSize = FullSizes.button,
                onClick = onShuffleClick,
                icon = ControlIcon(
                    R.drawable.ic_shuffle,
                    if (isShuffled) R.string.designsystem_shuffle_on else R.string.designsystem_shuffle_off,
                    if (isShuffled) activeColor else inactiveColor,
                ),
            )
            TransportControlsView(
                isPlaying = isPlaying,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                onPlayPauseClick = onPlayPauseClick,
                onPreviousClick = onPreviousClick,
                onNextClick = onNextClick,
                contentColor = contentColor,
                // As wide as its buttons and the gaps between them: spread across it, as the row is.
                modifier = Modifier
                    .width(FullSizes.button * 2 + FullSizes.play + gap * 2)
                    .then(transportModifier),
            )
            ControlButton(
                modifier = Modifier.alpha(sideButtonsAlpha),
                buttonSize = FullSizes.button,
                onClick = onRepeatClick,
                icon = when (repeatMode) {
                    RepeatButtonMode.Off -> ControlIcon(R.drawable.ic_repeat, R.string.designsystem_repeat_off, inactiveColor)
                    RepeatButtonMode.All -> ControlIcon(R.drawable.ic_repeat, R.string.designsystem_repeat_all, activeColor)
                    RepeatButtonMode.One -> ControlIcon(R.drawable.ic_repeat_one, R.string.designsystem_repeat_one, activeColor)
                },
            )
        }
    }
}

/**
 * Previous, play or pause, next: the middle of [PlaybackControlsView], spread across the width it is
 * given, and on their own where the player is small, [compact], close together. Pressed, they shrink and
 * come back as the others do.
 */
@Composable
fun TransportControlsView(
    isPlaying: Boolean,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPlayPauseClick: () -> Unit,
    onPreviousClick: () -> Unit,
    onNextClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentColor: Color = LocalContentColor.current,
) {
    val sizes = if (compact) CompactSizes else FullSizes
    Row(
        modifier = modifier,
        horizontalArrangement = if (compact) Arrangement.spacedBy(sizes.gap) else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(
            onClick = onPreviousClick,
            enabled = hasPrevious,
            icon = ControlIcon(R.drawable.ic_skip_previous, R.string.designsystem_previous, contentColor),
            iconSize = sizes.skipIcon,
            buttonSize = sizes.button,
        )
        PlayPauseButton(isPlaying, onPlayPauseClick, sizes.play, sizes.playIcon)
        ControlButton(
            onClick = onNextClick,
            enabled = hasNext,
            icon = ControlIcon(R.drawable.ic_skip_next, R.string.designsystem_next, contentColor),
            iconSize = sizes.skipIcon,
            buttonSize = sizes.button,
        )
    }
}

/** How big the transport buttons are, and how far apart when [compact][TransportControlsView]. */
private class TransportSizes(val button: Dp, val skipIcon: Dp, val play: Dp, val playIcon: Dp, val gap: Dp)

private val FullSizes = TransportSizes(button = 56.dp, skipIcon = 40.dp, play = 72.dp, playIcon = 40.dp, gap = 0.dp)

/** The most the buttons of [PlaybackControlsView] stand apart, on a wide screen. */
private val MAX_GAP = 32.dp
private val CompactSizes = TransportSizes(button = 40.dp, skipIcon = 28.dp, play = 48.dp, playIcon = 28.dp, gap = 0.dp)

/** An icon of a button: what it shows, what it says, and its colour. Another of these is another icon. */
private data class ControlIcon(val drawable: Int, val description: Int, val color: Color)

@Composable
private fun ControlButton(
    onClick: () -> Unit,
    icon: ControlIcon,
    enabled: Boolean = true,
    iconSize: Dp = ICON_SIZE,
    buttonSize: Dp = BUTTON_SIZE,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    IconButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactions,
        modifier = modifier
            .size(buttonSize)
            .pressScale(interactions),
    ) {
        ChangingIcon(icon, iconSize)
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, onClick: () -> Unit, size: Dp, iconSize: Dp) {
    val interactions = remember { MutableInteractionSource() }
    FilledIconButton(
        onClick = onClick,
        interactionSource = interactions,
        modifier = Modifier
            .size(size)
            .pressScale(interactions),
    ) {
        ChangingIcon(
            ControlIcon(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                if (isPlaying) R.string.designsystem_pause else R.string.designsystem_play,
                // The filled button's own.
                Color.Unspecified,
            ),
            size = iconSize,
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

private val BUTTON_SIZE = 56.dp
private val ICON_SIZE = 28.dp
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
