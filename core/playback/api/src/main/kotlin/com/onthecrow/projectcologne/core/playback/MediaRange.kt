package com.onthecrow.projectcologne.core.playback

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * A track that is a stretch of a file: a track of a CUE sheet over an album image. Its address is the
 * file's with a fragment of its own, `#cue&start=…&end=…&title=…`: wherever addresses are keys it is told
 * apart from the file and from the album's other tracks, and it carries what the sheet says of it, the
 * file having no tags of the track.
 */
data class MediaRange(
    val fileUri: String,
    val startMs: Long,
    /** Null: to the end of the file. */
    val endMs: Long?,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
) {
    val uri: String
        get() = buildString {
            append(fileUri).append('#').append(MARK)
            append("&start=").append(startMs)
            endMs?.let { append("&end=").append(it) }
            title?.let { append("&title=").append(encode(it)) }
            artist?.let { append("&artist=").append(encode(it)) }
            album?.let { append("&album=").append(encode(it)) }
        }

    /** Null when it runs to the end of a file of unknown length. */
    val durationMs: Long? get() = endMs?.minus(startMs)

    companion object {
        private const val MARK = "cue"

        /** The range [uri] is the address of; null for a whole file. */
        fun parse(uri: String): MediaRange? {
            val hash = uri.lastIndexOf('#')
            if (hash < 0) return null
            val parts = uri.substring(hash + 1).split('&')
            if (parts.firstOrNull() != MARK) return null
            val values = parts.drop(1).associate { it.substringBefore('=') to decode(it.substringAfter('=', "")) }
            return MediaRange(
                fileUri = uri.substring(0, hash),
                startMs = values["start"]?.toLongOrNull() ?: return null,
                endMs = values["end"]?.toLongOrNull(),
                title = values["title"],
                artist = values["artist"],
                album = values["album"],
            )
        }

        /** The file [uri] plays from: itself, or the file of its range. */
        fun fileUriOf(uri: String): String = parse(uri)?.fileUri ?: uri

        private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")

        private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8)
    }
}
