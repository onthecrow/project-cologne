package com.onthecrow.projectcologne.core.playback.impl.cover

import android.content.Context
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Covers of tracks that carry none, looked up by artist and title in the iTunes catalogue, as Telegram
 * and the like do. Only the artist, title and album leave the device. What is found is kept on disk, and
 * so is what isn't, for a week, so the same track isn't asked about again. Blocking.
 */
internal class OnlineCoverArt(context: Context) {

    private val cacheDir = File(context.cacheDir, "covers")

    /** The cover's bytes; null when none is found or the network is out of reach. */
    fun find(query: CoverQuery): ByteArray? {
        val name = sha1(query.key)
        val cover = File(cacheDir, "$name.jpg")
        val miss = File(cacheDir, "$name.none")
        if (cover.isFile) return cover.readBytes()
        if (miss.isFile && System.currentTimeMillis() - miss.lastModified() < MISS_TTL_MS) return null

        val artworkUrl = try {
            search(query)
        } catch (error: IOException) {
            // Offline, most likely: ask again next time.
            Log.i(TAG, "Cover search failed: ${error.message}")
            return null
        }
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

    /** The artwork address of the song that matches, at [ARTWORK_SIZE_PX]; null when none matches. */
    private fun search(query: CoverQuery): String? {
        val term = URLEncoder.encode("${query.artist} ${query.title}", "UTF-8")
        val json = String(get("$SEARCH_URL?term=$term&media=music&entity=song&limit=$RESULT_LIMIT"))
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
            Log.w(TAG, "Unexpected search answer", error)
            return null
        }
        // The catalogue serves any size by its name in the address.
        return bestMatch(query, results)?.artworkUrl?.replace("100x100bb", "${ARTWORK_SIZE_PX}x${ARTWORK_SIZE_PX}bb")
    }

    private fun get(url: String): ByteArray {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "Cologne media player")
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            return connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun sha1(text: String): String =
        MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "OnlineCoverArt"
        const val SEARCH_URL = "https://itunes.apple.com/search"
        const val RESULT_LIMIT = 10
        const val ARTWORK_SIZE_PX = 600
        const val TIMEOUT_MS = 8_000
        const val MISS_TTL_MS = 7 * 24 * 60 * 60 * 1000L
    }
}
