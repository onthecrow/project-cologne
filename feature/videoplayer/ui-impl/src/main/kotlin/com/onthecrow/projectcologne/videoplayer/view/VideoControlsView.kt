package com.onthecrow.projectcologne.videoplayer.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.onthecrow.projectcologne.core.designsystem.component.FilmstripSeekBar
import com.onthecrow.projectcologne.core.designsystem.component.PlaybackControlsView
import com.onthecrow.projectcologne.core.designsystem.component.RepeatButtonMode
import com.onthecrow.projectcologne.core.playback.RepeatMode
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.videoplayer.VideoPlayerEvent
import com.onthecrow.projectcologne.videoplayer.VideoPlayerState
import com.onthecrow.projectcologne.videoplayer.ui.R
import com.onthecrow.projectcologne.core.designsystem.R as DesignR

/**
 * The overlay over the picture: title and decoders on top, an error in the middle, the transport in a row
 * above the seek bar below.
 * While the playhead is dragged only the seek bar stays, so the picture of the moment under it shows clear.
 */
@Composable
internal fun VideoControlsView(
    state: VideoPlayerState,
    onEvent: (VideoPlayerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val othersAlpha by animateFloatAsState(if (state.isScrubbing) 0f else 1f, label = "scrubbing")
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * othersAlpha))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer { alpha = othersAlpha }
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { onEvent(VideoPlayerEvent.OnBackClick) }) {
                Icon(
                    painter = painterResource(DesignR.drawable.ic_arrow_back),
                    contentDescription = stringResource(DesignR.string.designsystem_back),
                    tint = Color.White,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val decoders = listOfNotNull(
                    state.videoDecoder?.let { stringResource(R.string.videoplayer_decoder_video, it) },
                    state.audioDecoder?.let { stringResource(R.string.videoplayer_decoder_audio, it) },
                )
                if (decoders.isNotEmpty()) {
                    Text(
                        text = decoders.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { alpha = othersAlpha }
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val message = when {
                state.hasFailed -> listOfNotNull(stringResource(R.string.videoplayer_error), state.errorMessage).joinToString("\n")
                else -> state.errorMessage
            }
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            PlaybackControlsView(
                isPlaying = state.isPlaying,
                isShuffled = state.isShuffled,
                repeatMode = when (state.repeatMode) {
                    RepeatMode.Off -> RepeatButtonMode.Off
                    RepeatMode.All -> RepeatButtonMode.All
                    RepeatMode.One -> RepeatButtonMode.One
                },
                hasPrevious = true,
                hasNext = state.hasNext,
                onPlayPauseClick = { onEvent(VideoPlayerEvent.OnPlayPauseClick(play = !state.isPlaying)) },
                onPreviousClick = { onEvent(VideoPlayerEvent.OnPreviousClick) },
                onNextClick = { onEvent(VideoPlayerEvent.OnNextClick) },
                onShuffleClick = { onEvent(VideoPlayerEvent.OnShuffleClick) },
                onRepeatClick = { onEvent(VideoPlayerEvent.OnRepeatClick) },
                contentColor = Color.White,
                // Over the picture the theme's faded colour wouldn't show: white, faded.
                inactiveColor = Color.White.copy(alpha = 0.45f),
                modifier = Modifier
                    .graphicsLayer { alpha = othersAlpha }
                    .widthIn(max = 480.dp)
                    .align(Alignment.CenterHorizontally),
            )
            FilmstripSeekBar(
                positionMs = state.shownPositionMs,
                durationMs = state.durationMs,
                filmstrip = state.filmstrip,
                isPlaying = state.isAdvancing,
                enabled = state.isSeekable,
                onSeek = { onEvent(VideoPlayerEvent.OnSeek(it)) },
                onSeekFinish = { onEvent(VideoPlayerEvent.OnSeekFinish(it)) },
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(widthDp = 720, heightDp = 360)
@Composable
private fun VideoControlsViewPreview() {
    CologneTheme {
        VideoControlsView(
            state = VideoPlayerState(
                title = "Big Buck Bunny 1080p.mkv",
                isBuffering = false,
                positionMs = 65_000,
                durationMs = 596_000,
                isSeekable = true,
                videoDecoder = "ffmpeg (hevc)",
                audioDecoder = "c2.android.aac.decoder",
            ),
            onEvent = {},
        )
    }
}
