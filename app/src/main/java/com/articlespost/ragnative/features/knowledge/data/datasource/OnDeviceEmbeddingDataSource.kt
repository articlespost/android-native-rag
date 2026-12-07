package com.articlespost.ragnative.features.knowledge.data.datasource

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.result.safeCall
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingInputModel
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import com.google.mediapipe.tasks.text.textembedder.TextEmbedderResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

open class OnDeviceEmbeddingDataSource(
    private val modelFile: () -> File,
    private val dispatchers: AppDispatchers,
    private val createEmbedder: (File) -> TextEmbedder,
) {
    private val mutex = Mutex()
    private var embedder: TextEmbedder? = null

    private val queryContext: TextEmbedder.TextFormatContext by lazy {
        TextEmbedder.TextFormatContext.builder()
            .setTaskType(TextEmbedder.EmbeddingType.RETRIEVAL_QUERY)
            .setRole(TextEmbedder.TextRole.QUERY)
            .build()
    }

    open suspend fun embedDocuments(inputs: List<EmbeddingInputModel>): Result<List<FloatArray>> = safeCall {
        withEmbedder { embedder ->
            inputs.map { input -> embedder.embed(input.text, documentContext(input.title)).firstVector() }
        }
    }

    open suspend fun embedQuery(text: String): Result<FloatArray> = safeCall {
        withEmbedder { embedder -> embedder.embed(text, queryContext).firstVector() }
    }

    fun close() {
        embedder?.close()
        embedder = null
    }

    private suspend fun <T> withEmbedder(block: (TextEmbedder) -> T): T =
        withContext(dispatchers.default) {
            mutex.withLock {
                val current = embedder ?: createEmbedder(modelFile()).also { embedder = it }
                block(current)
            }
        }

    private fun documentContext(title: String): TextEmbedder.TextFormatContext =
        TextEmbedder.TextFormatContext.builder()
            .setTaskType(TextEmbedder.EmbeddingType.RETRIEVAL_DOCUMENT)
            .setRole(TextEmbedder.TextRole.DOCUMENT)
            .setTitle(title)
            .build()

    private fun TextEmbedderResult.firstVector(): FloatArray =
        embeddingResult().embeddings().first().floatEmbedding()
}
