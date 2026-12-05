package com.onthecrow.projectcologne.audioplayer.miniplayer

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MiniPlayerReducerTest {

    private val reducer = MiniPlayerReducer()
    private val nowPlaying = NowPlaying("content://audio/1", "song.flac", "Artist", isPlaying = true, positionMs = 10_000)

    @Test
    fun `now playing follows the player`() = runTest {
        var state = reducer.reduce(MiniPlayerState(), MiniPlayerEvent.OnNowPlayingChange(nowPlaying))
        assertEquals(nowPlaying, state.nowPlaying)

        state = reducer.reduce(state, MiniPlayerEvent.OnNowPlayingChange(null))
        assertNull(state.nowPlaying)
    }

    @Test
    fun `a drag is shown where it is, and where it was let go until the player reports`() = runTest {
        var state = reducer.reduce(MiniPlayerState(nowPlaying = nowPlaying), MiniPlayerEvent.OnSeek(60_000))
        assertEquals(60_000, state.seekPositionMs)

        state = reducer.reduce(state, MiniPlayerEvent.OnSeekFinish(70_000))
        assertNull(state.seekPositionMs)
        assertEquals(70_000, state.nowPlaying?.positionMs)
    }
}
