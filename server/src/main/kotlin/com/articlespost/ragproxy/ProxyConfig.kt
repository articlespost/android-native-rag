package com.articlespost.ragproxy

import java.time.Duration

class ProxyConfigException(message: String) : IllegalArgumentException(message)

data class ProxyConfig(
    val apiKey: String,
    val generationModel: String = DEFAULT_GENERATION_MODEL,
    val embeddingModel: String = DEFAULT_EMBEDDING_MODEL,
    val embeddingDimensions: Int = DEFAULT_EMBEDDING_DIMENSIONS,
    val port: Int = DEFAULT_PORT,
    val apiBaseUrl: String = DEFAULT_API_BASE_URL,
    val maxBodyBytes: Int = 256 * 1024,
    val maxPromptChars: Int = 12_000,
    val maxEmbeddingInputs: Int = 32,
    val maxEmbeddingTextChars: Int = 4_000,
    val generationRequestsPerMinute: Int = 10,
    val embeddingRequestsPerMinute: Int = 60,
    val maxConcurrentStreams: Int = 2,
    val connectTimeout: Duration = Duration.ofSeconds(10),
    val requestTimeout: Duration = Duration.ofSeconds(60),
    val maxRetries: Int = 2,
    val retryBaseDelay: Duration = Duration.ofMillis(500),
) {
    companion object {
        const val DEFAULT_GENERATION_MODEL = "gemini-3.5-flash-lite"
        const val DEFAULT_EMBEDDING_MODEL = "gemini-embedding-2"
        const val DEFAULT_EMBEDDING_DIMENSIONS = 768
        const val DEFAULT_PORT = 8787
        const val DEFAULT_API_BASE_URL = "https://generativelanguage.googleapis.com"

        private val modelPattern = Regex("^[a-z0-9][a-z0-9.\\-]*$")

        fun fromEnvironment(environment: Map<String, String>): ProxyConfig {
            val apiKey = environment["GEMINI_API_KEY"]?.trim().orEmpty()
            if (apiKey.isEmpty()) {
                throw ProxyConfigException("Defina a variável de ambiente GEMINI_API_KEY antes de iniciar o proxy.")
            }
            return ProxyConfig(
                apiKey = apiKey,
                generationModel = model(environment, "GEMINI_MODEL", DEFAULT_GENERATION_MODEL),
                embeddingModel = model(environment, "GEMINI_EMBEDDING_MODEL", DEFAULT_EMBEDDING_MODEL),
                port = port(environment["PROXY_PORT"]),
            )
        }

        private fun model(environment: Map<String, String>, name: String, default: String): String {
            val value = environment[name]?.trim().orEmpty()
            if (value.isEmpty()) return default
            if (!modelPattern.matches(value)) throw ProxyConfigException("$name inválido: $value")
            return value
        }

        private fun port(value: String?): Int {
            val text = value?.trim().orEmpty()
            if (text.isEmpty()) return DEFAULT_PORT
            val port = text.toIntOrNull()
            if (port == null || port !in 1024..65535) {
                throw ProxyConfigException("PROXY_PORT deve ser um número entre 1024 e 65535.")
            }
            return port
        }
    }
}
