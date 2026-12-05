package com.onthecrow.projectcologne.videolibrary

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VideoLibraryReducerTest {

    private val reducer = VideoLibraryReducer()
    private val video = VideoItem("content://video/1", "film.mkv", "1:30:00")

    @Test
    fun `videos and the permission are kept as they come`() = runTest {
        var state = reducer.reduce(VideoLibraryState(), VideoLibraryEvent.OnPermissionCheck(granted = true))
        assertEquals(true, state.permissionGranted)

        state = reducer.reduce(state, VideoLibraryEvent.OnVideosChange(listOf(video)))
        assertEquals(listOf(video), state.videos)
    }

    @Test
    fun `the permission is asked by itself once`() = runTest {
        assertTrue(reducer.reduce(VideoLibraryState(), VideoLibraryEvent.OnPermissionAsk).isPermissionAsked)
    }
}
