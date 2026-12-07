package com.articlespost.ragnative.features.assistant.data.repositories

import kotlinx.coroutines.flow.Flow

interface IGenerationRepository {
    fun streamAnswer(prompt: String): Flow<String>
}
