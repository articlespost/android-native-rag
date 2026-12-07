package com.articlespost.ragnative.features.assistant.domain

import com.articlespost.ragnative.features.knowledge.domain.RetrievalResult

sealed interface AnswerEvent {
    data class Retrieved(val retrieval: RetrievalResult) : AnswerEvent
    data object GeneralKnowledge : AnswerEvent
    data class Delta(val text: String) : AnswerEvent
    data class Completed(val firstTokenMillis: Long?, val generationMillis: Long) : AnswerEvent
}
