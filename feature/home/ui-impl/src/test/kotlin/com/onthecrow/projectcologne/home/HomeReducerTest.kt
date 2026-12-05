package com.onthecrow.projectcologne.home

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeReducerTest {

    private val reducer = HomeReducer()

    @Test
    fun `the first section is shown at first, the one tapped after`() = runTest {
        assertEquals(HomeTab.Video, HomeState().tab)
        assertEquals(HomeTab.Playlists, reducer.reduce(HomeState(), HomeEvent.OnTabSelect(HomeTab.Playlists)).tab)
    }
}
