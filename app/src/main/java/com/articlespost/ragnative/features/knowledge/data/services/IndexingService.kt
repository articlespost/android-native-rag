package com.articlespost.ragnative.features.knowledge.data.services

import com.articlespost.ragnative.features.knowledge.data.repositories.IEmbeddingModelRepository
import com.articlespost.ragnative.features.knowledge.data.repositories.IKnowledgeRepository
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class IndexingService(
    private val knowledgeRepository: IKnowledgeRepository,
    private val modelRepository: IEmbeddingModelRepository,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    fun prepare(mode: EmbeddingMode): Flow<IndexState> = flow {
        emit(IndexState.Syncing)
        val chunkCount = knowledgeRepository.syncDocuments().getOrThrow()
        if (mode == EmbeddingMode.ON_DEVICE && !modelRepository.isInstalled()) {
            emit(IndexState.ModelMissing(modelRepository.sizeBytes))
            return@flow
        }
        val started = nanoTime()
        var indexed = 0
        knowledgeRepository.embedPending(mode).collect { progress ->
            indexed = progress.done
            emit(IndexState.Indexing(progress.done, progress.total))
        }
        emit(IndexState.Ready(chunkCount, indexed, (nanoTime() - started) / 1_000_000L))
    }

    fun installModel(): Flow<IndexState> =
        modelRepository.install().map { IndexState.Downloading(it.downloadedBytes, it.totalBytes) }
}
