package com.onthecrow.projectcologne.audioplayer.lyrics

import androidx.annotation.StringRes
import com.onthecrow.projectcologne.audioplayer.ui.R
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError

/**
 * What a song's text is written in, as far as it tells one of its texts from another: the script, and for
 * Latin letters whether they spell Japanese (romaji) or English, a translation as often as not.
 */
internal enum class LyricsScript(@StringRes val label: Int) {
    Japanese(R.string.audioplayer_script_japanese),
    Chinese(R.string.audioplayer_script_chinese),
    Korean(R.string.audioplayer_script_korean),
    Cyrillic(R.string.audioplayer_script_cyrillic),
    Romaji(R.string.audioplayer_script_romaji),
    English(R.string.audioplayer_script_english),
    Latin(R.string.audioplayer_script_latin),
    Other(R.string.audioplayer_script_other),
    ;

    companion object {
        /** The script most of [lyrics]' letters are in; any kana makes Japanese, its kanji being Han too. */
        fun of(lyrics: Lyrics): LyricsScript {
            val counts = mutableMapOf<Character.UnicodeScript, Int>()
            lyrics.lines.forEach { line ->
                var index = 0
                while (index < line.text.length) {
                    val point = line.text.codePointAt(index)
                    if (Character.isLetter(point)) {
                        val script = Character.UnicodeScript.of(point)
                        counts[script] = (counts[script] ?: 0) + 1
                    }
                    index += Character.charCount(point)
                }
            }
            if ((counts[Character.UnicodeScript.HIRAGANA] ?: 0) + (counts[Character.UnicodeScript.KATAKANA] ?: 0) > 0) return Japanese
            return when (counts.maxByOrNull { it.value }?.key) {
                Character.UnicodeScript.HAN -> Chinese
                Character.UnicodeScript.HANGUL -> Korean
                Character.UnicodeScript.CYRILLIC -> Cyrillic
                Character.UnicodeScript.LATIN -> latin(lyrics)
                else -> Other
            }
        }

        /**
         * English is full of short words like "the", "you", "and"; romaji words end in a vowel or "n" nearly
         * always, as Japanese syllables do. Neither clearly: just Latin.
         */
        private fun latin(lyrics: Lyrics): LyricsScript {
            val words = lyrics.lines.flatMap { line -> WORD.findAll(line.text.lowercase()).map { it.value }.toList() }
            if (words.size < MIN_WORDS) return Latin
            val english = words.count { it in ENGLISH_WORDS }.toFloat() / words.size
            val syllabic = words.count { it.last() in ROMAJI_ENDINGS }.toFloat() / words.size
            return when {
                english >= MIN_ENGLISH_SHARE -> English
                syllabic >= MIN_ROMAJI_SHARE -> Romaji
                else -> Latin
            }
        }

        private val WORD = Regex("""[\p{L}']+""")
        private val ENGLISH_WORDS = setOf(
            "the", "you", "i", "and", "to", "me", "my", "it", "that", "a", "is", "in", "of", "be", "don't", "i'm",
            "your", "what", "can", "just", "all", "so", "love", "for", "this", "with", "not", "but",
        )
        private const val ROMAJI_ENDINGS = "aeiounāīūēōâîûêô"
        private const val MIN_WORDS = 20
        private const val MIN_ENGLISH_SHARE = 0.15f
        private const val MIN_ROMAJI_SHARE = 0.85f
    }
}

/** How closely a text follows the song. */
@StringRes
internal fun Lyrics.timingLabel(): Int = when {
    isWordSynced -> R.string.audioplayer_timing_words
    isSynced -> R.string.audioplayer_timing_lines
    else -> R.string.audioplayer_timing_none
}

/** What went wrong online, for the screen. */
@StringRes
internal fun LyricsError.message(): Int = when (this) {
    LyricsError.NoConnection -> R.string.audioplayer_lyrics_error_connection
    LyricsError.Timeout -> R.string.audioplayer_lyrics_error_timeout
    LyricsError.RateLimited -> R.string.audioplayer_lyrics_error_busy
    LyricsError.ServiceError -> R.string.audioplayer_lyrics_error_service
}

/**
 * Up to [count] lines of [lyrics] to recognise it by among [all]: from the first line most of the others
 * don't have, since texts of one song often open alike ("Ah-ah, la-la"); from its first line with words
 * when every line is common.
 */
internal fun sampleLines(lyrics: Lyrics, all: List<Lyrics>, count: Int = 2): List<String> {
    fun key(text: String) = text.filter(Char::isLetterOrDigit).lowercase()
    val worded = lyrics.lines.map { it.text.trim() }.filter { key(it).isNotEmpty() }
    val others = all.filter { it.id != lyrics.id }.map { other -> other.lines.mapTo(HashSet()) { key(it.text) } }
    val start = worded.indexOfFirst { line -> others.count { key(line) in it } * 2 < others.size }.coerceAtLeast(0)
    return worded.drop(start).take(count)
}

/** [ms] as "4:18". */
internal fun formatDuration(ms: Long): String {
    val seconds = (ms + 500) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
