package com.onthecrow.projectcologne.core.playback.impl.net

import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpClientTest {

    /** A server on a free port answering each connection with [answer]. */
    private fun serve(answer: (java.io.OutputStream) -> Unit): Int {
        val server = ServerSocket(0)
        thread(isDaemon = true) {
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    socket.use {
                        val input = it.getInputStream().bufferedReader()
                        while (input.readLine()?.isNotEmpty() == true) Unit
                        runCatching { answer(it.getOutputStream()) }
                    }
                }
            }
        }
        return server.localPort
    }

    private fun client() = HttpClient("Test/1 (https://example.invalid)", timeoutMs = 600)

    @Test
    fun `a body comes back, a 404 is null`() {
        val ok = serve { it.write("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: 2\r\n\r\nhi".toByteArray()) }
        assertContentEquals("hi".toByteArray(), client().get("http://127.0.0.1:$ok/"))
        val missing = serve { it.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray()) }
        assertNull(client().get("http://127.0.0.1:$missing/"))
    }

    @Test
    fun `an answer trickling in byte by byte is cut off at the deadline`() {
        // Each byte comes well within the read timeout; only a bound on the whole stops it.
        val port = serve { out ->
            out.write("HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\n".toByteArray())
            repeat(1000) {
                out.write('x'.code)
                out.flush()
                Thread.sleep(100)
            }
        }
        val started = System.currentTimeMillis()
        assertFailsWith<HttpException.Timeout> { client().get("http://127.0.0.1:$port/") }
        assertTrue(System.currentTimeMillis() - started < 2_000)
    }

    @Test
    fun `a server that never answers times out`() {
        val port = serve { Thread.sleep(10_000) }
        assertFailsWith<HttpException.Timeout> { client().get("http://127.0.0.1:$port/") }
    }

    @Test
    fun `asked to wait, the host isn't asked again until then`() {
        var requests = 0
        val port = serve {
            requests++
            it.write("HTTP/1.1 429 Too Many Requests\r\nConnection: close\r\nRetry-After: 30\r\nContent-Length: 0\r\n\r\n".toByteArray())
        }
        val client = client()
        val first = assertFailsWith<HttpException.RateLimited> { client.get("http://127.0.0.1:$port/") }
        assertTrue(first.retryAtMs >= System.currentTimeMillis() + 29_000)
        assertFailsWith<HttpException.RateLimited> { client.get("http://127.0.0.1:$port/") }
        Thread.sleep(100)
        assertTrue(requests == 1, "asked $requests times")
    }

    @Test
    fun `nothing listening is no connection`() {
        val port = ServerSocket(0).use { it.localPort }
        assertFailsWith<HttpException.NoConnection> { client().get("http://127.0.0.1:$port/") }
    }

    @Test
    fun `the app names itself with its version and link`() {
        assertTrue(HttpClient.userAgent("0.1-dev") == "Cologne/0.1-dev (https://github.com/onthecrow/project-cologne)")
    }
}
