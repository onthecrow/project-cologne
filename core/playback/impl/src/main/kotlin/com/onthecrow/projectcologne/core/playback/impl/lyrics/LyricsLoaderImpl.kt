package com.onthecrow.projectcologne.core.playback.impl.lyrics

import android.content.Context
import android.net.Uri
import android.util.Log
import com.onthecrow.projectcologne.core.ffmpeg.FfmpegCoverArt
import com.onthecrow.projectcologne.core.playback.Lyrics
import com.onthecrow.projectcologne.core.playback.LyricsError
import com.onthecrow.projectcologne.core.playback.LyricsLine
import com.onthecrow.projectcologne.core.playback.LyricsLoader
import com.onthecrow.projectcologne.core.playback.LyricsResult
import com.onthecrow.projectcologne.core.playback.LyricsWord
import com.onthecrow.projectcologne.core.playback.MediaRange
import com.onthecrow.projectcologne.core.playback.LyricsSettings
import com.onthecrow.projectcologne.core.playback.impl.cover.CoverQuery
import com.onthecrow.projectcologne.core.playback.impl.cover.MediaTagsReaderImpl
import com.onthecrow.projectcologne.core.playback.impl.net.HttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Asks every source at once and gathers their texts: timed ones from any source before untimed ones, since
 * only a timed one can be followed along, then in [sources]' order.
 *
 * Offline first: what a source online found for a song is kept in the app's files (not its cache, which
 * the system may clear), and served from there ever after, network or not, setting on or off; it isn't
 * asked again. Finding nothing is asked again after a week, the text may have been added since. A failure
 * is kept nowhere: the next load asks again. Two screens loading one song at once make one request.
 */
