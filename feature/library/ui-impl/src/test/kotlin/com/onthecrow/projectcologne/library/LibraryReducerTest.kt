package com.onthecrow.projectcologne.library

import com.onthecrow.projectcologne.library.domain.model.MediaType
import com.onthecrow.projectcologne.library.model.LibraryItem
import com.onthecrow.projectcologne.library.model.NowPlaying
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class LibraryReducerTest {

    private val reducer = LibraryReducer()
    private val video = LibraryItem("content://video/1", "film.mkv", "1:30:00", MediaType.Video, null)
    private val audio = LibraryItem("content://audio/1", "song.flac", "Artist · 3:20", MediaType.Audio, "Artist")

    @Test
    fun `files land in the list of their type`() = runTest {
        var state = reducer.reduce(LibraryState(), LibraryEvent.OnFilesChange(MediaType.Video, listOf(video)))
        assertEquals(listOf(video), state.videos)
        assertNull(state.audios)

        state = reducer.reduce(state, LibraryEvent.OnFilesChange(MediaType.Audio, listOf(audio)))
        assertEquals(listOf(video), state.videos)
        assertEquals(listOf(audio), state.audios)
    }

    @Test
    fun `the selected tab picks the shown list`() = runTest {
        val loaded = LibraryState(videos = listOf(video), audios = listOf(audio))
        assertEquals(listOf(video), loaded.selectedItems)

        val state = reducer.reduce(loaded, LibraryEvent.OnTabSelect(MediaType.Audio))
        assertEquals(listOf(audio), state.selectedItems)
    }

    @Test
    fun `now playing follows the player`() = runTest {
        val nowPlaying = NowPlaying(audio.uri, audio.name, audio.artist, isPlaying = true)
        var state = reducer.reduce(LibraryState(), LibraryEvent.OnNowPlayingChange(nowPlaying))
        assertEquals(nowPlaying, state.nowPlaying)

        state = reducer.reduce(state, LibraryEvent.OnNowPlayingChange(null))
        assertNull(state.nowPlaying)
    }

    @Test
    fun `a click changes nothing by itself`() = runTest {
        val state = LibraryState(permissionGranted = true, videos = listOf(video))
        assertSame(state, reducer.reduce(state, LibraryEvent.OnFileClick(video)))
        assertSame(state, reducer.reduce(state, LibraryEvent.OnOpenFileClick))
    }
}
