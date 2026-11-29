package com.onthecrow.projectcologne.videoplayer

import android.view.Surface
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import com.onthecrow.projectcologne.core.designsystem.theme.CologneTheme
import com.onthecrow.projectcologne.core.playback.debug.PlaybackDebugOverlay
import com.onthecrow.projectcologne.videoplayer.view.VideoControlsView
import com.onthecrow.projectcologne.videoplayer.view.VideoSurfaceView

@Composable
internal fun VideoPlayerScreen(
    state: VideoPlayerState,
    modifier: Modifier = Modifier,
    onSurfaceChange: (Surface?) -> Unit = {},
    onEvent: (VideoPlayerEvent) -> Unit = {},
) {
    KeepScreenOn()
    SystemBars(visible = state.controlsVisible)
    LifecycleStartEffect(Unit) {
        onStopOrDispose { onEvent(VideoPlayerEvent.OnStop) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onEvent(VideoPlayerEvent.OnScreenTap) },
            ),
    ) {
        VideoSurfaceView(
            aspectRatio = state.aspectRatio,
            onSurfaceChange = onSurfaceChange,
            modifier = Modifier.fillMaxSize(),
        )
        AnimatedVisibility(visible = state.controlsVisible, enter = fadeIn(), exit = fadeOut()) {
            VideoControlsView(state = state, onEvent = onEvent)
        }
        // Above the controls and independent of them: it has to stay readable while the video plays.
        state.debugInfo?.let { info ->
            PlaybackDebugOverlay(
                info = info,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(start = 8.dp, top = 56.dp),
            )
        }
    }
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/** The system bars come and go with the controls, and come back for good when the screen is left. */
@Composable
private fun SystemBars(visible: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller, visible) {
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (visible) {
            controller.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

@Preview(widthDp = 720, heightDp = 360)
@Composable
private fun VideoPlayerScreenPreview() {
    CologneTheme {
        VideoPlayerScreen(
            state = VideoPlayerState(title = "holiday.wmv", isBuffering = false, positionMs = 12_000, durationMs = 95_000),
        )
    }
}
