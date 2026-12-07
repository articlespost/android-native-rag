package com.articlespost.ragproxy

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

class GeminiApiException(val statusCode: Int, val status: String, override val message: String) :
    IOException("Gemini $statusCode $status: $message")

class GeminiBlockedException(val reason: String) : IOException("Gemini blocked: $reason")

class GeminiClient(
    private val config: ProxyConfig,
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(config.connectTimeout).build(),
    private val random: Random = Random.Default,
    private val sleep: (Long) -> Unit = Thread::sleep,
) {
    fun embed(inputs: List<EmbeddingInput>, role: EmbeddingRole): List<List<Float>> {
        val model = config.embeddingModel
        val body = buildJsonObject {
            putJsonArray("requests") {
                inputs.forEach { input -> addJsonObject { embeddingRequest(this, model, input, role) } }
            }
        }
        val response = sendWithRetry(endpoint(model, "batchEmbedContents"), body.toString())
        val text = response.body().use { it.readBytes().decodeToString() }
        val embeddings = ProxyJson.parseToJsonElement(text).jsonObject["embeddings"]?.jsonArray
            ?: throw GeminiApiException(502, "INVALID_RESPONSE", "missing embeddings")
        return embeddings.map { element ->
            val values = element.jsonObject["values"]?.jsonArray?.map { it.jsonPrimitive.floatOrNull ?: 0f }
                ?: throw GeminiApiException(502, "INVALID_RESPONSE", "missing values")
            if (needsNormalization(model, values.size)) normalize(values) else values
        }
    }

    fun streamGenerate(prompt: String, onText: (String) -> Boolean): StreamOutcome {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", SYSTEM_INSTRUCTION) } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { addJsonObject { put("text", prompt) } }
                }
            }
        }
        val response = sendWithRetry("${endpoint(config.generationModel, "streamGenerateContent")}?alt=sse", body.toString())
        response.body().use { stream ->
            stream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("data:")) continue
                    val payload = line.removePrefix("data:").trim()
                    val json = runCatching { ProxyJson.parseToJsonElement(payload).jsonObject }.getOrNull() ?: continue
                    blockReason(json)?.let { throw GeminiBlockedException(it) }
                    for (text in texts(json)) {
                        if (!onText(text)) return StreamOutcome.CLIENT_GONE
                    }
                }
            }
        }
        return StreamOutcome.COMPLETED
    }

    private fun embeddingRequest(builder: kotlinx.serialization.json.JsonObjectBuilder, model: String, input: EmbeddingInput, role: EmbeddingRole) {
        with(builder) {
            put("model", "models/$model")
            val usesPrefixes = model.startsWith("gemini-embedding-2")
            putJsonObject("content") {
                putJsonArray("parts") {
                    addJsonObject { put("text", if (usesPrefixes) prefixed(input, role) else input.text) }
                }
            }
            put("outputDimensionality", config.embeddingDimensions)
            if (!usesPrefixes) {
                put("taskType", if (role == EmbeddingRole.QUERY) "RETRIEVAL_QUERY" else "RETRIEVAL_DOCUMENT")
                if (role == EmbeddingRole.DOCUMENT && !input.title.isNullOrBlank()) put("title", input.title)
            }
        }
    }

    private fun prefixed(input: EmbeddingInput, role: EmbeddingRole): String = when (role) {
        EmbeddingRole.QUERY -> "task: search result | query: ${input.text}"
        EmbeddingRole.DOCUMENT -> "title: ${input.title?.ifBlank { null } ?: "none"} | text: ${input.text}"
    }

    private fun needsNormalization(model: String, size: Int): Boolean =
        !model.startsWith("gemini-embedding-2") && size < FULL_EMBEDDING_SIZE

    private fun normalize(values: List<Float>): List<Float> {
        val norm = sqrt(values.sumOf { (it * it).toDouble() }).toFloat()
        return if (norm == 0f) values else values.map { it / norm }
    }

    private fun endpoint(model: String, method: String): String =
        "${config.apiBaseUrl}/v1beta/models/$model:$method"

    private fun sendWithRetry(url: String, body: String): HttpResponse<InputStream> {
        val request = HttpRequest.newBuilder(URI.create(url))
            .timeout(config.requestTimeout)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", config.apiKey)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build()
        var attempt = 0
        while (true) {
            val retryAfter: Long?
            try {
                val response = http.send(request, HttpResponse.BodyHandlers.ofInputStream())
                if (response.statusCode() == 200) return response
                retryAfter = response.headers().firstValue("Retry-After").orElse(null)?.toLongOrNull()
                val error = errorOf(response)
                if (response.statusCode() !in RETRYABLE || attempt >= config.maxRetries) throw error
            } catch (error: HttpTimeoutException) {
                if (attempt >= config.maxRetries) throw error
                sleep(backoff(attempt))
                attempt++
                continue
            } catch (error: GeminiApiException) {
                throw error
            } catch (error: IOException) {
                if (attempt >= config.maxRetries) throw error
                sleep(backoff(attempt))
                attempt++
                continue
            }
            sleep(retryAfter?.let { minOf(it * 1000, MAX_RETRY_DELAY_MILLIS) } ?: backoff(attempt))
            attempt++
        }
    }

    private fun backoff(attempt: Int): Long {
        val base = config.retryBaseDelay.toMillis()
        return (base * 2.0.pow(attempt)).toLong() + random.nextLong(0, base + 1)
    }

    private fun errorOf(response: HttpResponse<InputStream>): GeminiApiException {
        val text = runCatching { response.body().use { it.readNBytes(MAX_ERROR_BYTES).decodeToString() } }.getOrDefault("")
        val error = runCatching { ProxyJson.parseToJsonElement(text).jsonObject["error"]?.jsonObject }.getOrNull()
        return GeminiApiException(
            statusCode = response.statusCode(),
            status = (error?.get("status") as? JsonPrimitive)?.contentOrNull ?: "UNKNOWN",
            message = (error?.get("message") as? JsonPrimitive)?.contentOrNull ?: "HTTP ${response.statusCode()}",
        )
    }

    private fun blockReason(json: JsonObject): String? {
        (json["promptFeedback"] as? JsonObject)?.get("blockReason")?.jsonPrimitive?.contentOrNull?.let { return it }
        val finish = firstCandidate(json)?.get("finishReason")?.jsonPrimitive?.contentOrNull
        return finish?.takeIf { it in BLOCKING_FINISH_REASONS }
    }

    private fun texts(json: JsonObject): List<String> {
        val parts = (firstCandidate(json)?.get("content") as? JsonObject)?.get("parts") as? JsonArray ?: return emptyList()
        return parts.mapNotNull { part ->
            val obj = part as? JsonObject ?: return@mapNotNull null
            if ((obj["thought"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            (obj["text"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotEmpty() }
        }
    }

    private fun firstCandidate(json: JsonObject): JsonObject? =
        (json["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject

    enum class StreamOutcome { COMPLETED, CLIENT_GONE }

    companion object {
        const val SYSTEM_INSTRUCTION =
            "Responda em português do Brasil, de forma objetiva, usando Markdown simples."
        private const val FULL_EMBEDDING_SIZE = 3072
        private const val MAX_RETRY_DELAY_MILLIS = 10_000L
        private const val MAX_ERROR_BYTES = 8 * 1024
        private val RETRYABLE = setOf(408, 429, 500, 502, 503, 504)
        private val BLOCKING_FINISH_REASONS = setOf("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII")
    }
}
