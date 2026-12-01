package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.Context
import android.net.Uri
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverQuery
import com.onthecrow.projectcologne.core.playback.impl.cover.MediaTagsReaderImpl
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Asks every source at once and takes the answer of the first in [sources]' order: a timed text from
 * any source over an untimed one, since only a timed one can be followed along. So a slow source further
 * down never holds up a quick one above it, and one above is waited for only as long as it takes.
 * Online answers are kept on disk, and so is finding none, for a week.
 */
internal class LyricsLoaderImpl(
    context: Context,
    private val tagsReader: MediaTagsReaderImpl,
    private val settings: LyricsSettings,
    private val sources: List<LyricsSource>,
) : LyricsLoader {

    private val appContext = context.applicationContext
    private val cacheDir = File(context.cacheDir, "lyrics")

    override suspend fun load(uri: String, durationMs: Long?): Lyrics? = withContext(Dispatchers.IO) {
        val parsed = Uri.parse(uri)
        val tags = tagsReader.readBlocking(parsed)
        val query = CoverQuery.of(tags?.title, tags?.artist, tags?.album, FfmpegCoverArt.fileName(appContext, parsed))
        val track = LyricsTrack(parsed, query, durationMs?.takeIf { it > 0 })
        val online = settings.isOnlineLookupEnabled.value
        coroutineScope {
            val answers: List<Deferred<Lyrics?>> = sources
                .filter { online || !it.isOnline }
                .map { source -> async { ask(source, track) } }
            var untimed: Lyrics? = null
            for (answer in answers) {
                val lyrics = answer.await() ?: continue
                if (lyrics.isSynced) {
                    answers.forEach { it.cancel() }
                    return@coroutineScope lyrics
                }
                if (untimed == null) untimed = lyrics
            }
            untimed
        }
    }

    private fun ask(source: LyricsSource, track: LyricsTrack): Lyrics? {
        if (!source.isOnline) return safely(source, track)
        val query = track.query ?: return null
        // Within seconds the same recording; the length tells versions apart.
        val key = sha1("${source.name}|${query.key}|${track.durationMs?.let { it / 5_000 }}")
        val found = File(cacheDir, "$key.json")
        val miss = File(cacheDir, "$key.none")
        if (found.isFile) read(found)?.let { return it }
        if (miss.isFile && System.currentTimeMillis() - miss.lastModified() < MISS_TTL_MS) return null
        val lyrics = try {
            source.find(track)
        } catch (error: IOException) {
            // Offline, most likely: ask again next time.
            Log.i(TAG, "${source.name} out of reach: ${error.message}")
            return null
        } catch (error: RuntimeException) {
            Log.w(TAG, "${source.name} failed", error)
            return null
        }
        cacheDir.mkdirs()
        if (lyrics != null) write(found, lyrics) else miss.writeText("")
        return lyrics
    }

    private fun safely(source: LyricsSource, track: LyricsTrack): Lyrics? = try {
        source.find(track)
    } catch (error: RuntimeException) {
        Log.w(TAG, "${source.name} failed", error)
        null
    }

    private fun write(file: File, lyrics: Lyrics) {
        val lines = JSONArray()
        lyrics.lines.forEach { line -> lines.put(JSONObject().put("text", line.text).apply { line.startMs?.let { put("start", it) } }) }
        file.writeText(JSONObject().put("source", lyrics.source).put("lines", lines).toString())
    }

    private fun read(file: File): Lyrics? = try {
        val json = JSONObject(file.readText())
        val lines = json.getJSONArray("lines")
        Lyrics(
            lines = List(lines.length()) { index ->
                val line = lines.getJSONObject(index)
                LyricsLine(if (line.has("start")) line.getLong("start") else null, line.getString("text"))
            },
            source = json.getString("source"),
        )
    } catch (error: JSONException) {
        null
    } catch (error: IOException) {
        null
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "LyricsLoader"
        const val MISS_TTL_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
