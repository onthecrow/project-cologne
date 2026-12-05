package com.onthecrow.projectcologne.audiolibrary.data

import kotlin.test.Test
import kotlin.test.assertEquals

class CueSheetTest {

    private val sheet = """
        REM COMMENT "Tatman Music TM 050924 8"
        PERFORMER "Rammstein"
        TITLE "Rammstein"
        FILE "Rammstein07.8.ape" WAVE
          TRACK 01 AUDIO
            PERFORMER "Rammstein"
            TITLE "Deutschland"
            INDEX 01 00:00:00
          TRACK 02 AUDIO
            TITLE "Radio"
            INDEX 00 05:20:00
            INDEX 01 05:22:25
          TRACK 03 AUDIO
            TITLE "Ausländer"
            INDEX 01 14:15:44
    """.trimIndent()

    @Test
    fun `album, file and tracks with where each starts`() {
        val cue = CueSheet.parse(sheet)
        assertEquals("Rammstein", cue.title)
        assertEquals("Rammstein", cue.performer)
        assertEquals(listOf("Rammstein07.8.ape"), cue.files.map { it.name })
        val tracks = cue.files.single().tracks
        assertEquals(listOf("Deutschland", "Radio", "Ausländer"), tracks.map { it.title })
        assertEquals(listOf("Rammstein", null, null), tracks.map { it.performer })
        // INDEX 01, not the pause before it; frames are 1/75 s.
        assertEquals(listOf(0L, 322_333L, 855_586L), tracks.map { it.startMs })
    }

    @Test
    fun `utf-8, with a byte order mark or not, and the old Cyrillic code page`() {
        val text = "TITLE \"Кино\"\nFILE \"a.flac\" WAVE\n  TRACK 01 AUDIO\n    TITLE \"Группа крови\"\n    INDEX 01 00:00:00\n"
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        assertEquals("Кино", CueSheet.parse(text.toByteArray()).title)
        assertEquals("Кино", CueSheet.parse(bom + text.toByteArray()).title)
        assertEquals("Группа крови", CueSheet.parse(text.toByteArray(charset("windows-1251"))).files.single().tracks.single().title)
    }

    @Test
    fun `a name without quotes and a sheet of a file per track`() {
        val cue = CueSheet.parse("FILE 01 Intro.flac WAVE\nTRACK 01 AUDIO\nINDEX 01 00:00:00\nFILE 02.flac WAVE\nTRACK 02 AUDIO\nINDEX 01 00:00:00\n")
        assertEquals(listOf("01 Intro.flac", "02.flac"), cue.files.map { it.name })
        assertEquals(listOf(1, 1), cue.files.map { it.tracks.size })
    }
}
