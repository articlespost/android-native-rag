package com.articlespost.ragnative.features.assistant.presentation.viewmodel

import com.articlespost.ragnative.core.errors.FailureReason
import com.articlespost.ragnative.features.assistant.data.services.AssistantService
import com.articlespost.ragnative.features.assistant.presentation.state.AnswerStatus
import com.articlespost.ragnative.features.assistant.presentation.state.ChatEntry
import com.articlespost.ragnative.features.knowledge.data.services.IndexingService
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexState
import com.articlespost.ragnative.testing.FakeGenerationRepository
import com.articlespost.ragnative.testing.FakeKnowledgeRepository
import com.articlespost.ragnative.testing.FakeModelRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.ConnectException

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val knowledge = FakeKnowledgeRepository()
    private val generation = FakeGenerationRepository()
    private val model = FakeModelRepository(installed = true)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = AssistantViewModel(
        IndexingService(knowledge, model),
        AssistantService(knowledge, generation),
    )

    private fun AssistantViewModel.lastAnswer() = state.value.entries.filterIsInstance<ChatEntry.Answer>().last()

    @Test
    fun `prepara o indice ao abrir e responde com fontes e metricas`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        val ready = viewModel.state.value.indexState as IndexState.Ready
        assertEquals(10, ready.chunkCount)
        assertEquals(3, ready.indexedNow)

        viewModel.ask("  O ViewModel sobrevive à rotação?  ")
        advanceUntilIdle()

        val answer = viewModel.lastAnswer()
        assertEquals("Sim, o ViewModel sobrevive [1].", answer.text)
        assertTrue(answer.grounded)
        assertEquals(AnswerStatus.DONE, answer.status)
        assertEquals(1, answer.sources.size)
        assertEquals(12L, answer.metrics.embeddingMillis)
        assertEquals("O ViewModel sobrevive à rotação?", (viewModel.state.value.entries.first() as ChatEntry.Question).text)
        assertFalse(viewModel.state.value.isAnswering)
    }

    @Test
    fun `sem modelo no aparelho pede o download e depois indexa`() = runTest(dispatcher) {
        model.installed = false
        val viewModel = viewModel()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.indexState is IndexState.ModelMissing)

        viewModel.downloadModel()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.indexState is IndexState.Ready)
    }

    @Test
    fun `parar a resposta cancela o streaming e marca como interrompida`() = runTest(dispatcher) {
        generation.hangAfterFirst = true
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.ask("Quantos dias de home office?")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isAnswering)

        viewModel.stop()
        advanceUntilIdle()

        assertEquals(AnswerStatus.STOPPED, viewModel.lastAnswer().status)
        assertEquals("Sim, o ViewModel ", viewModel.lastAnswer().text)
        assertFalse(viewModel.state.value.isAnswering)
    }

    @Test
    fun `proxy desligado vira mensagem clara no modo Gemini`() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.selectMode(EmbeddingMode.GEMINI)
        advanceUntilIdle()
        knowledge.searchFailure = ConnectException("Connection refused")

        viewModel.ask("Quantos dias de home office?")
        advanceUntilIdle()

        assertEquals(AnswerStatus.FAILED, viewModel.lastAnswer().status)
        assertEquals(FailureReason.PROXY_UNAVAILABLE, viewModel.lastAnswer().failure)
    }

    @Test
    fun `sem trecho relevante, marca a resposta como conhecimento geral`() = runTest(dispatcher) {
        knowledge.chunks = emptyList()
        generation.deltas = listOf("Kubernetes orquestra contêineres.")
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.ask("O que é Kubernetes?")
        advanceUntilIdle()

        val answer = viewModel.lastAnswer()
        assertFalse(answer.grounded)
        assertTrue(answer.sources.isEmpty())
        assertEquals(AnswerStatus.DONE, answer.status)
        assertEquals("Kubernetes orquestra contêineres.", answer.text)
    }

    @Test
    fun `ignora pergunta vazia ou enquanto o indice nao esta pronto`() = runTest(dispatcher) {
        model.installed = false
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.ask("Quantos dias de home office?")
        viewModel.ask("   ")

        assertTrue(viewModel.state.value.entries.isEmpty())
    }
}
