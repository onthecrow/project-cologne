package com.onthecrow.projectcologne.core.playback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MediaRangeTest {

    @Test
    fun `round trip through its address`() {
        val range = MediaRange("content://media/external/audio/media/42", 322_333, 599_733, "Zeig Dich & Radio", "Rammstein", "Ausländer #1")
        assertEquals(range, MediaRange.parse(range.uri))
        assertEquals("content://media/external/audio/media/42", MediaRange.fileUriOf(range.uri))
        assertEquals(277_400L, range.durationMs)
    }

    @Test
    fun `to the end of the file`() {
        val range = MediaRange("file:///music/a.ape", 1_000, null)
        assertEquals(range, MediaRange.parse(range.uri))
        assertNull(range.durationMs)
    }

    @Test
    fun `a whole file is no range`() {
        assertNull(MediaRange.parse("content://media/external/audio/media/42"))
        assertNull(MediaRange.parse("file:///music/a%20b.flac#other"))
        assertEquals("file:///a.flac", MediaRange.fileUriOf("file:///a.flac"))
    }
}
