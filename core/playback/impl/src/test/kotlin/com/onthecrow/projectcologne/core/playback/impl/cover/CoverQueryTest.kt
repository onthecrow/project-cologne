package com.onthecrow.projectcologne.core.playback.impl.cover

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CoverQueryTest {

    private fun song(artist: String, title: String, album: String? = null) = SongResult(artist, title, album, "https://art/$artist/$title/$album")

    @Test
    fun `tags come first`() {
        assertEquals(
            CoverQuery("Rammstein", "DEUTSCHLAND", null),
            CoverQuery.of(title = "DEUTSCHLAND", artist = "Rammstein", album = null, fileName = "whatever - else.mp3"),
        )
    }

    @Test
    fun `a downloaded file's name gives artist and title`() {
        assertEquals(
            CoverQuery("Rammstein", "Deutschland"),
            CoverQuery.of(title = null, artist = null, album = null, fileName = "Rammstein - Deutschland (hitmos.fm).mp3"),
        )
    }

    @Test
    fun `a name without artist gives nothing to look up`() {
        assertNull(CoverQuery.of(title = null, artist = null, album = null, fileName = "track01.flac"))
    }

    @Test
    fun `spelling, case, accents and notes don't matter`() {
        assertEquals("motorhead ace of spades", normalize("Motörhead — Ace of Spades (2005 Remaster) [Live]"))
        assertEquals("song", normalize("Song feat. Somebody"))
    }

    @Test
    fun `the album asked for wins`() {
        val query = CoverQuery("Rammstein", "Deutschland", album = "Rammstein")
        val results = listOf(song("Rammstein", "Deutschland", "Deutschland - Single"), song("Rammstein", "DEUTSCHLAND", "RAMMSTEIN"))
        assertEquals(results[1], bestMatch(query, results))
    }

    @Test
    fun `without an album the first match wins`() {
        val query = CoverQuery("Rammstein", "Deutschland")
        val results = listOf(song("Rammstein", "Deutschland (Remix)", "Remixes"), song("Rammstein", "Deutschland", "Rammstein"))
        assertEquals(results[0], bestMatch(query, results))
    }

    @Test
    fun `another artist's song of that name is no match`() {
        val query = CoverQuery("Rammstein", "Deutschland")
        assertNull(bestMatch(query, listOf(song("Die Prinzen", "Deutschland"))))
    }
}
