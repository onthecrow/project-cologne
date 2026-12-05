package com.onthecrow.projectcologne.audiolibrary

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AudioLibraryReducerTest {

    private val reducer = AudioLibraryReducer()
    private val track = AudioItem("content://audio/1", "song.flac", "Artist · 3:20", "Artist")

    @Test
    fun `tracks and permissions are kept as they come`() = runTest {
        var state = reducer.reduce(AudioLibraryState(), AudioLibraryEvent.OnPermissionCheck(granted = true, allFilesAccess = false))
        assertEquals(true, state.permissionGranted)
        assertFalse(state.allFilesAccess)

        state = reducer.reduce(state, AudioLibraryEvent.OnTracksChange(listOf(track)))
        assertEquals(listOf(track), state.tracks)
    }

    @Test
    fun `the permission is asked by itself once, the offer of all files dismissed for good`() = runTest {
        var state = reducer.reduce(AudioLibraryState(), AudioLibraryEvent.OnPermissionAsk)
        assertTrue(state.isPermissionAsked)

        state = reducer.reduce(state, AudioLibraryEvent.OnAllFilesAccessDismiss)
        assertTrue(state.isAllFilesAccessDismissed)
    }
}
