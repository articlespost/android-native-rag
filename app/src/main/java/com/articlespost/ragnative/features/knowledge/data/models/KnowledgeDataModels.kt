package com.articlespost.ragnative.features.knowledge.data.models

import kotlinx.serialization.Serializable

data class KnowledgeDocumentModel(val id: String, val markdown: String)

data class EmbeddingInputModel(val title: String, val text: String)

enum class EmbeddingRole { DOCUMENT, QUERY }

data class DownloadProgressModel(val downloadedBytes: Long, val totalBytes: Long)

@Serializable
data class GeminiEmbeddingInputModel(val title: String? = null, val text: String)

@Serializable
data class GeminiEmbeddingRequestModel(val role: String, val inputs: List<GeminiEmbeddingInputModel>)

@Serializable
data class GeminiEmbeddingResponseModel(val vectors: List<List<Float>>, val model: String? = null)

@Serializable
data class ProxyHealthModel(val embeddingModel: String, val embeddingDimensions: Int)
