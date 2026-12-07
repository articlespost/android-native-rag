package com.articlespost.ragnative.features.knowledge.data.repositories

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.database.ObjectBoxStoreProvider
import com.articlespost.ragnative.core.result.safeCall
import com.articlespost.ragnative.core.text.TextNormalizer
import com.articlespost.ragnative.features.knowledge.data.datasource.GeminiEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.KnowledgeAssetDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.OnDeviceEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.entities.KnowledgeChunk
import com.articlespost.ragnative.features.knowledge.data.entities.KnowledgeChunk_
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingInputModel
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingRole
import com.articlespost.ragnative.features.knowledge.domain.ChunkDraft
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.HybridRanking
import com.articlespost.ragnative.features.knowledge.domain.IndexProgress
import com.articlespost.ragnative.features.knowledge.domain.KeywordHit
import com.articlespost.ragnative.features.knowledge.domain.RetrievalResult
import com.articlespost.ragnative.features.knowledge.domain.RetrievedChunk
import com.articlespost.ragnative.features.knowledge.domain.TextChunker
import com.articlespost.ragnative.features.knowledge.domain.VectorHit
import io.objectbox.Box
import io.objectbox.Property
import io.objectbox.query.QueryBuilder.StringOrder
import io.objectbox.query.QueryCondition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.security.MessageDigest

