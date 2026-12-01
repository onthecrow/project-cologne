package com.onthecrow.projectcologne.core.playback

/** One line of a song's text; [startMs] is when it is sung, null when the text has no timing. */
data class LyricsLine(val startMs: Long?, val text: String)

/** A song's text, in the order it is sung, and where it came from (for the screen to credit). */
data class Lyrics(val lines: List<LyricsLine>, val source: String) {
    /** Every line knows when it is sung: the screen can follow along and seek by line. */
    val isSynced: Boolean get() = lines.isNotEmpty() && lines.all { it.startMs != null }
}

/** Finds the text of the song at a local address: in the file, beside it, or online. */
interface LyricsLoader {
    /** [durationMs], when known, tells versions of a song apart online. Null when no text is found. */
    suspend fun load(uri: String, durationMs: Long?): Lyrics?
}

/** Where song texts may come from. */
interface LyricsSettings {
    /** Whether a song with no text of its own may have one looked up online. On by default. */
    val isOnlineLookupEnabled: kotlinx.coroutines.flow.StateFlow<Boolean>

    fun setOnlineLookupEnabled(enabled: Boolean)
}
