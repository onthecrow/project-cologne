package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import kotlin.test.Test
import kotlin.test.assertEquals

class LyricsScriptTest {

    private fun of(vararg lines: String) = LyricsScript.of(Lyrics(lines.map { LyricsLine(null, it) }, "Test"))

    @Test
    fun `kana make Japanese, even among kanji`() {
        assertEquals(LyricsScript.Japanese, of("愛して 愛して 愛して", "もっともっと"))
    }

    @Test
    fun `romaji and English are told apart`() {
        val romaji = of(
            "haruka tooi tooi mukashi makareta kubiwa",
            "hito ga hoshii hito ga hoshii to sakebu noroi no kubiwa",
            "okoranaide misutenaide doko mo ikanaide nee",
        )
        val english = of(
            "I want you to stay with me and love me",
            "Don't you leave me in the dark, it is all I have",
            "So tell me that you can, just for this night",
        )
        assertEquals(LyricsScript.Romaji, romaji)
        assertEquals(LyricsScript.English, english)
    }

    @Test
    fun `Cyrillic is Cyrillic`() {
        assertEquals(LyricsScript.Cyrillic, of("Люби меня, люби"))
    }
}