class KnowledgeRepositoryImpl(
    private val storeProvider: ObjectBoxStoreProvider,
    private val assetDataSource: KnowledgeAssetDataSource,
    private val onDeviceDataSource: OnDeviceEmbeddingDataSource,
    private val geminiDataSource: GeminiEmbeddingDataSource,
    private val onDeviceModelId: String,
    private val dispatchers: AppDispatchers,
    private val chunker: TextChunker = TextChunker(),
    private val maxDistance: Map<EmbeddingMode, Float> = DEFAULT_MAX_DISTANCE,
    private val nanoTime: () -> Long = System::nanoTime,
) : IKnowledgeRepository {

    override suspend fun syncDocuments(): Result<Int> = safeCall {
        val documents = assetDataSource.loadDocuments().getOrThrow()
        val store = storeProvider.get()
        withContext(dispatchers.io) {
            val box = store.boxFor(KnowledgeChunk::class.java)
            store.runInTx {
                val ids = documents.map { it.id }.toSet()
                box.remove(box.all.filter { it.documentId !in ids })
                for (document in documents) {
                    val hash = sha256(document.markdown)
                    val existing = box.query(KnowledgeChunk_.documentId.equal(document.id, StringOrder.CASE_SENSITIVE))
                        .build()
                        .use { it.find() }
                    if (existing.isNotEmpty() && existing.all { it.contentHash == hash }) continue
                    box.remove(existing)
                    box.put(chunker.split(document.id, document.markdown).map { it.toEntity(hash) })
                }
            }
            box.count().toInt()
        }
    }

    override fun embedPending(mode: EmbeddingMode): Flow<IndexProgress> = flow {
        val modelId = activeModel(mode).getOrThrow()
        val store = storeProvider.get()
        val box = store.boxFor(KnowledgeChunk::class.java)
        val pending = withContext(dispatchers.io) {
            store.callInTx {
                val stale = box.all.filter { it.vector(mode) != null && it.model(mode) != modelId }
                stale.forEach { it.setVector(mode, null, null) }
                box.put(stale)
                box.query(vectorProperty(mode).isNull).build().use { it.find() }
            }
        }
        var done = 0
        emit(IndexProgress(done, pending.size))
        for (batch in pending.chunked(batchSize(mode))) {
            val inputs = batch.map { EmbeddingInputModel(title = it.documentTitle, text = it.embeddingText()) }
            val vectors = embedDocuments(mode, inputs).getOrThrow()
            batch.zip(vectors).forEach { (chunk, vector) -> chunk.setVector(mode, vector, modelId) }
            withContext(dispatchers.io) { box.put(batch) }
            done += batch.size
            emit(IndexProgress(done, pending.size))
        }
    }

    private suspend fun activeModel(mode: EmbeddingMode): Result<String> = when (mode) {
        EmbeddingMode.ON_DEVICE -> Result.success(onDeviceModelId)
        EmbeddingMode.GEMINI -> geminiDataSource.activeModel()
    }

    override suspend fun search(question: String, mode: EmbeddingMode, limit: Int): Result<RetrievalResult> =
        safeCall {
            val started = nanoTime()
            val queryVector = embedQuery(mode, question).getOrThrow()
            val embedded = nanoTime()
            val store = storeProvider.get()
            val chunks = withContext(dispatchers.io) {
                val box = store.boxFor(KnowledgeChunk::class.java)
                val vectorHits = box.query(vectorProperty(mode).nearestNeighbors(queryVector, CANDIDATES))
                    .build()
                    .use { query -> query.findWithScores().map { VectorHit(it.get().id, it.score.toFloat()) } }
                val keywordHits = keywordHits(box, question)
                val ranking = HybridRanking(maxDistance.getValue(mode))
                    .rank(vectorHits, keywordHits, limit)
                ranking.mapNotNull { hit ->
                    box.get(hit.id)?.let { chunk ->
                        RetrievedChunk(
                            id = chunk.id,
                            documentTitle = chunk.documentTitle,
                            section = chunk.section,
                            text = chunk.text,
                            sourceUrl = chunk.sourceUrl,
                            vectorDistance = hit.vectorDistance,
                            keywordMatches = hit.keywordMatches,
                            fusedScore = hit.fusedScore,
                        )
                    }
                }
            }
            val finished = nanoTime()
            RetrievalResult(
                chunks = chunks,
                embeddingMillis = (embedded - started) / NANOS_PER_MILLI,
                searchMillis = (finished - embedded) / NANOS_PER_MILLI,
            )
        }

    private fun keywordHits(box: Box<KnowledgeChunk>, question: String): List<KeywordHit> {
        val keywords = TextNormalizer.keywords(question)
        if (keywords.isEmpty()) return emptyList()
        val condition = keywords
            .map<String, QueryCondition<KnowledgeChunk>> { KnowledgeChunk_.searchText.contains(it, StringOrder.CASE_SENSITIVE) }
            .reduce { left, right -> left.or(right) }
        return box.query(condition).build().use { it.find() }
            .map { chunk -> KeywordHit(chunk.id, keywords.count { chunk.searchText.contains(it) }) }
            .sortedByDescending { it.matches }
            .take(CANDIDATES)
    }

    private suspend fun embedDocuments(mode: EmbeddingMode, inputs: List<EmbeddingInputModel>): Result<List<FloatArray>> =
        when (mode) {
            EmbeddingMode.ON_DEVICE -> onDeviceDataSource.embedDocuments(inputs)
            EmbeddingMode.GEMINI -> geminiDataSource.embed(inputs, EmbeddingRole.DOCUMENT)
        }

    private suspend fun embedQuery(mode: EmbeddingMode, question: String): Result<FloatArray> =
        when (mode) {
            EmbeddingMode.ON_DEVICE -> onDeviceDataSource.embedQuery(question)
            EmbeddingMode.GEMINI -> geminiDataSource
                .embed(listOf(EmbeddingInputModel(title = "", text = question)), EmbeddingRole.QUERY)
                .map { it.single() }
        }

    private fun vectorProperty(mode: EmbeddingMode): Property<KnowledgeChunk> = when (mode) {
        EmbeddingMode.ON_DEVICE -> KnowledgeChunk_.onDeviceEmbedding
        EmbeddingMode.GEMINI -> KnowledgeChunk_.geminiEmbedding
    }

    private fun batchSize(mode: EmbeddingMode): Int = when (mode) {
        EmbeddingMode.ON_DEVICE -> 4
        EmbeddingMode.GEMINI -> 16
    }

    private fun KnowledgeChunk.vector(mode: EmbeddingMode): FloatArray? = when (mode) {
        EmbeddingMode.ON_DEVICE -> onDeviceEmbedding
        EmbeddingMode.GEMINI -> geminiEmbedding
    }

    private fun KnowledgeChunk.model(mode: EmbeddingMode): String? = when (mode) {
        EmbeddingMode.ON_DEVICE -> onDeviceEmbeddingModel
        EmbeddingMode.GEMINI -> geminiEmbeddingModel
    }

    private fun KnowledgeChunk.setVector(mode: EmbeddingMode, vector: FloatArray?, modelId: String?) {
        when (mode) {
            EmbeddingMode.ON_DEVICE -> {
                onDeviceEmbedding = vector
                onDeviceEmbeddingModel = modelId
            }
            EmbeddingMode.GEMINI -> {
                geminiEmbedding = vector
                geminiEmbeddingModel = modelId
            }
        }
    }

    private fun KnowledgeChunk.embeddingText(): String = "$section\n$text"

    private fun ChunkDraft.toEntity(hash: String) = KnowledgeChunk(
        documentId = documentId,
        documentTitle = documentTitle,
        section = section,
        position = position,
        text = text,
        searchText = TextNormalizer.normalize("$documentTitle $section $text"),
        contentHash = hash,
        sourceUrl = sourceUrl,
    )

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        const val CANDIDATES = 20
        private const val NANOS_PER_MILLI = 1_000_000L
        val DEFAULT_MAX_DISTANCE = mapOf(
            EmbeddingMode.ON_DEVICE to 0.56f,
            EmbeddingMode.GEMINI to 0.29f,
        )
    }
}
