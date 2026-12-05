package com.onthecrow.projectcologne.audioplayer.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsWord

/**
 * The line of a song's text shown now: its [text], and a [key] that changes when the line does; its
 * [words], when they are timed, to fill in as they are sung, and where it ends ([endMs]), when known.
 * [isUpcoming]: not sung yet, the singing yet to start; shown as the lyrics show the lines to come.
 */
internal data class CurrentLyric(
    val key: String,
    val text: String,
    val words: List<LyricsWord>? = null,
    val endMs: Long? = null,
    val isUpcoming: Boolean = false,
)

/** What a break in the singing shows. */
internal const val MUSIC_BREAK = "♪"

/** A gap after a line ends, before the next, this long or longer is a break in the singing. */
private const val BREAK_MIN_MS = 4_000L

/**
 * The line being sung at [positionMs], for one line to show at a time. Before the singing starts, the
 * first line; after the last, the last, to the end of the track. Between them the latest one started,
 * or a break ([MUSIC_BREAK]) where the text has an empty line or, when it says where lines end, a long
 * gap. Null for a text that isn't timed: it can't be followed.
 */
internal fun currentLyric(lyrics: Lyrics?, positionMs: Long): CurrentLyric? {
    if (lyrics == null || !lyrics.isSynced) return null
    val lines = lyrics.lines
    val sung = lines.indices.filter { lines[it].text.isNotBlank() }
    if (sung.isEmpty()) return null
    val first = sung.first()
    val last = sung.last()
    val index = lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= positionMs }
    return when {
        // Not started yet: the first line, coming.
        index < first -> line(lyrics, first).copy(isUpcoming = true)
        // Past the last: the last stays, empty lines after it too.
        index >= last -> line(lyrics, last)
        lines[index].text.isBlank() -> CurrentLyric("break:$index", MUSIC_BREAK)
        else -> {
            val line = lines[index]
            val end = line.endMs
            val nextStart = lines[index + 1].startMs
            if (end != null && nextStart != null && positionMs >= end && nextStart - end >= BREAK_MIN_MS) {
                CurrentLyric("break-after:$index", MUSIC_BREAK)
            } else {
                line(lyrics, index)
            }
        }
    }
}

private fun line(lyrics: Lyrics, index: Int): CurrentLyric {
    val line = lyrics.lines[index]
    // With timed words the text stays as it is: their places in it are counted from its start.
    val words = line.words?.takeIf { it.isNotEmpty() }
    return CurrentLyric("line:$index", if (words != null) line.text else line.text.trim(), words, line.endMs)
}
