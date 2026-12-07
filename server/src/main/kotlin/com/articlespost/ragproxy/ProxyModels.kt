package com.articlespost.ragproxy

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val ProxyJson: Json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

@Serializable
data class EmbeddingInput(val title: String? = null, val text: String)

@Serializable
data class EmbeddingRequest(val role: String, val inputs: List<EmbeddingInput>)

@Serializable
data class EmbeddingResponse(val vectors: List<List<Float>>, val model: String, val dimensions: Int)

@Serializable
data class CompletionRequest(val prompt: String)

@Serializable
data class ErrorBody(val code: String, val status: Int? = null, val detail: String? = null)

enum class EmbeddingRole { DOCUMENT, QUERY }
