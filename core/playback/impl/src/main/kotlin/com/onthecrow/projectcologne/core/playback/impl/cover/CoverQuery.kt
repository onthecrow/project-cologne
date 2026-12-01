package com.onthecrow.projectcologne.core.playback.impl.cover

import java.text.Normalizer

/** What to look a cover up by. */
internal data class CoverQuery(val artist: String, val title: String, val album: String? = null) {

    /** The same for any spelling of the same track: the cache's key. */
    val key: String get() = "${normalize(artist)}|${normalize(title)}"

    companion object {
        /**
         * From the tags, else from a file name like `Artist - Title (site.com).mp3`, the way downloaded
         * tracks are named. Null when there is no artist or no title to go by.
         */
        fun of(title: String?, artist: String?, album: String?, fileName: String?): CoverQuery? {
            if (!title.isNullOrBlank() && !artist.isNullOrBlank()) return CoverQuery(artist.trim(), title.trim(), album?.trim())
            val stem = fileName?.substringBeforeLast('.')?.let(::withoutBrackets)?.trim() ?: return null
            val parts = stem.split(" - ", " – ", " — ", limit = 2).map(String::trim)
            if (parts.size != 2 || parts.any(String::isEmpty)) return null
            return CoverQuery(artist = artist?.takeIf(String::isNotBlank) ?: parts[0], title = title?.takeIf(String::isNotBlank) ?: parts[1], album = album)
        }
    }
}

/** One song a search found. */
internal data class SongResult(val artist: String, val title: String, val album: String?, val artworkUrl: String)

/**
 * The result that is the track asked for: the same artist and title, as far as spelling, case, accents,
 * "feat." and remaster notes go. Of those, one from the album asked for, else the first, which the search
 * ranks best. Null when none is the track: a wrong cover is worse than none.
 */
internal fun bestMatch(query: CoverQuery, results: List<SongResult>): SongResult? {
    val artist = normalize(query.artist)
    val title = normalize(query.title)
    val album = query.album?.let(::normalize)?.takeIf(String::isNotEmpty)
    val matches = results.filter { result ->
        similar(normalize(result.artist), artist) && similar(normalize(result.title), title)
    }
    return album?.let { wanted -> matches.firstOrNull { it.album != null && similar(normalize(it.album), wanted) } }
        ?: matches.firstOrNull()
}

/** One contains the other, as "rammstein" and "rammstein & ..."; empty matches nothing. */
private fun similar(a: String, b: String): Boolean = a.isNotEmpty() && b.isNotEmpty() && (a == b || a.contains(b) || b.contains(a))

/** Lower case, no accents, no bracketed notes, letters and digits only, single spaces. */
internal fun normalize(text: String): String {
    val plain = Normalizer.normalize(withoutBrackets(text), Normalizer.Form.NFD).replace(MARKS, "")
    return plain.lowercase()
        .replace(FEATURING, " ")
        .replace(NOT_WORD, " ")
        .trim()
        .replace(SPACES, " ")
}

private fun withoutBrackets(text: String): String = text.replace(BRACKETS, " ")

private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")
private val MARKS = Regex("""\p{Mn}+""")
private val FEATURING = Regex("""\s(feat\.?|ft\.?|featuring)\s.*$""")
private val NOT_WORD = Regex("""[^\p{L}\p{N}]+""")
private val SPACES = Regex("""\s+""")
