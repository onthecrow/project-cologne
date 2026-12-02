package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsVariantsTest {

    private fun lyrics(id: String, vararg lines: String, timed: Boolean = true) =
        Lyrics(lines.mapIndexed { index, text -> LyricsLine(if (timed) index * 1000L else null, text) }, "LRCLIB", id)

    @Test
    fun `the same words differently spaced, cased or timed are one text`() {
        val first = lyrics("a", "Ah-ah, la-la", "愛して 愛して")
        val sameWords = lyrics("b", "ah ah la la", "愛して愛して", timed = false)
        val romaji = lyrics("c", "Ah-ah, la-la", "aishite aishite")
        assertEquals(listOf("a", "c"), listOf(first, sameWords, romaji).distinctWording().map { it.id })
    }
}
