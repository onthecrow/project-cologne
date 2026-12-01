package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverQuery
import com.onthecrow.projectcologne.core.playback.impl.cover.SongResult
import com.onthecrow.projectcologne.core.playback.impl.cover.bestMatch
import com.onthecrow.projectcologne.core.playback.impl.net.Http
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** The song whose text is looked for. */
internal data class LyricsTrack(val uri: Uri, val query: CoverQuery?, val durationMs: Long?)

/** One place a song's text may be. Blocking; null when it isn't there. */
internal interface LyricsSource {
    /** Shown on the screen as where the text came from. */
    val name: String

    /** Asks a service online: only while the user allows it, and the answer is kept. */
    val isOnline: Boolean

    fun find(track: LyricsTrack): Lyrics?
}

/** The text in the file's own tags: ID3 `USLT`, Vorbis `LYRICS`, MP4 `©lyr` and the like; LRC in them is read as timed. */
internal class TagLyricsSource(private val context: Context) : LyricsSource {
    override val name = "Tags"
    override val isOnline = false

    override fun find(track: LyricsTrack): Lyrics? {
        val texts = FfmpegCoverArt.readLyrics(context, track.uri)
        val text = texts.firstOrNull(LrcParser::isTimed) ?: texts.firstOrNull() ?: return null
        return LrcParser.parse(text, name)
    }
}

/**
 * An `.lrc` file of the same name beside the song, as players keep them. Only where the app may read the
 * folder: a `file://` address it has access to; the media library doesn't hand out other files.
 */
internal class LrcFileSource(private val context: Context) : LyricsSource {
    override val name = "LRC file"
    override val isOnline = false

    override fun find(track: LyricsTrack): Lyrics? {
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
 * LRCLIB (lrclib.net): an open, free catalogue of timed lyrics, no key needed. Asked for the exact song
 * first, by artist, title, album and length; else searched, the closest in length among the matches.
 */
internal class LrclibSource : LyricsSource {
    override val name = "LRCLIB"
    override val isOnline = true

    override fun find(track: LyricsTrack): Lyrics? {
        val query = track.query ?: return null
        val seconds = track.durationMs?.let { (it + 500) / 1000 }
        val exact = Http.get(
            "$API/get?" + Http.query("artist_name" to query.artist, "track_name" to query.title, "album_name" to query.album, "duration" to seconds),
        )
        exact?.let { lyricsOf(JSONObject(String(it))) }?.let { return it }

        val found = Http.get("$API/search?" + Http.query("artist_name" to query.artist, "track_name" to query.title)) ?: return null
        val items = try {
            JSONArray(String(found)).let { array -> List(array.length()) { array.getJSONObject(it) } }
        } catch (error: JSONException) {
            Log.w(TAG, "Unexpected search answer", error)
            return null
        }
        // The matches of artist and title, timed ones first, then the closest in length.
        val matches = items.filter { item ->
            bestMatch(query.copy(album = null), listOf(SongResult(item.optString("artistName"), item.optString("trackName"), null, ""))) != null
        }
        val best = matches.sortedWith(
            compareBy<JSONObject> { it.optString("syncedLyrics").isBlank() }
                .thenBy { item -> seconds?.let { abs(item.optDouble("duration", 0.0) - it) } ?: 0.0 },
        ).firstOrNull { item -> seconds == null || abs(item.optDouble("duration", 0.0) - seconds) <= MAX_LENGTH_DIFFERENCE_S }
        return best?.let(::lyricsOf)
    }

    private fun lyricsOf(item: JSONObject): Lyrics? {
        if (item.optBoolean("instrumental")) return null
        val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = item.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return (synced ?: plain)?.let { LrcParser.parse(it, name) }
    }

    private companion object {
        const val TAG = "LrclibSource"
        const val API = "https://lrclib.net/api"

        /** A version longer or shorter than this is another recording, its timing off. */
        const val MAX_LENGTH_DIFFERENCE_S = 5
    }
}
