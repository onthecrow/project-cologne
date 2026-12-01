package com.onthecrow.projectcologne.videoplayer

import kotlin.test.Test
import kotlin.test.assertEquals

class FilmstripOrderTest {

    @Test
    fun `frames come coarse to fine, each once`() {
        assertEquals(listOf(3, 1, 5, 0, 2, 4, 6), VideoPlayerViewModel.coarseToFine(7))
        assertEquals((0 until 20).toList(), VideoPlayerViewModel.coarseToFine(20).sorted())
        assertEquals(listOf(0), VideoPlayerViewModel.coarseToFine(1))
    }
}
