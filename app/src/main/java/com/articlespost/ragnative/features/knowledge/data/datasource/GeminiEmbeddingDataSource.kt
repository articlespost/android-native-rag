package com.articlespost.ragnative.features.knowledge.data.datasource

import com.articlespost.ragnative.core.network.AppJson
import com.articlespost.ragnative.core.network.HttpTransport
import com.articlespost.ragnative.core.result.safeCall
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingInputModel
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingRole
import com.articlespost.ragnative.features.knowledge.data.models.GeminiEmbeddingInputModel
import com.articlespost.ragnative.features.knowledge.data.models.GeminiEmbeddingRequestModel
import com.articlespost.ragnative.features.knowledge.data.models.GeminiEmbeddingResponseModel
import com.articlespost.ragnative.features.knowledge.data.models.ProxyHealthModel

open class GeminiEmbeddingDataSource(
    private val transport: HttpTransport,
    private val baseUrl: String,
) {
    open suspend fun embed(inputs: List<EmbeddingInputModel>, role: EmbeddingRole): Result<List<FloatArray>> =
        safeCall {
            val request = GeminiEmbeddingRequestModel(
                role = role.name.lowercase(),
                inputs = inputs.map { GeminiEmbeddingInputModel(title = it.title.ifBlank { null }, text = it.text) },
            )
            val body = transport.postJson("$baseUrl/v1/embeddings", AppJson.encodeToString(request))
            AppJson.decodeFromString<GeminiEmbeddingResponseModel>(body).vectors.map { it.toFloatArray() }
        }

    open suspend fun activeModel(): Result<String> = safeCall {
        val health = AppJson.decodeFromString<ProxyHealthModel>(transport.getJson("$baseUrl/health"))
        "${health.embeddingModel}@${health.embeddingDimensions}"
    }
}
