package com.onthecrow.projectcologne.core.playback.impl.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference

/** Why a request got no answer to read. */
internal sealed class HttpException(message: String, cause: Throwable? = null) : IOException(message, cause) {
    /** No network, or the server out of reach. */
    class NoConnection(cause: Throwable) : HttpException("No connection: ${cause.message}", cause)

    /** No whole answer in time ([HttpClient.TIMEOUT_MS]). */
    class Timeout : HttpException("No answer in time")

    /** Asked too often; the server takes no more until [retryAtMs]. */
    class RateLimited(val retryAtMs: Long) : HttpException("Rate limited")

    /** Any other answer but 200 and 404. */
    class Status(val code: Int) : HttpException("HTTP $code")
}

/**
 * The app's one way online: plain GETs, named as the services ask ("App/version (link)"), each over within
 * [timeoutMs] all told, so nothing waits on the network longer than that, however slowly a server
 * answers. A server that says it is asked too often (429, or 503 with a time) isn't asked again until the
 * time it gives. Blocking.
 */
internal class HttpClient(private val userAgent: String, private val timeoutMs: Long = TIMEOUT_MS) {

    /** Hosts that asked for a pause, to when. */
    private val pausedUntil = ConcurrentHashMap<String, Long>()

    /** The body of a 200 answer, null for a 404; an [HttpException] for anything else. */
    fun get(url: String): ByteArray? {
        val address = URL(url)
        pausedUntil[address.host]?.let { until -> if (System.currentTimeMillis() < until) throw HttpException.RateLimited(until) }
        val deadlineMs = System.currentTimeMillis() + timeoutMs
        val connection = AtomicReference<HttpURLConnection?>()
        // On a thread of its own, so the caller's wait is bounded whatever the connection does: its
        // timeouts bound each step, not the whole, and a cut connection doesn't always stop a read.
        val request = workers.submit<ByteArray?> { fetch(address, deadlineMs, connection) }
        try {
            return request.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (error: TimeoutException) {
            throw HttpException.Timeout()
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Interrupted")
        } catch (error: ExecutionException) {
            throw error.cause as? IOException ?: IOException(error.cause)
        } finally {
            // Left behind, it stops at its next read: the deadline is past.
            request.cancel(true)
            connection.get()?.disconnect()
        }
    }

    private fun fetch(address: URL, deadlineMs: Long, connectionRef: AtomicReference<HttpURLConnection?>): ByteArray? {
        val connection = address.openConnection() as HttpURLConnection
        connectionRef.set(connection)
        try {
            connection.connectTimeout = timeoutMs.toInt()
            connection.readTimeout = timeoutMs.toInt()
            connection.setRequestProperty("User-Agent", userAgent)
            return when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { readBefore(it, deadlineMs) }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                HTTP_TOO_MANY_REQUESTS, HttpURLConnection.HTTP_UNAVAILABLE -> {
                    val retryAfterS = connection.getHeaderField("Retry-After")?.trim()?.toLongOrNull()
                    if (code == HttpURLConnection.HTTP_UNAVAILABLE && retryAfterS == null) throw HttpException.Status(code)
                    // A little more than asked, as the services want: clients coming back all at once overload them again.
                    val waitMs = (retryAfterS ?: DEFAULT_RETRY_AFTER_S) * 1000
                    val until = System.currentTimeMillis() + waitMs + (waitMs * RETRY_JITTER * Math.random()).toLong()
                    pausedUntil[address.host] = until
                    throw HttpException.RateLimited(until)
                }
                else -> throw HttpException.Status(code)
            }
        } catch (error: HttpException) {
            throw error
        } catch (error: IOException) {
            // A step that timed out (SocketTimeoutException); else the network failed.
            throw if (error is InterruptedIOException) HttpException.Timeout() else HttpException.NoConnection(error)
        } finally {
            connection.disconnect()
        }
    }

    /** All of [input], unless the deadline comes first: a server sending a byte at a time is no answer. */
    private fun readBefore(input: InputStream, deadlineMs: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            if (System.currentTimeMillis() > deadlineMs || Thread.currentThread().isInterrupted) throw HttpException.Timeout()
            val read = input.read(buffer)
            if (read < 0) return output.toByteArray()
            output.write(buffer, 0, read)
        }
    }

    companion object {
        /** The longest anything waits on the network. */
        const val TIMEOUT_MS = 10_000L

        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val DEFAULT_RETRY_AFTER_S = 60L
        private const val RETRY_JITTER = 0.3
        private const val BUFFER_SIZE = 16 * 1024

        private const val LINK = "https://github.com/onthecrow/project-cologne"

        /** How the app names itself: LRCLIB requires the name, version and a link. */
        fun userAgent(versionName: String?): String = "Cologne/${versionName ?: "unknown"} ($LINK)"

        fun query(vararg parameters: Pair<String, Any?>): String =
            parameters.filter { it.second != null }.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value.toString(), "UTF-8")}" }

        private val workers = Executors.newCachedThreadPool { task -> Thread(task, "http").apply { isDaemon = true } }
    }
}
