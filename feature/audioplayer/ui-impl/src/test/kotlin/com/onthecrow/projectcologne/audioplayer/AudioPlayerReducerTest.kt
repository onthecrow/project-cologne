package com.onthecrow.projectcologne.audioplayer

import com.onthecrow.projectcologne.core.playback.AudioFormatInfo
import com.onthecrow.projectcologne.core.playback.MediaKind
import com.onthecrow.projectcologne.core.playback.PlaybackMedia
import com.onthecrow.projectcologne.core.playback.PlaybackState
import com.onthecrow.projectcologne.core.playback.PlaybackStatus
import com.onthecrow.projectcologne.core.playback.PlaybackDebugInfo
import com.onthecrow.projectcologne.core.playback.Waveform
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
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
        audioFormat = AudioFormatInfo("APE", 44_100, 980_000),
        isTagsRead = true,
    )

    @Test
    fun `playback fills the state`() = runTest {
        val state = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
        assertTrue(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(5_000, state.positionMs)
        assertEquals(200_000, state.durationMs)
        assertEquals(AudioFormatInfo("APE", 44_100, 980_000), state.audioFormat)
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
    fun `the next track of the playlist is shown, without the last one's details`() = runTest {
        val shown = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
            .copy(waveform = Waveform(floatArrayOf(1f)))
        val next = playing.copy(media = media.copy(uri = "content://audio/2", title = "next.mp3"), positionMs = 1, hasNext = true)

        val state = reducer.reduce(shown, AudioPlayerEvent.OnPlaybackChange(next))
        assertEquals("content://audio/2", state.uri)
        assertEquals("next.mp3", state.title)
        assertEquals(1, state.positionMs)
        assertTrue(state.hasNext)
        assertNull(state.waveform)
        // The last one's, late: not shown.
        assertSame(state, reducer.reduce(state, AudioPlayerEvent.OnWaveformLoad(media.uri, Waveform(floatArrayOf(0.5f)))))
    }

    @Test
    fun `the way the track changed is kept, and only when it changes`() = runTest {
        val shown = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
        val before = playing.copy(media = media.copy(uri = "content://audio/0", title = "before.mp3"))

        val back = reducer.reduce(shown, AudioPlayerEvent.OnPlaybackChange(before, direction = -1))
        assertEquals(-1, back.trackDirection)
        // The same track again: not a change.
        assertEquals(-1, reducer.reduce(back, AudioPlayerEvent.OnPlaybackChange(before, direction = 1)).trackDirection)
    }

    @Test
    fun `the lyrics take the screen, and back gives it to the player`() = runTest {
        val shown = AudioPlayerState(uri = media.uri, title = media.title)
        val lyrics = reducer.reduce(shown, AudioPlayerEvent.OnLyricsModeEnter)
        assertTrue(lyrics.isLyricsMode)
        assertFalse(reducer.reduce(lyrics, AudioPlayerEvent.OnLyricsModeExit).isLyricsMode)
    }

    @Test
    fun `the transport buttons leave the player as it is`() = runTest {
        val shown = AudioPlayerState(uri = media.uri, title = media.title)
        listOf(
            AudioPlayerEvent.OnPreviousClick,
            AudioPlayerEvent.OnNextClick,
            AudioPlayerEvent.OnShuffleClick,
            AudioPlayerEvent.OnRepeatClick,
            AudioPlayerEvent.OnBackClick,
        ).forEach { event -> assertSame(shown, reducer.reduce(shown, event), event.toString()) }
    }

    @Test
    fun `a video in the player stops this screen`() = runTest {
        val shown = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnPlaybackChange(playing))
        val video = playing.copy(media = PlaybackMedia("content://video/1", "film.mkv", MediaKind.Video), positionMs = 1)

        val state = reducer.reduce(shown, AudioPlayerEvent.OnPlaybackChange(video))
        assertFalse(state.isPlaying)
        assertEquals(media.uri, state.uri)
        assertEquals(5_000, state.positionMs)
    }

    @Test
    fun `debug info is kept as it comes`() = runTest {
        val info = PlaybackDebugInfo(listOf(PlaybackDebugInfo.Section("Audio", listOf(PlaybackDebugInfo.Row("Decoder", "ffmpeg (ape)")))))
        val state = reducer.reduce(AudioPlayerState(uri = media.uri, title = media.title), AudioPlayerEvent.OnDebugInfoChange(info))
        assertEquals(info, state.debugInfo)
    }

    @Test
    fun `the file's name isn't shown while the tags are read`() = runTest {
        val opened = AudioPlayerState(uri = media.uri, title = "01 - track.mp3")
        val reading = playing.copy(media = media.copy(title = "01 - track.mp3"), isTagsRead = false)

        var state = reducer.reduce(opened, AudioPlayerEvent.OnPlaybackChange(reading))
        assertFalse(state.isTitleKnown)

        state = reducer.reduce(state, AudioPlayerEvent.OnPlaybackChange(playing))
        assertTrue(state.isTitleKnown)
        assertEquals("song.ape", state.title)
        assertEquals("Artist", state.artist)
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
