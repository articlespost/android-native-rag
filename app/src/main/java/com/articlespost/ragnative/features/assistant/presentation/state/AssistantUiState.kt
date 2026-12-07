package com.articlespost.ragnative.features.assistant.presentation.state

import com.articlespost.ragnative.core.errors.FailureReason
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexState
import com.articlespost.ragnative.features.knowledge.domain.RetrievedChunk

data class AssistantUiState(
    val mode: EmbeddingMode = EmbeddingMode.ON_DEVICE,
    val indexStates: Map<EmbeddingMode, IndexState> = EmbeddingMode.entries.associateWith { IndexState.Idle },
    val entries: List<ChatEntry> = emptyList(),
    val isAnswering: Boolean = false,
) {
    val indexState: IndexState get() = indexStates.getValue(mode)
    val canAsk: Boolean get() = indexState is IndexState.Ready && !isAnswering
}

sealed interface ChatEntry {
    val id: Long

    data class Question(override val id: Long, val text: String) : ChatEntry

    data class Answer(
        override val id: Long,
        val mode: EmbeddingMode,
        val text: String = "",
        val grounded: Boolean = true,
        val status: AnswerStatus = AnswerStatus.SEARCHING,
        val sources: List<RetrievedChunk> = emptyList(),
        val metrics: AnswerMetrics = AnswerMetrics(),
        val failure: FailureReason? = null,
    ) : ChatEntry
}

enum class AnswerStatus { SEARCHING, WRITING, DONE, STOPPED, FAILED }

data class AnswerMetrics(
    val embeddingMillis: Long? = null,
    val searchMillis: Long? = null,
    val firstTokenMillis: Long? = null,
    val generationMillis: Long? = null,
)
