package com.articlespost.ragnative.features.assistant.data.repositories

import com.articlespost.ragnative.features.assistant.data.datasource.GenerationDataSource
import kotlinx.coroutines.flow.Flow

class GenerationRepositoryImpl(
    private val dataSource: GenerationDataSource,
) : IGenerationRepository {
    override fun streamAnswer(prompt: String): Flow<String> = dataSource.streamCompletion(prompt)
}
