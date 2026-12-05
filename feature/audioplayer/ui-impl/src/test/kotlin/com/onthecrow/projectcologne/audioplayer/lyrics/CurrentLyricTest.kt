package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CurrentLyricTest {

    private val song = Lyrics(
        lines = listOf(
            LyricsLine(10_000, "First"),
            LyricsLine(14_000, "Second", endMs = 17_000),
            LyricsLine(30_000, ""),
            LyricsLine(40_000, "After the break"),
            LyricsLine(44_000, "Last"),
            LyricsLine(50_000, ""),
        ),
        source = "test",
    )

    private fun at(ms: Long) = currentLyric(song, ms)?.text

    @Test
    fun `the first line before the singing starts`() {
        assertEquals("First", at(0))
        assertEquals(true, currentLyric(song, 0)?.isUpcoming)
        assertEquals("First", at(10_000))
        assertEquals(false, currentLyric(song, 10_000)?.isUpcoming)
    }

    @Test
    fun `the line started latest`() {
        assertEquals("First", at(13_999))
        assertEquals("Second", at(14_000))
        assertEquals("Second", at(16_000))
    }

    @Test
    fun `a break where a line ends long before the next, and on an empty line`() {
        assertEquals(MUSIC_BREAK, at(20_000))
        assertEquals(MUSIC_BREAK, at(35_000))
        assertEquals("After the break", at(40_000))
    }

    @Test
    fun `the last line to the end, past an empty one after it`() {
        assertEquals("Last", at(45_000))
        assertEquals("Last", at(60_000))
    }

    @Test
    fun `the key changes with the line, not as it plays on`() {
        assertEquals(currentLyric(song, 14_000)?.key, currentLyric(song, 16_000)?.key)
        assertEquals(false, currentLyric(song, 16_000)?.key == currentLyric(song, 20_000)?.key)
    }

    @Test
    fun `timed words come with their line, its text as it is`() {
        val words = listOf(LyricsWord(1_000, "Du "), LyricsWord(1_500, "hast"))
        val sung = Lyrics(listOf(LyricsLine(1_000, "Du hast", endMs = 2_000, words = words)), source = "test")
        val current = currentLyric(sung, 1_200)
        assertEquals(words, current?.words)
        assertEquals("Du hast", current?.text)
        assertEquals(2_000L, current?.endMs)
    }

    @Test
    fun `nothing for a text that isn't timed`() {
        assertNull(currentLyric(Lyrics(listOf(LyricsLine(null, "Plain")), source = "test"), 0))
        assertNull(currentLyric(null, 0))
    }
}