internal class LyricsLoaderImpl(
    context: Context,
    private val tagsReader: MediaTagsReaderImpl,
    private val settings: LyricsSettings,
    private val sources: List<LyricsSource>,
) : LyricsLoader {

    private val appContext = context.applicationContext
    /** Versioned: what an older version kept lacks what this one reads. */
    private val storeDir = File(context.filesDir, "lyrics-v3")

    /** One at a time per song and source, so a second load waits for the first's answer instead of asking again. */
    private val locks = ConcurrentHashMap<String, Mutex>()

    private val savedSongs = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val saved: Flow<String> = savedSongs.asSharedFlow()

    /** What older versions kept, no longer read: cleared on the first load, off the main thread. */
    @Volatile private var isOldCacheCleared = false

    override suspend fun load(uri: String, durationMs: Long?): LyricsResult = withContext(Dispatchers.IO) {
        if (!isOldCacheCleared) {
            isOldCacheCleared = true
            OLD_CACHE_DIRS.forEach { File(appContext.cacheDir, it).deleteRecursively() }
            OLD_STORE_DIRS.forEach { File(appContext.filesDir, it).deleteRecursively() }
        }
        val parsed = Uri.parse(uri)
        val tags = tagsReader.readBlocking(parsed)
        val query = CoverQuery.of(tags?.title, tags?.artist, tags?.album, FfmpegCoverArt.fileName(appContext, parsed))
        // A track of an album image: its length is its stretch's, whatever the player says of the file.
        val length = MediaRange.parse(uri)?.durationMs ?: durationMs
        val track = LyricsTrack(parsed, query, length?.takeIf { it > 0 })
        val answers = coroutineScope {
            sources.map { source -> async { ask(source, track) } }.awaitAll()
        }
        LyricsResult(
            variants = answers.flatMap { it.variants }.sortedByDescending { it.isSynced },
            error = answers.firstNotNullOfOrNull { it.error },
        )
    }

    private suspend fun ask(source: LyricsSource, track: LyricsTrack): LyricsResult {
        if (!source.isOnline) {
            // The texts in and beside an album image are the album's, not the track's.
            if (MediaRange.parse(track.uri.toString()) != null) return LyricsResult(emptyList())
            return LyricsResult(safely(source, track))
        }
        val query = track.query ?: return LyricsResult(emptyList())
        // Within seconds the same recording; the length tells versions apart.
        val key = sha1("${source.name}|${query.key}|${track.durationMs?.let { it / 5_000 }}")
        return locks.getOrPut(key) { Mutex() }.withLock {
            val found = File(storeDir, "$key.json")
            val stored = if (found.isFile) read(found) else null
            when {
                stored != null && (stored.variants.isNotEmpty() || System.currentTimeMillis() - stored.savedAtMs < MISS_TTL_MS) ->
                    LyricsResult(stored.variants)
                // Kept ones are shown offline; asking is what the setting is about.
                !settings.isOnlineLookupEnabled.value -> LyricsResult(stored?.variants.orEmpty())
                else -> fetch(source, track, found).also { if (it.error == null) savedSongs.tryEmit(track.uri.toString()) }
            }
        }
    }

    private fun fetch(source: LyricsSource, track: LyricsTrack, file: File): LyricsResult {
        val lyrics = try {
            source.find(track)
        } catch (error: HttpException) {
            Log.i(TAG, "${source.name} out of reach: ${error.message}")
            return LyricsResult(emptyList(), errorOf(error))
        } catch (error: IOException) {
            Log.i(TAG, "${source.name} out of reach: ${error.message}")
            return LyricsResult(emptyList(), LyricsError.NoConnection)
        } catch (error: RuntimeException) {
            Log.w(TAG, "${source.name} failed", error)
            return LyricsResult(emptyList(), LyricsError.ServiceError)
        }
        storeDir.mkdirs()
        write(file, lyrics)
        return LyricsResult(lyrics)
    }

    private fun errorOf(error: HttpException): LyricsError = when (error) {
        is HttpException.NoConnection -> LyricsError.NoConnection
        is HttpException.Timeout -> LyricsError.Timeout
        is HttpException.RateLimited -> LyricsError.RateLimited
        is HttpException.Status -> LyricsError.ServiceError
    }

    private fun safely(source: LyricsSource, track: LyricsTrack): List<Lyrics> = try {
        source.find(track)
    } catch (error: RuntimeException) {
        Log.w(TAG, "${source.name} failed", error)
        emptyList()
    }

    private class Stored(val variants: List<Lyrics>, val savedAtMs: Long)

    private fun write(file: File, variants: List<Lyrics>) {
        val array = JSONArray()
        variants.forEach { array.put(toJson(it)) }
        // Whole or not at all: a half-written file would read as nothing found.
        val partial = File(file.parentFile, "${file.name}.part")
        partial.writeText(JSONObject().put("savedAt", System.currentTimeMillis()).put("variants", array).toString())
        partial.renameTo(file)
    }

    private fun read(file: File): Stored? = try {
        val json = JSONObject(file.readText())
        val variants = json.getJSONArray("variants")
        Stored(List(variants.length()) { fromJson(variants.getJSONObject(it)) }, json.optLong("savedAt", file.lastModified()))
    } catch (error: JSONException) {
        null
    } catch (error: IOException) {
        null
    }

    private fun toJson(lyrics: Lyrics): JSONObject {
        val lines = JSONArray()
        lyrics.lines.forEach { line ->
            lines.put(
                JSONObject().put("text", line.text).apply {
                    line.startMs?.let { put("start", it) }
                    line.endMs?.let { put("end", it) }
                    line.words?.let { words ->
                        put("words", JSONArray().apply { words.forEach { put(JSONObject().put("start", it.startMs).put("text", it.text)) } })
                    }
                },
            )
        }
        return JSONObject().put("source", lyrics.source).put("id", lyrics.id).put("lines", lines).apply {
            lyrics.album?.let { put("album", it) }
            lyrics.durationMs?.let { put("durationMs", it) }
        }
    }

    private fun fromJson(json: JSONObject): Lyrics {
        val lines = json.getJSONArray("lines")
        return Lyrics(
            lines = List(lines.length()) { index ->
                val line = lines.getJSONObject(index)
                LyricsLine(
                    startMs = if (line.has("start")) line.getLong("start") else null,
                    text = line.getString("text"),
                    endMs = if (line.has("end")) line.getLong("end") else null,
                    words = line.optJSONArray("words")?.let { words ->
                        List(words.length()) { words.getJSONObject(it).let { word -> LyricsWord(word.getLong("start"), word.getString("text")) } }
                    },
                )
            },
            source = json.getString("source"),
            id = json.getString("id"),
            album = json.optString("album").takeIf { json.has("album") },
            durationMs = if (json.has("durationMs")) json.getLong("durationMs") else null,
        )
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "LyricsLoader"
        const val MISS_TTL_MS = 7 * 24 * 60 * 60 * 1000L
        val OLD_CACHE_DIRS = listOf("lyrics", "lyrics-v2", "lyrics-v3", "lyrics-v4")

        /** Kept before texts of another length were dropped. */
        val OLD_STORE_DIRS = listOf("lyrics-v1", "lyrics-v2")
    }
}
