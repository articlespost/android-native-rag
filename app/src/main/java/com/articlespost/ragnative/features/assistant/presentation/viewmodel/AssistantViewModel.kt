package com.articlespost.ragnative.features.assistant.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.articlespost.ragnative.core.errors.FailureReason
import com.articlespost.ragnative.core.errors.toFailureReason
import com.articlespost.ragnative.features.assistant.data.services.AssistantService
import com.articlespost.ragnative.features.assistant.domain.AnswerEvent
import com.articlespost.ragnative.features.assistant.presentation.state.AnswerStatus
import com.articlespost.ragnative.features.assistant.presentation.state.AssistantUiState
import com.articlespost.ragnative.features.assistant.presentation.state.ChatEntry
import com.articlespost.ragnative.features.knowledge.data.services.IndexingService
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode
import com.articlespost.ragnative.features.knowledge.domain.IndexState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AssistantViewModel(
    private val indexingService: IndexingService,
    private val assistantService: AssistantService,
) : ViewModel() {

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    private var indexingJob: Job? = null
    private var answerJob: Job? = null
    private var nextId = 0L

    init {
        prepare()
    }

    fun selectMode(mode: EmbeddingMode) {
        if (_state.value.isAnswering || _state.value.mode == mode) return
        _state.update { it.copy(mode = mode) }
        if (_state.value.indexState !is IndexState.Ready) prepare()
    }

    fun prepare() {
        val mode = _state.value.mode
        indexingJob?.cancel()
        indexingJob = viewModelScope.launch {
            indexingService.prepare(mode)
                .catch { error -> emit(IndexState.Failed(error.toFailureReason(mode))) }
                .collect { setIndexState(mode, it) }
        }
    }

    fun downloadModel() {
        indexingJob?.cancel()
        indexingJob = viewModelScope.launch {
            var completed = true
            indexingService.installModel()
                .catch { error ->
                    completed = false
                    emit(IndexState.Failed(error.toDownloadFailure()))
                }
                .collect { setIndexState(EmbeddingMode.ON_DEVICE, it) }
            if (completed && _state.value.mode == EmbeddingMode.ON_DEVICE) prepare()
        }
    }

    fun ask(question: String) {
        val trimmed = question.trim()
        val current = _state.value
        if (trimmed.isEmpty() || trimmed.length > MAX_QUESTION_LENGTH || !current.canAsk) return
        val mode = current.mode
        val answerId = nextId + 1
        _state.update {
            it.copy(
                entries = it.entries + ChatEntry.Question(nextId, trimmed) + ChatEntry.Answer(answerId, mode),
                isAnswering = true,
            )
        }
        nextId += 2
        answerJob = viewModelScope.launch {
            assistantService.ask(trimmed, mode)
                .catch { error ->
                    updateAnswer(answerId) { it.copy(status = AnswerStatus.FAILED, failure = error.toFailureReason(mode)) }
                }
                .collect { event -> onAnswerEvent(answerId, event) }
            _state.update { it.copy(isAnswering = false) }
        }
    }

    fun stop() {
        val job = answerJob ?: return
        job.cancel()
        _state.update { state ->
            state.copy(
                isAnswering = false,
                entries = state.entries.map { entry ->
                    if (entry is ChatEntry.Answer && entry.status in ACTIVE_STATUSES) {
                        entry.copy(status = AnswerStatus.STOPPED)
                    } else {
                        entry
                    }
                },
            )
        }
    }

    private fun onAnswerEvent(answerId: Long, event: AnswerEvent) {
        when (event) {
            is AnswerEvent.Retrieved -> updateAnswer(answerId) {
                it.copy(
                    sources = event.retrieval.chunks,
                    metrics = it.metrics.copy(
                        embeddingMillis = event.retrieval.embeddingMillis,
                        searchMillis = event.retrieval.searchMillis,
                    ),
                    status = AnswerStatus.WRITING,
                )
            }
            AnswerEvent.GeneralKnowledge -> updateAnswer(answerId) { it.copy(grounded = false) }
            is AnswerEvent.Delta -> updateAnswer(answerId) { it.copy(text = it.text + event.text) }
            is AnswerEvent.Completed -> updateAnswer(answerId) {
                it.copy(
                    status = AnswerStatus.DONE,
                    metrics = it.metrics.copy(
                        firstTokenMillis = event.firstTokenMillis,
                        generationMillis = event.generationMillis,
                    ),
                )
            }
        }
    }

    private fun updateAnswer(answerId: Long, transform: (ChatEntry.Answer) -> ChatEntry.Answer) {
        _state.update { state ->
            state.copy(
                entries = state.entries.map { entry ->
                    if (entry is ChatEntry.Answer && entry.id == answerId) transform(entry) else entry
                },
            )
        }
    }

    private fun setIndexState(mode: EmbeddingMode, indexState: IndexState) {
        _state.update { it.copy(indexStates = it.indexStates + (mode to indexState)) }
    }

    private fun Throwable.toFailureReason(mode: EmbeddingMode): FailureReason {
        val reason = toFailureReason()
        return if (mode == EmbeddingMode.ON_DEVICE && reason == FailureReason.UNEXPECTED) {
            FailureReason.ON_DEVICE_EMBEDDING
        } else {
            reason
        }
    }

    private fun Throwable.toDownloadFailure(): FailureReason = when (val reason = toFailureReason()) {
        FailureReason.MODEL_INTEGRITY, FailureReason.INSUFFICIENT_STORAGE -> reason
        else -> FailureReason.DOWNLOAD_FAILED
    }

    companion object {
        const val MAX_QUESTION_LENGTH = 500
        private val ACTIVE_STATUSES = setOf(AnswerStatus.SEARCHING, AnswerStatus.WRITING)
    }
}
