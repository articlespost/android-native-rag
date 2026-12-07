package com.articlespost.ragnative.features.knowledge.data.repositories

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.database.ObjectBoxStoreProvider
import com.articlespost.ragnative.features.knowledge.data.entities.MyObjectBox
import com.articlespost.ragnative.features.knowledge.data.models.EmbeddingRole
import com.articlespost.ragnative.features.knowledge.data.models.KnowledgeDocumentModel
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.testing.FakeAssetDataSource
import com.articlespost.ragnative.testing.FakeGeminiEmbeddings
import com.articlespost.ragnative.testing.FakeOnDeviceEmbeddings
import com.articlespost.ragnative.testing.KnowledgeFixtures
import io.objectbox.BoxStore
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class KnowledgeRepositoryImplTest {
    private val testScope = TestScope()
    private val dispatchers = StandardTestDispatcher(testScope.testScheduler).let { AppDispatchers(io = it, default = it) }
    private lateinit var store: BoxStore
    private lateinit var assets: FakeAssetDataSource
    private lateinit var onDevice: FakeOnDeviceEmbeddings
    private lateinit var gemini: FakeGeminiEmbeddings
    private lateinit var repository: KnowledgeRepositoryImpl

    @Before
    fun setUp() {
        store = MyObjectBox.builder().inMemory("test-${UUID.randomUUID()}").build()
        assets = FakeAssetDataSource(KnowledgeFixtures.realDocuments())
        onDevice = FakeOnDeviceEmbeddings()
        gemini = FakeGeminiEmbeddings()
        repository = KnowledgeRepositoryImpl(
            storeProvider = ObjectBoxStoreProvider(dispatchers) { store },
            assetDataSource = assets,
            onDeviceDataSource = onDevice,
            geminiDataSource = gemini,
            onDeviceModelId = "embedding_gemma@teste",
            dispatchers = dispatchers,
        )
    }

    @After
    fun tearDown() {
        store.close()
        store.deleteAllFiles()
    }

    @Test
    fun `indexa os documentos e encontra o trecho certo pela busca vetorial`() = testScope.runTest {
        val chunkCount = repository.syncDocuments().getOrThrow()
        val progress = repository.embedPending(EmbeddingMode.ON_DEVICE).toList()

        assertEquals(chunkCount, progress.last().done)
        assertEquals(chunkCount, onDevice.embeddedDocuments)

        val result = repository.search("Qual dispatcher usar para trabalho pesado de CPU?", EmbeddingMode.ON_DEVICE, 4)
            .getOrThrow()
        val best = result.chunks.first()
        assertEquals("Coroutines e Flow no Kotlin", best.documentTitle)
        assertEquals("Dispatchers", best.section)
        assertTrue("Dispatchers.Default" in best.text)
        assertEquals("https://developer.android.com/kotlin/coroutines", best.sourceUrl)
        assertTrue(best.vectorDistance!! < 0.75f)
        assertTrue(result.chunks.size <= 4)
    }

    @Test
    fun `pergunta fora dos documentos nao traz nenhum trecho`() = testScope.runTest {
        repository.syncDocuments().getOrThrow()
        repository.embedPending(EmbeddingMode.ON_DEVICE).toList()

        val result = repository.search("Qual a capital da Austrália?", EmbeddingMode.ON_DEVICE, 4).getOrThrow()

        assertTrue(result.chunks.isEmpty())
    }

    @Test
    fun `cada modo tem o seu indice e o Gemini recebe consulta com o papel certo`() = testScope.runTest {
        repository.syncDocuments().getOrThrow()
        repository.embedPending(EmbeddingMode.ON_DEVICE).toList()

        val geminiProgress = repository.embedPending(EmbeddingMode.GEMINI).toList()
        assertEquals(onDevice.embeddedDocuments, geminiProgress.last().total)

        repository.search("rememberSaveable recomposição", EmbeddingMode.GEMINI, 4).getOrThrow()
        assertEquals(EmbeddingRole.QUERY, gemini.roles.last())
        assertTrue(gemini.roles.dropLast(1).all { it == EmbeddingRole.DOCUMENT })
    }

    @Test
    fun `sincronizar de novo so reindexa o documento que mudou`() = testScope.runTest {
        repository.syncDocuments().getOrThrow()
        repository.embedPending(EmbeddingMode.ON_DEVICE).toList()
        val firstRound = onDevice.embeddedDocuments

        repository.syncDocuments().getOrThrow()
        assertEquals(0, repository.embedPending(EmbeddingMode.ON_DEVICE).toList().last().total)

        val changed = assets.documents.map { document ->
            if (document.id == "flutter") {
                KnowledgeDocumentModel(document.id, document.markdown + "\n\n## Novo\n\nSeção nova de teste.\n")
            } else {
                document
            }
        }
        assets.documents = changed
        repository.syncDocuments().getOrThrow()
        val reindexed = repository.embedPending(EmbeddingMode.ON_DEVICE).toList().last().total

        val changedChunks = changed.single { it.id == "flutter" }.let {
            com.articlespost.ragnative.features.knowledge.domain.TextChunker().split(it.id, it.markdown).size
        }
        assertEquals(changedChunks, reindexed)
        assertTrue(onDevice.embeddedDocuments == firstRound + reindexed)
    }

    @Test
    fun `trocar o modelo de embedding no proxy reindexa todos os trechos`() = testScope.runTest {
        val chunkCount = repository.syncDocuments().getOrThrow()
        repository.embedPending(EmbeddingMode.GEMINI).toList()
        assertEquals(0, repository.embedPending(EmbeddingMode.GEMINI).toList().last().total)

        gemini.model = "gemini-embedding-001@768"

        assertEquals(chunkCount, repository.embedPending(EmbeddingMode.GEMINI).toList().last().total)
        assertEquals(chunkCount * 2, gemini.embeddedDocuments)
    }

    @Test
    fun `falha do embedding vira Result de falha, sem derrubar o app`() = testScope.runTest {
        repository.syncDocuments().getOrThrow()
        onDevice.failure = IllegalStateException("modelo indisponível")

        val result = repository.search("flutter", EmbeddingMode.ON_DEVICE, 4)

        assertTrue(result.isFailure)
    }
}
