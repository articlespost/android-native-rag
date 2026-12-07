package com.articlespost.ragproxy

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class ProxyServer(
    private val config: ProxyConfig,
    private val gemini: GeminiClient = GeminiClient(config),
    private val log: (String) -> Unit = {},
) {
    private val generationLimiter = RateLimiter(config.generationRequestsPerMinute, Duration.ofMinutes(1))
    private val embeddingLimiter = RateLimiter(config.embeddingRequestsPerMinute, Duration.ofMinutes(1))
    private val activeStreams = AtomicInteger(0)
    private var server: HttpServer? = null
    private var executor: ExecutorService? = null

    fun start(): Int {
        val pool = Executors.newFixedThreadPool(8)
        val created = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), config.port), 0).apply {
            executor = pool
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        server = created
        executor = pool
        return created.address.port
    }

    fun stop() {
        server?.stop(0)
        executor?.shutdownNow()
        server = null
        executor = null
    }

    private fun handle(exchange: HttpExchange) {
        val started = System.nanoTime()
        val path = exchange.requestURI.path
        var outcome = "ok"
        try {
            outcome = when {
                path == HEALTH_PATH && exchange.requestMethod == "GET" -> health(exchange)
                path == EMBEDDINGS_PATH && exchange.requestMethod == "POST" -> embeddings(exchange)
                path == COMPLETIONS_PATH && exchange.requestMethod == "POST" -> completions(exchange)
                path in KNOWN_PATHS -> error(exchange, 405, "method_not_allowed")
                else -> error(exchange, 404, "not_found")
            }
        } catch (failure: Exception) {
            outcome = "failed ${failure.javaClass.simpleName}"
            runCatching { error(exchange, 500, "internal_error") }
        } finally {
            exchange.close()
            log("${exchange.requestMethod} $path $outcome ${(System.nanoTime() - started) / 1_000_000}ms")
        }
    }

    private fun health(exchange: HttpExchange): String {
        val body = buildJsonObject {
            put("status", "ok")
            put("generationModel", config.generationModel)
            put("embeddingModel", config.embeddingModel)
            put("embeddingDimensions", config.embeddingDimensions)
        }
        respondJson(exchange, 200, body.toString())
        return "ok"
    }

    private fun embeddings(exchange: HttpExchange): String {
        val request = readJson<EmbeddingRequest>(exchange) ?: return error(exchange, 400, "invalid_request")
        val role = when (request.role) {
            "document" -> EmbeddingRole.DOCUMENT
            "query" -> EmbeddingRole.QUERY
            else -> return error(exchange, 400, "invalid_role")
        }
        if (request.inputs.isEmpty() || request.inputs.size > config.maxEmbeddingInputs ||
            request.inputs.any { it.text.isBlank() || it.text.length > config.maxEmbeddingTextChars }
        ) {
            return error(exchange, 400, "invalid_inputs")
        }
        if (!embeddingLimiter.tryAcquire()) return error(exchange, 429, "rate_limited")
        return try {
            val vectors = gemini.embed(request.inputs, role)
            if (vectors.size != request.inputs.size || vectors.any { it.size != config.embeddingDimensions }) {
                return error(exchange, 502, "invalid_embedding")
            }
            val response = EmbeddingResponse(vectors, config.embeddingModel, config.embeddingDimensions)
            respondJson(exchange, 200, ProxyJson.encodeToString(response))
            "ok ${request.inputs.size} inputs"
        } catch (failure: GeminiApiException) {
            error(exchange, if (failure.statusCode == 429) 429 else 502, codeFor(failure.statusCode), failure)
        } catch (failure: IOException) {
            error(exchange, 502, "unavailable")
        }
    }

    private fun completions(exchange: HttpExchange): String {
        val request = readJson<CompletionRequest>(exchange) ?: return error(exchange, 400, "invalid_request")
        val prompt = request.prompt.trim()
        if (prompt.isEmpty() || prompt.length > config.maxPromptChars) return error(exchange, 400, "invalid_prompt")
        if (activeStreams.get() >= config.maxConcurrentStreams) return error(exchange, 429, "busy")
        if (!generationLimiter.tryAcquire()) return error(exchange, 429, "rate_limited")
        activeStreams.incrementAndGet()
        try {
            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.responseHeaders.add("Cache-Control", "no-cache")
            exchange.sendResponseHeaders(200, 0)
            val output = exchange.responseBody
            fun send(event: String?, data: String): Boolean = try {
                val frame = buildString {
                    if (event != null) append("event: ").append(event).append('\n')
                    data.split('\n').forEach { append("data: ").append(it).append('\n') }
                    append('\n')
                }
                output.write(frame.toByteArray())
                output.flush()
                true
            } catch (failure: IOException) {
                false
            }
            return try {
                val outcome = gemini.streamGenerate(prompt) { text ->
                    send(null, buildJsonObject { put("text", text) }.toString())
                }
                if (outcome == GeminiClient.StreamOutcome.CLIENT_GONE) {
                    "client_closed"
                } else {
                    send("done", "{}")
                    "ok"
                }
            } catch (failure: GeminiBlockedException) {
                send("error", ProxyJson.encodeToString(ErrorBody("blocked", detail = failure.reason)))
                "blocked ${failure.reason}"
            } catch (failure: GeminiApiException) {
                send("error", ProxyJson.encodeToString(ErrorBody(codeFor(failure.statusCode), failure.statusCode, failure.message)))
                "upstream ${failure.statusCode} ${failure.status}: ${shorten(failure.message)}"
            } catch (failure: IOException) {
                send("error", ProxyJson.encodeToString(ErrorBody("unavailable")))
                "unavailable ${failure.javaClass.simpleName}"
            }
        } finally {
            activeStreams.decrementAndGet()
        }
    }

    private inline fun <reified T> readJson(exchange: HttpExchange): T? {
        val contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty()
        if (!contentType.startsWith("application/json")) return null
        val bytes = exchange.requestBody.use { it.readNBytes(config.maxBodyBytes + 1) }
        if (bytes.size > config.maxBodyBytes) return null
        return try {
            ProxyJson.decodeFromString<T>(bytes.decodeToString())
        } catch (failure: SerializationException) {
            null
        } catch (failure: IllegalArgumentException) {
            null
        }
    }

    private fun error(exchange: HttpExchange, status: Int, code: String, cause: GeminiApiException? = null): String {
        val body = ErrorBody(code, cause?.statusCode, cause?.message)
        respondJson(exchange, status, ProxyJson.encodeToString(body))
        return if (cause == null) "$status $code" else "$status $code (upstream ${cause.statusCode}: ${shorten(cause.message)})"
    }

    private fun respondJson(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun codeFor(statusCode: Int): String = when (statusCode) {
        400 -> "invalid_request"
        401, 403 -> "permission_denied"
        404 -> "model_not_found"
        429 -> "quota_exceeded"
        else -> "upstream_error"
    }

    private fun shorten(message: String): String {
        val singleLine = message.replace(Regex("\\s+"), " ").trim()
        return if (singleLine.length <= 200) singleLine else singleLine.take(200) + "..."
    }

    companion object {
        const val HEALTH_PATH = "/health"
        const val EMBEDDINGS_PATH = "/v1/embeddings"
        const val COMPLETIONS_PATH = "/v1/completions:stream"
        private val KNOWN_PATHS = setOf(HEALTH_PATH, EMBEDDINGS_PATH, COMPLETIONS_PATH)
    }
}
