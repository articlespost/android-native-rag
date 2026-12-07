package com.articlespost.ragnative.testing

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.network.HttpTransport
import com.articlespost.ragnative.core.text.TextNormalizer
import com.articlespost.ragnative.features.knowledge.data.datasource.GeminiEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.KnowledgeAssetDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.OnDeviceEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingInputModel
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingRole
import com.articlespost.ragnative.features.knowledge.data.models.KnowledgeDocumentModel
import java.io.File
import kotlin.math.sqrt

object FakeEmbeddings {
    const val DIMENSIONS = 768

    fun vector(text: String): FloatArray {
        val vector = FloatArray(DIMENSIONS)
        vector[0] = 0.1f
        TextNormalizer.keywords(text).forEach { word ->
            vector[1 + Math.floorMod(word.hashCode(), DIMENSIONS - 1)] += 1f
        }
        val norm = sqrt(vector.sumOf { (it * it).toDouble() }).toFloat()
        return FloatArray(DIMENSIONS) { vector[it] / norm }
    }
}

object KnowledgeFixtures {
    fun realDocuments(): List<KnowledgeDocumentModel> =
        File("src/main/assets/knowledge").listFiles { file -> file.extension == "md" }!!
            .sortedBy { it.name }
            .map { KnowledgeDocumentModel(it.nameWithoutExtension, it.readText()) }
}

class FakeAssetDataSource(var documents: List<KnowledgeDocumentModel>) :
    KnowledgeAssetDataSource({ error("not used in tests") }, AppDispatchers()) {
    override suspend fun loadDocuments(): Result<List<KnowledgeDocumentModel>> = Result.success(documents)
}

class FakeOnDeviceEmbeddings :
    OnDeviceEmbeddingDataSource({ File("unused") }, AppDispatchers(), { error("not used in tests") }) {
    var embeddedDocuments = 0
    var failure: Exception? = null

    override suspend fun embedDocuments(inputs: List<EmbeddingInputModel>): Result<List<FloatArray>> {
        failure?.let { return Result.failure(it) }
        embeddedDocuments += inputs.size
        return Result.success(inputs.map { FakeEmbeddings.vector("${it.title} ${it.text}") })
    }

    override suspend fun embedQuery(text: String): Result<FloatArray> =
        failure?.let { Result.failure(it) } ?: Result.success(FakeEmbeddings.vector(text))
}

class FakeGeminiEmbeddings :
    GeminiEmbeddingDataSource(HttpTransport(AppDispatchers()), "http://unused") {
    var embeddedDocuments = 0
    var model = "gemini-embedding-2@768"
    val roles = mutableListOf<EmbeddingRole>()

    override suspend fun activeModel(): Result<String> = Result.success(model)

    override suspend fun embed(inputs: List<EmbeddingInputModel>, role: EmbeddingRole): Result<List<FloatArray>> {
        roles += role
        if (role == EmbeddingRole.DOCUMENT) embeddedDocuments += inputs.size
        return Result.success(inputs.map { FakeEmbeddings.vector("${it.title} ${it.text}") })
    }
}
