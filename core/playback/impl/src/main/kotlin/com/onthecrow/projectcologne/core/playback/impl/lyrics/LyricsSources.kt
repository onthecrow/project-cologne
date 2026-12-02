package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverQuery
import com.onthecrow.projectcologne.core.playback.impl.cover.SongResult
import com.onthecrow.projectcologne.core.playback.impl.cover.bestMatch
import com.onthecrow.projectcologne.core.playback.impl.cover.normalize
import com.onthecrow.projectcologne.core.playback.impl.net.HttpClient
import com.onthecrow.projectcologne.core.playback.impl.net.HttpException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** The song whose text is looked for. */
internal data class LyricsTrack(val uri: Uri, val query: CoverQuery?, val durationMs: Long?)

/** One place a song's texts may be. Blocking; empty when there are none, an [HttpException] when one online can't be had. */
internal interface LyricsSource {
    /** Shown on the screen as where the text came from. */
    val name: String

    /** Asks a service online: only while the user allows it, and the answer is kept. */
    val isOnline: Boolean

    /** Each different text there, the best first. */
    fun find(track: LyricsTrack): List<Lyrics>
}

/**
 * What a text says, whatever its timing, spacing or punctuation: two uploads of the same words are one
 * text to choose.
 */
internal fun Lyrics.wording(): String =
    lines.joinToString("") { line -> line.text.filter(Char::isLetterOrDigit).lowercase() }

/** [this] without repeats of the same words, the first of each kept. */
internal fun List<Lyrics>.distinctWording(): List<Lyrics> = distinctBy { it.wording() }

/** The text in the file's own tags: ID3 `USLT`, Vorbis `LYRICS`, MP4 `©lyr` and the like; LRC in them is read as timed. */
internal class TagLyricsSource(private val context: Context) : LyricsSource {
    override val name = "Tags"
    override val isOnline = false

    override fun find(track: LyricsTrack): List<Lyrics> =
        FfmpegCoverArt.readLyrics(context, track.uri)
            .mapIndexedNotNull { index, text -> LrcParser.parse(text, name)?.copy(id = "$name:$index") }
            .sortedByDescending { it.isSynced }
            .distinctWording()
}

/**
 * An `.lrc` file of the same name beside the song, as players keep them. Only where the app may read the
 * folder: a `file://` address it has access to; the media library doesn't hand out other files.
 */
internal class LrcFileSource(private val context: Context) : LyricsSource {
    override val name = "LRC file"
    override val isOnline = false

    override fun find(track: LyricsTrack): List<Lyrics> = listOfNotNull(read(track))

    private fun read(track: LyricsTrack): Lyrics? {
        val song = path(track.uri)?.let(::File) ?: return null
        val folder = song.parentFile ?: return null
        val lrc = folder.listFiles { file -> file.extension.equals("lrc", ignoreCase = true) && file.nameWithoutExtension == song.nameWithoutExtension }
            ?.firstOrNull()
            ?: return null
        return try {
            LrcParser.parse(lrc.readText(), name)
        } catch (error: IOException) {
            null
        } catch (error: SecurityException) {
            null
        }
    }

    private fun path(uri: Uri): String? = when {
        uri.scheme == ContentResolver.SCHEME_FILE -> uri.path
        uri.authority == MediaStore.AUTHORITY -> try {
            @Suppress("DEPRECATION") // DATA is still the way to the path.
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (error: RuntimeException) {
            null
        }
        else -> null
    }
}

/**
 * LRCLIB (lrclib.net): an open, free catalogue of timed lyrics, no key needed. Anyone may upload a song's
 * text, so a song often has several: in its own script, transliterated, translated, timed by other hands.
 *
 * One search by title and artist gets them all (up to the 20 it gives). Album and length aren't sent: the
 * search takes an album as a filter, and an album named a little differently in the file finds nothing;
 * length it doesn't take. Both are used here instead: an upload timed to a recording of another length
 * (live, radio edit, another master) is dropped, its lines would come early or late; the album ranks.
 *
 * The rest are kept, best first: the texts most people uploaded first (LRCLIB counts no plays: how many
 * took the trouble is the best sign of the one most listeners know), and of uploads with the same words,
 * the richest timing, the file's own album and length; then the untimed.
 */
internal class LrclibSource(private val http: HttpClient) : LyricsSource {
    override val name = "LRCLIB"
    override val isOnline = true

