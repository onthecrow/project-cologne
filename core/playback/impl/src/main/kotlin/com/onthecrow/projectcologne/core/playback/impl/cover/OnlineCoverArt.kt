package com.onthecrow.projectcologne.core.playback.impl.cover

import android.content.Context
import android.util.Log
import com.onthecrow.projectcologne.core.playback.impl.net.HttpClient
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Covers of tracks that carry none, looked up by artist and title as Telegram and the like do: in Deezer's
 * catalogue first (covers of 1000 px, wide reach, Japanese and the like included), then in iTunes'. Only
 * the artist, title and album leave the device. What is found is kept on disk, and so is what isn't, for a
 * week, so the same track isn't asked about again. Blocking.
 */
internal class OnlineCoverArt(context: Context, private val http: HttpClient) {

    /** Versioned: a miss kept before Deezer was asked says nothing now. */
    private val cacheDir = File(context.cacheDir, "covers-v2")
    private val oldCacheDir = File(context.cacheDir, "covers")

    /** The cover's bytes; null when none is found or the network is out of reach. */
    fun find(query: CoverQuery): ByteArray? {
        if (oldCacheDir.exists()) oldCacheDir.deleteRecursively()
        val name = sha1(query.key)
        val cover = File(cacheDir, "$name.jpg")
        val miss = File(cacheDir, "$name.none")
        if (cover.isFile) return cover.readBytes()
        if (miss.isFile && System.currentTimeMillis() - miss.lastModified() < MISS_TTL_MS) return null

        // The first catalogue that knows the song. One out of reach is skipped, but then a miss isn't
        // kept: it may know the song next time.
        var isAnyOutOfReach = false
        val artworkUrl = catalogues.firstNotNullOfOrNull { (name, search) ->
            try {
                search(query)
            } catch (error: IOException) {
                Log.i(TAG, "$name cover search failed: ${error.message}")
                isAnyOutOfReach = true
                null
            }
        }
        if (artworkUrl == null && isAnyOutOfReach) return null
        val bytes = artworkUrl?.let { url ->
            try {
                get(url)
            } catch (error: IOException) {
                Log.i(TAG, "Cover download failed: ${error.message}")
                return null
            }
        }
        cacheDir.mkdirs()
        if (bytes != null) cover.writeBytes(bytes) else miss.writeText("")
        return bytes
    }

    /** Deezer's address of the cover of the song that matches, 1000 px; null when none matches. */
    private fun searchDeezer(query: CoverQuery): String? =
        // By field first, the more exact; it misses some songs plain words find ("Rammstein Deutschland").
        searchDeezer(query, "artist:\"${query.artist}\" track:\"${query.title}\"")
            ?: searchDeezer(query, "${query.artist} ${query.title}")

    private fun searchDeezer(query: CoverQuery, q: String): String? {
        val answer = String(get("$DEEZER_SEARCH_URL?" + HttpClient.query("q" to q, "limit" to RESULT_LIMIT)))
        val results = try {
            val json = JSONObject(answer)
            // Deezer answers its errors, being over its quota among them, with a 200.
            json.optJSONObject("error")?.let { throw IOException("Deezer: ${it.optString("message")}") }
            val items = json.getJSONArray("data")
            List(items.length()) { index -> items.getJSONObject(index) }.mapNotNull { item ->
                val album = item.optJSONObject("album") ?: return@mapNotNull null
                SongResult(
                    artist = item.optJSONObject("artist")?.optString("name")?.takeIf(String::isNotEmpty) ?: return@mapNotNull null,
                    title = item.optString("title").takeIf(String::isNotEmpty) ?: return@mapNotNull null,
                    album = album.optString("title").takeIf(String::isNotEmpty),
                    artworkUrl = album.optString("cover_xl").takeIf { it.isNotEmpty() && it != "null" } ?: return@mapNotNull null,
                )
            }
        } catch (error: JSONException) {
            Log.w(TAG, "Unexpected Deezer answer", error)
            return null
        }
        return bestMatch(query, results)?.artworkUrl
    }

    /** iTunes' address of the cover of the song that matches, at [ITUNES_ARTWORK_SIZE_PX]; null when none matches. */
    private fun searchItunes(query: CoverQuery): String? {
        val term = URLEncoder.encode("${query.artist} ${query.title}", "UTF-8")
        val json = String(get("$ITUNES_SEARCH_URL?term=$term&media=music&entity=song&limit=$RESULT_LIMIT"))
        val results = try {
            val items = JSONObject(json).getJSONArray("results")
            List(items.length()) { index -> items.getJSONObject(index) }.mapNotNull { item ->
                SongResult(
                    artist = item.optString("artistName").takeIf(String::isNotEmpty) ?: return@mapNotNull null,
                    title = item.optString("trackName").takeIf(String::isNotEmpty) ?: return@mapNotNull null,
                    album = item.optString("collectionName").takeIf(String::isNotEmpty),
                    artworkUrl = item.optString("artworkUrl100").takeIf(String::isNotEmpty) ?: return@mapNotNull null,
                )
            }
        } catch (error: JSONException) {
            Log.w(TAG, "Unexpected iTunes answer", error)
            return null
        }
        // The catalogue serves any size by its name in the address.
        return bestMatch(query, results)?.artworkUrl?.replace("100x100bb", "${ITUNES_ARTWORK_SIZE_PX}x${ITUNES_ARTWORK_SIZE_PX}bb")
    }

    /** In order of preference. */
    private val catalogues: List<Pair<String, (CoverQuery) -> String?>> = listOf(
        "Deezer" to ::searchDeezer,
        "iTunes" to ::searchItunes,
    )

    private fun get(url: String): ByteArray = http.get(url) ?: throw IOException("Not found: $url")

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "OnlineCoverArt"
        const val DEEZER_SEARCH_URL = "https://api.deezer.com/search"
        const val ITUNES_SEARCH_URL = "https://itunes.apple.com/search"
        const val RESULT_LIMIT = 10
        const val ITUNES_ARTWORK_SIZE_PX = 600
        const val MISS_TTL_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
