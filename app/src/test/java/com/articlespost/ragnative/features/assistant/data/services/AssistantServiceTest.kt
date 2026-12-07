package com.articlespost.ragnative.features.assistant.data.services

import com.articlespost.ragnative.features.assistant.domain.AnswerEvent
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.testing.FakeGenerationRepository
import com.articlespost.ragnative.testing.FakeKnowledgeRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantServiceTest {
    private val knowledge = FakeKnowledgeRepository()
    private val generation = FakeGenerationRepository()
    private val service = AssistantService(knowledge, generation)

    @Test
    fun `busca, monta o prompt com os trechos e repassa a resposta em streaming`() = runTest {
        val events = service.ask("O ViewModel sobrevive à rotação?", EmbeddingMode.GEMINI).toList()

        assertTrue(events.first() is AnswerEvent.Retrieved)
        assertFalse(events.contains(AnswerEvent.GeneralKnowledge))
        assertEquals(listOf("Sim, o ViewModel ", "sobrevive [1]."), events.filterIsInstance<AnswerEvent.Delta>().map { it.text })
        assertTrue(events.last() is AnswerEvent.Completed)
        assertEquals(listOf(EmbeddingMode.GEMINI), knowledge.searchedModes)
        assertTrue(generation.prompts.single().contains("[1] Ciclo de Vida no Android > Mudanças de configuração"))
    }

    @Test
    fun `sem trecho relevante, responde com o conhecimento geral e avisa`() = runTest {
        knowledge.chunks = emptyList()

        val events = service.ask("O que é Kubernetes?", EmbeddingMode.ON_DEVICE).toList()

        assertEquals(AnswerEvent.GeneralKnowledge, events[1])
        assertTrue(events.last() is AnswerEvent.Completed)
        assertFalse(generation.prompts.single().contains("<trechos>"))
        assertTrue(generation.prompts.single().contains("conhecimento geral"))
    }
}