    override fun find(track: LyricsTrack): List<Lyrics> {
        val query = track.query ?: return emptyList()
        val answer = http.get("$API/search?" + HttpClient.query("track_name" to query.title, "artist_name" to query.artist))
            ?: return emptyList()
        val items = try {
            JSONArray(String(answer)).let { array -> List(array.length()) { array.getJSONObject(it) } }
        } catch (error: JSONException) {
            Log.w(TAG, "Unexpected search answer", error)
            throw HttpException.Status(HTTP_UNEXPECTED_ANSWER)
        }
        val matches = items.filter { item ->
            !item.optBoolean("instrumental") &&
                bestMatch(query.copy(album = null), listOf(SongResult(item.optString("artistName"), item.optString("trackName"), null, ""))) != null
        }
        // Each upload's own words. Its `lyricsfile`, timed word by word, is no guide to them: many uploads
        // carry the same one, whatever their words, so it only lends its word times to lines that match.
        val wordTimed = matches.mapNotNull { item -> field(item, "lyricsfile")?.let { LyricsFileParser.parse(it, name) } }
            .filter { it.isWordSynced }
            .distinctWording()
        val uploads = matches.mapNotNull { item ->
            val id = item.optLong("id")
            // With no words of its own given, its lyricsfile is all there is.
            val own = (field(item, "syncedLyrics") ?: field(item, "plainLyrics"))?.let { LrcParser.parse(it, name) }
                ?: field(item, "lyricsfile")?.let { LyricsFileParser.parse(it, name) }
                ?: return@mapNotNull null
            val durationMs = item.optDouble("duration", 0.0).takeIf { it > 0 }?.let { (it * 1000).toLong() }
            val lyrics = withWordTimes(own, wordTimed).copy(
                id = "$name:$id",
                album = field(item, "albumName"),
                durationMs = durationMs,
            )
            Upload(lyrics, lengthOffMs = track.durationMs?.let { length -> durationMs?.let { abs(it - length) } }, isSameAlbum = sameAlbum(query.album, lyrics.album))
        }.filter { it.isAboutTheLength }
        val best = compareByDescending<Upload> { it.lyrics.isWordSynced }
            .thenByDescending { it.lyrics.isSynced }
            .thenByDescending { it.isSameAlbum }
            .thenBy { it.lengthOffMs ?: 0 }
        val groups = uploads.groupBy { it.lyrics.wording() }.values.map { same -> same.sortedWith(best) }
        val ranked = groups.sortedWith(
            compareByDescending<List<Upload>> { it.first().lyrics.isSynced }
                .thenByDescending { it.size }
                .thenByDescending { it.first().isSameAlbum },
        ).flatten()
        // Those that can be followed along first, by text; then the untimed.
        return ranked.sortedByDescending { it.lyrics.isSynced }.map { it.lyrics }
    }

    /** [lengthOffMs]: how far its recording's length is from the file's, when both are known. */
    private class Upload(val lyrics: Lyrics, val lengthOffMs: Long?, val isSameAlbum: Boolean) {
        /** Timed to this recording, as far as can be told: unknown lengths are given the benefit of the doubt. */
        val isAboutTheLength: Boolean get() = lengthOffMs == null || lengthOffMs <= MAX_LENGTH_DIFFERENCE_MS
    }

    private fun sameAlbum(file: String?, upload: String?): Boolean =
        file != null && upload != null && normalize(file).let { it.isNotEmpty() && it == normalize(upload) }

    private fun field(item: JSONObject, key: String): String? = item.optString(key).takeIf { it.isNotBlank() && it != "null" }

    /**
     * [lyrics] with the word times of the [wordTimed] text that has the most of its lines: each of its lines
     * that one has too, with the same words at about the same time, takes that one's words and end.
     * Unchanged when no text matches most of its lines.
     */
    private fun withWordTimes(lyrics: Lyrics, wordTimed: List<Lyrics>): Lyrics {
        if (!lyrics.isSynced) return lyrics
        fun key(line: LyricsLine) = line.text.filter(Char::isLetterOrDigit).lowercase()
        fun matching(line: LyricsLine, timed: Lyrics) = timed.lines.firstOrNull { other ->
            other.words != null && key(other) == key(line) && abs(other.startMs!! - line.startMs!!) <= MAX_LINE_SHIFT_MS
        }
        val worded = lyrics.lines.filter { key(it).isNotEmpty() }
        val source = wordTimed.maxByOrNull { timed -> worded.count { matching(it, timed) != null } } ?: return lyrics
        if (worded.count { matching(it, source) != null } * 2 < worded.size) return lyrics
        return lyrics.copy(
            lines = lyrics.lines.map { line ->
                val timed = matching(line, source) ?: return@map line
                // Its words make up the line exactly, so the screen can tell where each one is.
                line.copy(text = timed.text, endMs = timed.endMs ?: line.endMs, words = timed.words)
            },
        )
    }

    private companion object {
        const val TAG = "LrclibSource"
        const val API = "https://lrclib.net/api"

        /** Farther off in length is another recording: LRCLIB's own tolerance for a match. */
        const val MAX_LENGTH_DIFFERENCE_MS = 2_000L

        /** How far apart two uploads may time the same line. */
        const val MAX_LINE_SHIFT_MS = 2_000L

        /** Not an HTTP code: an answer that isn't what LRCLIB gives. */
        const val HTTP_UNEXPECTED_ANSWER = 0
    }
}
