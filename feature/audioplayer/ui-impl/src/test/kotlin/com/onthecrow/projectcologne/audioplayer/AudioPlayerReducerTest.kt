package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioPlayerReducerTest {

    private val reducer = AudioPlayerReducer()
    private val media = PlaybackMedia("content://audio/1", "song.ape", MediaKind.Audio, "Artist")
    private val playing = PlaybackState(
        media = media,
        status = PlaybackStatus.Ready,
        playWhenReady = true,
        positionMs = 5_000,
        durationMs = 200_000,
        isSeekable = true,
        audioDecoder = "ffmpeg (ape)",
    )

    @Test
    fun `playback fills the state`() = runTest {
        val state = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
        assertTrue(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(5_000, state.positionMs)
        assertEquals(200_000, state.durationMs)
        assertEquals("ffmpeg (ape)", state.decoder)
    }

    @Test
    fun `the dragged thumb wins over the playback position until it is let go`() = runTest {
        var state = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnSeek(90_000))
        state = reducer.reduce(state, AudioPlayerEvent.OnPlaybackChange(playing))
        assertEquals(90_000, state.shownPositionMs)

        state = reducer.reduce(state, AudioPlayerEvent.OnSeekFinish(90_000))
        assertEquals(90_000, state.shownPositionMs)
    }

    @Test
    fun `another media in the player stops this screen`() = runTest {
        val shown = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
        val other = playing.copy(media = media.copy(uri = "content://audio/2", title = "other.mp3"), positionMs = 1)

        val state = reducer.reduce(shown, AudioPlayerEvent.OnPlaybackChange(other))
        assertFalse(state.isPlaying)
        assertEquals(5_000, state.positionMs)
    }

    @Test
    fun `debug info is kept as it comes`() = runTest {
        val info = PlaybackDebugInfo(listOf(PlaybackDebugInfo.Section("Audio", listOf(PlaybackDebugInfo.Row("Decoder", "ffmpeg (ape)")))))
        val state = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnDebugInfoChange(info))
        assertEquals(info, state.debugInfo)
    }

    @Test
    fun `the player's renaming by tags shows`() = runTest {
        val named = AudioPlayerState(uri = media.uri, title = "Rammstein - Deutschland (hitmos.fm).mp3", artist = "From the library")
        val renamed = playing.copy(media = media.copy(title = "DEUTSCHLAND", subtitle = null))
        val state = reducer.reduce(named, AudioPlayerEvent.OnPlaybackChange(renamed))
        assertEquals("DEUTSCHLAND", state.title)
        assertEquals("From the library", state.artist)
    }
}
