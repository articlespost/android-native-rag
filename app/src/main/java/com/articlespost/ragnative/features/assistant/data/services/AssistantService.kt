package com.articlespost.ragnative.features.assistant.data.services

import com.articlespost.ragnative.features.assistant.data.repositories.IGenerationRepository
import com.articlespost.ragnative.features.assistant.domain.AnswerEvent
import com.articlespost.ragnative.features.assistant.domain.PromptBuilder
import com.articlespost.ragnative.features.knowledge.data.repositories.IKnowledgeRepository
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class AssistantService(
    private val knowledgeRepository: IKnowledgeRepository,
    private val generationRepository: IGenerationRepository,
    private val promptBuilder: PromptBuilder = PromptBuilder(),
    private val retrievalLimit: Int = 4,
    private val nanoTime: () -> Long = System::nanoTime,
) {
    fun ask(question: String, mode: EmbeddingMode): Flow<AnswerEvent> = flow {
        val retrieval = knowledgeRepository.search(question, mode, retrievalLimit).getOrThrow()
        emit(AnswerEvent.Retrieved(retrieval))
        val prompt = if (retrieval.chunks.isEmpty()) {
            emit(AnswerEvent.GeneralKnowledge)
            promptBuilder.buildGeneral(question)
        } else {
            promptBuilder.build(question, retrieval.chunks)
        }
        val started = nanoTime()
        var firstTokenMillis: Long? = null
        generationRepository.streamAnswer(prompt).collect { delta ->
            if (firstTokenMillis == null) firstTokenMillis = (nanoTime() - started) / 1_000_000L
            emit(AnswerEvent.Delta(delta))
        }
        emit(AnswerEvent.Completed(firstTokenMillis, (nanoTime() - started) / 1_000_000L))
    }
}
