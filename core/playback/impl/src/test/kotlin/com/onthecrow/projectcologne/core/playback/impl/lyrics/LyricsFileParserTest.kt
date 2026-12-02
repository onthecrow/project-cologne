package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsFileParserTest {

    private val file = """
        version: '1.0'
        metadata:
          title: Deutschland
          artist: Rammstein
          duration_ms: 322000
        lines:
        - text: Du (du hast)
          start_ms: 63960
          end_ms: 66010
          words:
          - text: 'Du '
            start_ms: 63960
          - text: '(du '
            start_ms: 64795
          - text: hast)
            start_ms: 65023
        - text: 'It''s: quoted'
          start_ms: 66380
          end_ms: 70000
        plain: |-
          Du (du hast)
          It's: quoted
    """.trimIndent()

    @Test
    fun `lines with their words and ends`() {
        val lyrics = LyricsFileParser.parse(file, "LRCLIB")!!
        assertEquals(
            LyricsLine(
                startMs = 63_960,
                text = "Du (du hast)",
                endMs = 66_010,
                words = listOf(LyricsWord(63_960, "Du "), LyricsWord(64_795, "(du "), LyricsWord(65_023, "hast)")),
            ),
            lyrics.lines[0],
        )
        assertTrue(lyrics.isWordSynced)
    }

    @Test
    fun `a line without words, quotes undone, the plain text left out`() {
        val lyrics = LyricsFileParser.parse(file, "LRCLIB")!!
        assertEquals(LyricsLine(66_380, "It's: quoted", 70_000), lyrics.lines[1])
        assertEquals(2, lyrics.lines.size)
    }

    @Test
    fun `lines only`() {
        val lyrics = LyricsFileParser.parse("lines:\n- text: a\n  start_ms: 1000\n  end_ms: 2000\n", "LRCLIB")!!
        assertTrue(lyrics.isSynced)
        assertFalse(lyrics.isWordSynced)
    }

    @Test
    fun `no lines`() {
        assertNull(LyricsFileParser.parse("version: '1.0'\nplain: |-\n  a\n", "LRCLIB"))
    }

    @Test
    fun `the list indented under lines reads the same`() {
        val indented = """
            lines:
              - text: Ah-ah
                words:
                  - text: Ah-
                    start_ms: 6069
                  - text: ah
                    start_ms: 6678
                start_ms: 6069
                end_ms: 12849
              - text: La-la
                start_ms: 12849
        """.trimIndent()
        val lyrics = LyricsFileParser.parse(indented, "LRCLIB")!!
        assertEquals(
            listOf(
                LyricsLine(6069, "Ah-ah", 12849, listOf(LyricsWord(6069, "Ah-"), LyricsWord(6678, "ah"))),
                LyricsLine(12849, "La-la"),
            ),
            lyrics.lines,
        )
    }
}
