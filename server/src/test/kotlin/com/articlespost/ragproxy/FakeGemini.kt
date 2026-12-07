package com.articlespost.ragproxy

import com.sun.net.httpserver.HttpServer
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class FakeGemini {
    data class Received(val path: String, val apiKey: String?, val body: String)

    val received = CopyOnWriteArrayList<Received>()
    val statusQueue = CopyOnWriteArrayList<Int>()
    val requestCount = AtomicInteger()
    val proxyClosedEarly = AtomicBoolean(false)
    @Volatile var embeddingBody: (Int) -> String = { count -> embeddingsJson(count, 768) }
    @Volatile var sseChunks: List<String> = emptyList()
    @Volatile var chunkDelayMillis: Long = 0

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = Executors.newFixedThreadPool(4)
        createContext("/") { exchange ->
            requestCount.incrementAndGet()
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            received += Received(exchange.requestURI.toString(), exchange.requestHeaders.getFirst("x-goog-api-key"), body)
            val status = if (statusQueue.isEmpty()) 200 else statusQueue.removeAt(0)
            if (status != 200) {
                val error = """{"error":{"code":$status,"message":"falha simulada","status":"SIMULATED"}}""".toByteArray()
                exchange.sendResponseHeaders(status, error.size.toLong())
                exchange.responseBody.use { it.write(error) }
                return@createContext
            }
            if (exchange.requestURI.path.endsWith(":batchEmbedContents")) {
                val count = Regex("\"model\"").findAll(body).count()
                val bytes = embeddingBody(count).toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
                return@createContext
            }
            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.sendResponseHeaders(200, 0)
            try {
                exchange.responseBody.use { output ->
                    for (chunk in sseChunks) {
                        if (chunkDelayMillis > 0) Thread.sleep(chunkDelayMillis)
                        output.write("data: $chunk\r\n\r\n".toByteArray())
                        output.flush()
                    }
                }
            } catch (failure: IOException) {
                proxyClosedEarly.set(true)
            }
        }
        start()
    }

    val baseUrl: String get() = "http://127.0.0.1:${server.address.port}"

    fun stop() = server.stop(0)

    companion object {
        fun embeddingsJson(count: Int, dimensions: Int, value: Float = 0.5f): String =
            (0 until count).joinToString(prefix = """{"embeddings":[""", postfix = "]}") {
                (0 until dimensions).joinToString(prefix = """{"values":[""", postfix = "]}") { value.toString() }
            }

        fun textChunk(text: String, thought: Boolean = false): String =
            """{"candidates":[{"content":{"parts":[{"text":${quote(text)}${if (thought) ""","thought":true""" else ""}}]}}]}"""

        fun quote(text: String): String = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    }
}
