package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.LyricsLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LrcParserTest {

    @Test
    fun `timed lines in order, tags left out`() {
        val lyrics = LrcParser.parse(
            """
            [ar:Rammstein]
            [ti:Deutschland]
            [01:03.84] Du (du hast)
            [01:06.38]Hast viel geweint
            """.trimIndent(),
            "test",
        )!!
        assertEquals(listOf(LyricsLine(63_840, "Du (du hast)"), LyricsLine(66_380, "Hast viel geweint")), lyrics.lines)
        assertTrue(lyrics.isSynced)
    }

    @Test
    fun `a line sung twice comes twice`() {
        val lyrics = LrcParser.parse("[00:10.00][00:30.00]Chorus\n[00:20.00]Verse", "test")!!
        assertEquals(listOf(10_000L, 20_000L, 30_000L), lyrics.lines.map { it.startMs })
        assertEquals("Chorus", lyrics.lines[2].text)
    }

    @Test
    fun `the offset makes lines come sooner`() {
        val lyrics = LrcParser.parse("[offset:+500]\n[00:10.00]Line", "test")!!
        assertEquals(9_500L, lyrics.lines.single().startMs)
    }

    @Test
    fun `fractions of any length and word times`() {
        val lyrics = LrcParser.parse("[00:01.5]a\n[00:02.250]<00:02.25>b <00:02.80>c", "test")!!
        assertEquals(listOf(LyricsLine(1_500, "a"), LyricsLine(2_250, "b c")), lyrics.lines)
    }

    @Test
    fun `a plain text is untimed`() {
        val lyrics = LrcParser.parse("\nFirst line\n\nSecond line\n", "test")!!
        assertEquals(listOf(LyricsLine(null, "First line"), LyricsLine(null, ""), LyricsLine(null, "Second line")), lyrics.lines)
        assertFalse(lyrics.isSynced)
        assertFalse(LrcParser.isTimed("First line"))
    }

    @Test
    fun `nothing to read`() {
        assertNull(LrcParser.parse("[ar:Someone]\n\n", "test"))
    }
}
