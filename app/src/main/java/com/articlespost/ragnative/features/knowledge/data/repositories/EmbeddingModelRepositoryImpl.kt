package com.articlespost.ragnative.features.knowledge.data.repositories

import com.articlespost.ragnative.core.config.EmbeddingModelSpec
import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.features.knowledge.data.datasource.EmbeddingModelDownloadDataSource
import com.articlespost.ragnative.features.knowledge.data.models.DownloadProgressModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class EmbeddingModelRepositoryImpl(
    private val spec: EmbeddingModelSpec,
    private val modelFile: () -> File,
    private val downloadDataSource: EmbeddingModelDownloadDataSource,
    private val dispatchers: AppDispatchers,
) : IEmbeddingModelRepository {
    override val sizeBytes: Long get() = spec.sizeBytes

    override suspend fun isInstalled(): Boolean = withContext(dispatchers.io) {
        val file = modelFile()
        file.isFile && file.length() == spec.sizeBytes
    }

    override fun install(): Flow<DownloadProgressModel> = downloadDataSource.download(spec, modelFile)
}
