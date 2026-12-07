package com.articlespost.ragnative.features.knowledge.domain

import com.articlespost.ragnative.core.errors.FailureReason

data class ChunkDraft(
    val documentId: String,
    val documentTitle: String,
    val section: String,
    val position: Int,
    val text: String,
    val sourceUrl: String? = null,
)

data class RetrievedChunk(
    val id: Long,
    val documentTitle: String,
    val section: String,
    val text: String,
    val sourceUrl: String?,
    val vectorDistance: Float?,
    val keywordMatches: Int,
    val fusedScore: Double,
)

data class RetrievalResult(
    val chunks: List<RetrievedChunk>,
    val embeddingMillis: Long,
    val searchMillis: Long,
)

data class IndexProgress(val done: Int, val total: Int)

sealed interface IndexState {
    data object Idle : IndexState
    data object Syncing : IndexState
    data class ModelMissing(val sizeBytes: Long) : IndexState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : IndexState
    data class Indexing(val done: Int, val total: Int) : IndexState
    data class Ready(val chunkCount: Int, val indexedNow: Int, val elapsedMillis: Long) : IndexState
    data class Failed(val reason: FailureReason) : IndexState
}
