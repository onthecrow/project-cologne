package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine

/**
 * Reads LRC, the text format of timed lyrics: `[mm:ss.xx]line`, several times before a line it is sung
 * at more than once, `[offset:±ms]` shifting them all, `[ar:…]`-like tags, and the word times of
 * enhanced LRC (`<mm:ss.xx>word`), which are dropped. Text with no times at all comes back untimed, line by
 * line, so a plain text in a tag reads the same way.
 */
internal object LrcParser {

    fun parse(text: String, source: String): Lyrics? {
        var offsetMs = 0L
        val timed = mutableListOf<Pair<Long, String>>()
        val plain = mutableListOf<String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            OFFSET.matchEntire(line)?.let { match ->
                offsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@let
            }
            if (OFFSET.matches(line) || TAG.matches(line)) continue
            var rest = line
            val times = mutableListOf<Long>()
            while (true) {
                val match = TIME.find(rest) ?: break
                if (match.range.first != 0) break
                times += timeMs(match)
                rest = rest.substring(match.range.last + 1)
            }
            val words = rest.replace(WORD_TIME, "").replace(SPACES, " ").trim()
            if (times.isEmpty()) plain += words else times.forEach { timed += it to words }
        }
        if (timed.isNotEmpty()) {
            // A positive offset makes the text come sooner.
            val lines = timed.sortedBy { it.first }.map { (time, words) -> LyricsLine((time - offsetMs).coerceAtLeast(0), words) }
            // Empty timed lines mark pauses; one at the start says nothing.
            return Lyrics(lines.dropWhile { it.text.isEmpty() }, source).takeIf { it.lines.isNotEmpty() }
        }
        val lines = plain.dropWhile(String::isEmpty).dropLastWhile(String::isEmpty).map { LyricsLine(null, it) }
        return if (lines.any { it.text.isNotEmpty() }) Lyrics(lines, source) else null
    }

    /** Whether [text] has line times, as against a plain text. */
    fun isTimed(text: String): Boolean = text.lineSequence().any { TIME.find(it.trim())?.range?.first == 0 }

    private fun timeMs(match: MatchResult): Long {
        val minutes = match.groupValues[1].toLong()
        val seconds = match.groupValues[2].toLong()
        val fraction = match.groupValues[3]
        // .x is tenths, .xx hundredths, .xxx thousandths.
        val fractionMs = if (fraction.isEmpty()) 0 else fraction.padEnd(3, '0').take(3).toLong()
        return (minutes * 60 + seconds) * 1000 + fractionMs
    }

    private val TIME = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TIME = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""\[[a-zA-Z#]+:[^]]*]""")
    private val SPACES = Regex("""\s+""")
}
