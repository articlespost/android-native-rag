package com.articlespost.ragnative.features.knowledge.data.repositories

import com.articlespost.ragnative.features.knowledge.data.models.DownloadProgressModel
import kotlinx.coroutines.flow.Flow

interface IEmbeddingModelRepository {
    val sizeBytes: Long

    suspend fun isInstalled(): Boolean

    fun install(): Flow<DownloadProgressModel>
}
