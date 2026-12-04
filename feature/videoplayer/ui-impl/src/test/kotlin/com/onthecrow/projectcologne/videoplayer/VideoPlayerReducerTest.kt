package com.onthecrow.projectcologne.videoplayer

import com.onthecrow.projectcologne.core.designsystem.component.Filmstrip
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.VideoSize
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class VideoPlayerReducerTest {

    private val reducer = VideoPlayerReducer()
    private val media = PlaybackMedia("content://video/1", "film.mkv", MediaKind.Video)
    private val playing = PlaybackState(
        media = media,
        status = PlaybackStatus.Ready,
        playWhenReady = true,
        positionMs = 5_000,
        durationMs = 60_000,
        isSeekable = true,
        videoSize = VideoSize(1920, 800),
        videoDecoder = "ffmpeg (hevc)",
    )

    @Test
    fun `playback fills the state`() = runTest {
        val state = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnPlaybackChange(playing))
        assertTrue(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(5_000, state.positionMs)
        assertEquals(60_000, state.durationMs)
        assertEquals(2.4f, state.aspectRatio)
        assertEquals("ffmpeg (hevc)", state.videoDecoder)
    }

    @Test
    fun `the next video of the playlist is shown, without the last one's strip`() = runTest {
        val strip = Filmstrip(listOf(null), 2.4f)
        var state = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnPlaybackChange(playing))
        state = reducer.reduce(state, VideoPlayerEvent.OnFilmstripChange(media.uri, strip))
        assertEquals(strip, state.filmstrip)

        val next = playing.copy(media = PlaybackMedia("content://video/2", "sequel.mkv", MediaKind.Video), hasPrevious = true)
        state = reducer.reduce(state, VideoPlayerEvent.OnPlaybackChange(next))
        assertEquals("sequel.mkv", state.title)
        assertEquals("content://video/2", state.uri)
        assertEquals(Filmstrip.Empty, state.filmstrip)
        assertTrue(state.hasPrevious)
        // The last one's, late: not shown.
        assertSame(state, reducer.reduce(state, VideoPlayerEvent.OnFilmstripChange(media.uri, strip)))
    }

    @Test
    fun `the dragged thumb wins over the playback position until it is let go`() = runTest {
        var state = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnPlaybackChange(playing))
        state = reducer.reduce(state, VideoPlayerEvent.OnSeek(30_000))
        state = reducer.reduce(state, VideoPlayerEvent.OnPlaybackChange(playing.copy(positionMs = 5_250)))
        assertEquals(30_000, state.shownPositionMs)

        state = reducer.reduce(state, VideoPlayerEvent.OnSeekFinish(30_000))
        assertNull(state.seekPositionMs)
        assertEquals(30_000, state.shownPositionMs)
    }

    @Test
    fun `the controls hide on timeout only while playing`() = runTest {
        val shown = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnPlaybackChange(playing))
        assertFalse(reducer.reduce(shown, VideoPlayerEvent.OnControlsTimeout).controlsVisible)

        val paused = reducer.reduce(shown, VideoPlayerEvent.OnPlayPauseClick(play = false))
        assertTrue(reducer.reduce(paused, VideoPlayerEvent.OnControlsTimeout).controlsVisible)

        val seeking = reducer.reduce(shown, VideoPlayerEvent.OnSeek(1_000))
        assertTrue(reducer.reduce(seeking, VideoPlayerEvent.OnControlsTimeout).controlsVisible)
    }

    @Test
    fun `an error brings the controls back with its message`() = runTest {
        val hidden = VideoPlayerState(title = "film.mkv", controlsVisible = false)
        val failed = playing.copy(status = PlaybackStatus.Error, errorMessage = "No decoder")
        val state = reducer.reduce(hidden, VideoPlayerEvent.OnPlaybackChange(failed))
        assertTrue(state.hasFailed)
        assertTrue(state.controlsVisible)
        assertFalse(state.isPlaying)
        assertEquals("No decoder", state.errorMessage)
    }

    @Test
    fun `a stopped player leaves the state as it was`() = runTest {
        val state = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnPlaybackChange(playing))
        assertSame(state, reducer.reduce(state, VideoPlayerEvent.OnPlaybackChange(PlaybackState())))
    }

    @Test
    fun `debug info is kept as it comes`() = runTest {
        val info = PlaybackDebugInfo(listOf(PlaybackDebugInfo.Section("Source", listOf(PlaybackDebugInfo.Row("Container", "asf")))))
        val state = reducer.reduce(VideoPlayerState(title = "film.mkv"), VideoPlayerEvent.OnDebugInfoChange(info))
        assertEquals(info, state.debugInfo)
    }
}
