package com.onthecrow.projectcologne.core.playback.impl.net

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Plain GETs for looking things up online. Blocking. */
internal object Http {

    /** The body of a 200 answer, null for a 404; [IOException] for anything else, offline included. */
    fun get(url: String): ByteArray? {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { it.readBytes() }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("HTTP ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    fun query(vararg parameters: Pair<String, Any?>): String =
        parameters.filter { it.second != null }.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value.toString(), "UTF-8")}" }

    /** LRCLIB asks clients to name themselves. */
    private const val USER_AGENT = "Cologne media player (Android)"
    private const val TIMEOUT_MS = 8_000
}
