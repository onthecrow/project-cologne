package com.onthecrow.projectcologne.core.playback.impl.lyrics

import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsWord

/**
 * Reads LRCLIB's `lyricsfile`: YAML with each line's text, start and end, and for some songs each word's
 * start. Only the `lines` list of it is read, and only the plain form LRCLIB writes, line by line:
 *
 * ```
 * lines:
 * - text: Du (du hast)
 *   start_ms: 63960
 *   end_ms: 66010
 *   words:
 *   - text: 'Du '
 *     start_ms: 63960
 * ```
 * The list may also be indented under `lines:`, as some uploads have it. Null when there are no timed
 * lines in it.
 */
internal object LyricsFileParser {

    fun parse(text: String, source: String): Lyrics? {
        val lines = mutableListOf<LyricsLine>()
        var inLines = false
        var line: LineBuilder? = null
        var word: WordBuilder? = null

        fun closeWord() {
            word?.let { built -> built.startMs?.let { start -> line?.words?.add(LyricsWord(start, built.text)) } }
            word = null
        }
        fun closeLine() {
            closeWord()
            line?.build()?.let(lines::add)
            line = null
        }

        // The list may sit at any depth under `lines:`; its items' own keys are two deeper, their words deeper still.
        var lineIndent = -1
        for (raw in text.lineSequence()) {
            if (raw.isBlank()) continue
            val indent = raw.length - raw.trimStart().length
            val content = raw.trim()
            val isItem = content.startsWith("- ")
            if (indent == 0 && !isItem) {
                // A top-level key: `lines:` opens the list, any other ends it.
                closeLine()
                inLines = content == "lines:"
                lineIndent = -1
                continue
            }
            if (!inLines) continue
            if (lineIndent < 0 && isItem) lineIndent = indent
            when {
                isItem && indent == lineIndent -> {
                    closeLine()
                    line = LineBuilder().also { it.set(content.removePrefix("- ")) }
                }
                isItem && indent > lineIndent -> {
                    closeWord()
                    word = WordBuilder().also { it.set(content.removePrefix("- ")) }
                }
                indent == lineIndent + 2 -> {
                    closeWord()
                    line?.set(content)
                }
                indent > lineIndent + 2 -> word?.set(content)
            }
        }
        closeLine()
        return lines.takeIf { it.isNotEmpty() }?.let { Lyrics(it, source) }
    }

    private class LineBuilder {
        var text: String? = null
        var startMs: Long? = null
        var endMs: Long? = null
        var words: MutableList<LyricsWord>? = null

        fun set(entry: String) {
            val (key, value) = entry.split(":", limit = 2).map(String::trim).takeIf { it.size == 2 } ?: return
            when (key) {
                "text" -> text = unquote(value)
                "start_ms" -> startMs = value.toLongOrNull()
                "end_ms" -> endMs = value.toLongOrNull()
                "words" -> words = mutableListOf()
            }
        }

        fun build(): LyricsLine? {
            val start = startMs ?: return null
            val timedWords = words?.takeIf { it.isNotEmpty() }?.sortedBy { it.startMs }
            // The words make up the text exactly, so the screen can tell where each one is.
            val lineText = timedWords?.joinToString("") { it.text }?.trimEnd() ?: text?.trim() ?: return null
            return LyricsLine(start, lineText, endMs, timedWords?.let(::spaced))
        }

        /** The words as they read, each with one space after it but the last. */
        private fun spaced(words: List<LyricsWord>): List<LyricsWord> = words.mapIndexed { index, word ->
            val trimmed = word.text.trim()
            val spaceAfter = index < words.lastIndex && word.text.endsWith(" ")
            word.copy(text = if (spaceAfter) "$trimmed " else trimmed)
        }
    }

    private class WordBuilder {
        var text: String = ""
        var startMs: Long? = null

        fun set(entry: String) {
            val (key, value) = entry.split(":", limit = 2).map(String::trim).takeIf { it.size == 2 } ?: return
            when (key) {
                "text" -> text = unquote(value)
                "start_ms" -> startMs = value.toLongOrNull()
            }
        }
    }

    /** A YAML scalar: `'it''s'`, `"say \"hi\""` or bare. */
    private fun unquote(value: String): String = when {
        value.length >= 2 && value.startsWith("'") && value.endsWith("'") -> value.substring(1, value.length - 1).replace("''", "'")
        value.length >= 2 && value.startsWith("\"") && value.endsWith("\"") ->
            value.substring(1, value.length - 1).replace("\\\"", "\"").replace("\\\\", "\\")
        else -> value
    }
}
