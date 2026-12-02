package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class LyricsVersionsTest {

    private fun lyrics(id: String, vararg lines: String) = Lyrics(lines.mapIndexed { i, text -> LyricsLine(i * 1000L, text) }, "LRCLIB", id)

    @Test
    fun `samples skip the lines most versions share`() {
        val japanese = lyrics("a", "Ah-ah", "La-la", "愛して 愛して", "もっともっと")
        val romaji = lyrics("b", "Ah-ah", "La-la", "aishite aishite", "motto motto")
        val english = lyrics("c", "Ah-ah", "La-la", "Love me, love me", "More and more")
        val all = listOf(japanese, romaji, english)
        assertEquals(listOf("aishite aishite", "motto motto"), sampleLines(romaji, all))
        // Every line common: from the start.
        assertEquals(listOf("Ah-ah", "La-la"), sampleLines(lyrics("d", "Ah-ah", "La-la"), listOf(lyrics("d", "Ah-ah", "La-la"), japanese)))
    }

    @Test
    fun `a failed second look keeps what was found and says why`() = runTest {
        val reducer = LyricsVersionsReducer()
        val found = listOf(lyrics("a", "one"), lyrics("b", "two"))
        var state = LyricsVersionsState(uri = "u", title = "t")
        state = reducer.reduce(state, LyricsVersionsEvent.OnLyricsLoad(LyricsResult(found)))
        assertEquals("a", state.shownId)
        state = reducer.reduce(state, LyricsVersionsEvent.OnLoadStart)
        state = reducer.reduce(state, LyricsVersionsEvent.OnLyricsLoad(LyricsResult(emptyList(), LyricsError.Timeout)))
        assertFalse(state.isLoading)
        assertEquals(found, state.variants)
        assertEquals(LyricsError.Timeout, state.error)
        state = reducer.reduce(state, LyricsVersionsEvent.OnVersionClick("b"))
        assertEquals("b", state.shownId)
        // A choice no longer among them shows the best.
        assertNull(reducer.reduce(state, LyricsVersionsEvent.OnChoiceChange("gone")).variants.firstOrNull { it.id == "gone" })
        assertEquals("a", reducer.reduce(state, LyricsVersionsEvent.OnChoiceChange("gone")).shownId)
    }

    @Test
    fun `durations read as minutes and seconds`() {
        assertEquals("4:18", formatDuration(258_373))
        assertEquals("0:05", formatDuration(4_600))
    }
}
