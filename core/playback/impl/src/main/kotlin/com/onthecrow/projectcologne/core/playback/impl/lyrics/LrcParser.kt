package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord

/**
 * Reads LRC, the text format of timed lyrics: `[mm:ss.xx]line`, several times before a line it is sung
 * at more than once, `[offset:±ms]` shifting them all, `[ar:…]`-like tags, and the word times of
 * enhanced LRC (`[mm:ss.xx]<mm:ss.xx>word <mm:ss.xx>word`). Text with no times at all comes back untimed,
 * line by line, so a plain text in a tag reads the same way.
 */
internal object LrcParser {

    fun parse(text: String, source: String): Lyrics? {
        var offsetMs = 0L
        val timed = mutableListOf<LyricsLine>()
        val plain = mutableListOf<String>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            val offset = OFFSET.matchEntire(line)
            if (offset != null) {
                offsetMs = offset.groupValues[1].toLongOrNull() ?: 0L
                continue
            }
            if (TAG.matches(line)) continue
            var rest = line
            val times = mutableListOf<Long>()
            while (true) {
                val match = TIME.find(rest) ?: break
                if (match.range.first != 0) break
                times += timeMs(match.groupValues)
                rest = rest.substring(match.range.last + 1)
            }
            if (times.isEmpty()) {
                plain += rest.replace(WORD_TIME, "").replace(SPACES, " ").trim()
                continue
            }
            val words = words(rest, times.first())
            val lineText = words?.joinToString("") { it.text }?.trimEnd() ?: rest.replace(SPACES, " ").trim()
            // A line sung again is sung word for word as the first time, only later.
            for (time in times) {
                val shift = time - times.first()
                timed += LyricsLine(time, lineText, words = words?.map { it.copy(startMs = it.startMs + shift) })
            }
        }
        if (timed.isNotEmpty()) {
            // A positive offset makes the text come sooner.
            val lines = timed.sortedBy { it.startMs }.map { line ->
                line.copy(
                    startMs = (line.startMs!! - offsetMs).coerceAtLeast(0),
                    words = line.words?.map { it.copy(startMs = (it.startMs - offsetMs).coerceAtLeast(0)) },
                )
            }
            // Empty timed lines mark pauses; one at the start says nothing.
            return Lyrics(lines.dropWhile { it.text.isEmpty() }, source).takeIf { it.lines.isNotEmpty() }
        }
        val lines = plain.dropWhile(String::isEmpty).dropLastWhile(String::isEmpty).map { LyricsLine(null, it) }
        return if (lines.any { it.text.isNotEmpty() }) Lyrics(lines, source) else null
    }

    /** Whether [text] has line times, as against a plain text. */
    fun isTimed(text: String): Boolean = text.lineSequence().any { TIME.find(it.trim())?.range?.first == 0 }

    /**
     * The timed words of a line's [text] after its time; null when its words aren't timed. A word before
     * the first word time starts with the line. Each word keeps the one space after it.
     */
    private fun words(text: String, lineStartMs: Long): List<LyricsWord>? {
        val marks = WORD_TIME.findAll(text).toList()
        if (marks.isEmpty()) return null
        val words = mutableListOf<LyricsWord>()
        fun add(startMs: Long, raw: String) {
            val word = raw.replace(SPACES, " ").trimStart()
            if (word.isNotBlank()) words += LyricsWord(startMs, word)
        }
        add(lineStartMs, text.substring(0, marks.first().range.first))
        marks.forEachIndexed { index, mark ->
            val end = marks.getOrNull(index + 1)?.range?.first ?: text.length
            add(timeMs(mark.groupValues), text.substring(mark.range.last + 1, end))
        }
        if (words.isEmpty()) return null
        // The space between words belongs to the word before; the last needs none.
        return words.mapIndexed { index, word ->
            val trimmed = word.text.trimEnd()
            word.copy(text = if (index < words.lastIndex) "$trimmed " else trimmed)
        }
    }

    private fun timeMs(groups: List<String>): Long {
        val minutes = groups[1].toLong()
        val seconds = groups[2].toLong()
        val fraction = groups[3]
        // .x is tenths, .xx hundredths, .xxx thousandths.
        val fractionMs = if (fraction.isEmpty()) 0 else fraction.padEnd(3, '0').take(3).toLong()
        return (minutes * 60 + seconds) * 1000 + fractionMs
    }

    private val TIME = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val WORD_TIME = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val OFFSET = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val TAG = Regex("""\[[a-zA-Z#]+:[^]]*]""")
    private val SPACES = Regex("""\s+""")
}
