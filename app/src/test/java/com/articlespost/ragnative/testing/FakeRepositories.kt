package com.articlespost.ragnative.testing

import com.articlespost.ragnative.features.assistant.data.repositories.IGenerationRepository
import com.articlespost.ragnative.features.knowledge.data.models.DownloadProgressModel
import com.articlespost.ragnative.features.knowledge.data.repositories.IEmbeddingModelRepository
import com.articlespost.ragnative.features.knowledge.data.repositories.IKnowledgeRepository
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexProgress
import com.articlespost.ragnative.features.knowledge.domain.RetrievalResult
import com.articlespost.ragnative.features.knowledge.domain.RetrievedChunk
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

fun retrievedChunk(id: Long = 1, text: String = "O ViewModel sobrevive à recriação.") = RetrievedChunk(
    id = id,
    documentTitle = "Ciclo de Vida no Android",
    section = "Mudanças de configuração",
    text = text,
    sourceUrl = "https://developer.android.com/guide/components/activities/activity-lifecycle",
    vectorDistance = 0.2f,
    keywordMatches = 2,
    fusedScore = 0.03,
)

class FakeKnowledgeRepository : IKnowledgeRepository {
    var chunks: List<RetrievedChunk> = listOf(retrievedChunk())
    var searchFailure: Exception? = null
    var pending = 3
    val searchedModes = mutableListOf<EmbeddingMode>()

    override suspend fun syncDocuments(): Result<Int> = Result.success(10)

    override fun embedPending(mode: EmbeddingMode): Flow<IndexProgress> = flow {
        val total = pending
        emit(IndexProgress(0, total))
        if (total > 0) emit(IndexProgress(total, total))
        pending = 0
    }

    override suspend fun search(question: String, mode: EmbeddingMode, limit: Int): Result<RetrievalResult> {
        searchedModes += mode
        searchFailure?.let { return Result.failure(it) }
        return Result.success(RetrievalResult(chunks.take(limit), embeddingMillis = 12, searchMillis = 3))
    }
}

class FakeGenerationRepository : IGenerationRepository {
    var deltas: List<String> = listOf("Sim, o ViewModel ", "sobrevive [1].")
    var hangAfterFirst = false
    var failure: Exception? = null
    val prompts = mutableListOf<String>()

    override fun streamAnswer(prompt: String): Flow<String> = flow {
        prompts += prompt
        failure?.let { throw it }
        deltas.forEachIndexed { index, delta ->
            emit(delta)
            if (hangAfterFirst && index == 0) awaitCancellation()
        }
    }
}

class FakeModelRepository(var installed: Boolean) : IEmbeddingModelRepository {
    override val sizeBytes: Long = 100L * 1024 * 1024
    var failure: Exception? = null

    override suspend fun isInstalled(): Boolean = installed

    override fun install(): Flow<DownloadProgressModel> = failure?.let { error -> flow { throw error } }
        ?: flowOf(DownloadProgressModel(sizeBytes / 2, sizeBytes), DownloadProgressModel(sizeBytes, sizeBytes))
            .also { installed = true }
}
