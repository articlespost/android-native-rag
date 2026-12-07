package com.articlespost.ragnative.features.knowledge.data.repositories

import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexProgress
import com.articlespost.ragnative.features.knowledge.domain.RetrievalResult
import kotlinx.coroutines.flow.Flow

interface IKnowledgeRepository {
    suspend fun syncDocuments(): Result<Int>

    fun embedPending(mode: EmbeddingMode): Flow<IndexProgress>

    suspend fun search(question: String, mode: EmbeddingMode, limit: Int): Result<RetrievalResult>
}
