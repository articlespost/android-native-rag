package com.articlespost.ragnative.features.assistant.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.articlespost.ragnative.R
import com.articlespost.ragnative.features.assistant.presentation.state.AssistantUiState
import com.articlespost.ragnative.features.assistant.presentation.state.ChatEntry
import com.articlespost.ragnative.features.assistant.presentation.viewmodel.AssistantViewModel
import com.articlespost.ragnative.features.knowledge.domain.EmbeddingMode

@Composable
fun AssistantRoute(viewModel: AssistantViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AssistantScreen(
        state = state,
        onModeSelected = viewModel::selectMode,
        onRetry = viewModel::prepare,
        onDownloadModel = viewModel::downloadModel,
        onAsk = viewModel::ask,
        onStop = viewModel::stop,
    )
}

@Composable
fun AssistantScreen(
    state: AssistantUiState,
    onModeSelected: (EmbeddingMode) -> Unit,
    onRetry: () -> Unit,
    onDownloadModel: () -> Unit,
    onAsk: (String) -> Unit,
    onStop: () -> Unit,
) {
    var question by rememberSaveable { mutableStateOf("") }
    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.screen_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.screen_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            ModeSelector(state.mode, enabled = !state.isAnswering, onModeSelected = onModeSelected)
            Spacer(Modifier.height(12.dp))
            IndexStatusCard(state.indexState, onRetry = onRetry, onDownloadModel = onDownloadModel)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.entries.isEmpty()) {
                    EmptyState(enabled = state.canAsk, onSuggestion = onAsk)
                } else {
                    ChatList(state.entries)
                }
            }
            Composer(
                question = question,
                onQuestionChange = { question = it },
                canSend = state.canAsk && question.isNotBlank(),
                isAnswering = state.isAnswering,
                onSend = {
                    onAsk(question)
                    question = ""
                },
                onStop = onStop,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSelector(mode: EmbeddingMode, enabled: Boolean, onModeSelected: (EmbeddingMode) -> Unit) {
    val labels = mapOf(
        EmbeddingMode.ON_DEVICE to stringResource(R.string.mode_on_device),
        EmbeddingMode.GEMINI to stringResource(R.string.mode_gemini),
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        EmbeddingMode.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == mode,
                onClick = { onModeSelected(option) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index, EmbeddingMode.entries.size),
            ) {
                Text(labels.getValue(option))
            }
        }
    }
}

@Composable
private fun EmptyState(enabled: Boolean, onSuggestion: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.empty_message),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        ) {
            Text(
                stringResource(R.string.empty_topics),
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        stringArrayResource(R.array.suggestions).forEach { suggestion ->
            SuggestionChip(
                onClick = { onSuggestion(suggestion) },
                label = { Text(suggestion) },
                enabled = enabled,
            )
        }
    }
}

@Composable
private fun ChatList(entries: List<ChatEntry>) {
    val listState = rememberLazyListState()
    val last = entries.lastOrNull()
    val lastLength = (last as? ChatEntry.Answer)?.text?.length ?: 0
    LaunchedEffect(entries.size, lastLength) {
        if (entries.isNotEmpty()) listState.scrollToItem(entries.lastIndex, Int.MAX_VALUE)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(entries, key = { it.id }) { entry ->
            when (entry) {
                is ChatEntry.Question -> QuestionBubble(entry.text)
                is ChatEntry.Answer -> AnswerCard(entry)
            }
        }
    }
}

@Composable
private fun Composer(
    question: String,
    onQuestionChange: (String) -> Unit,
    canSend: Boolean,
    isAnswering: Boolean,
    onSend: () -> Unit,
    onStop: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = question,
            onValueChange = { if (it.length <= AssistantViewModel.MAX_QUESTION_LENGTH) onQuestionChange(it) },
            modifier = Modifier.weight(1f),
            placeholder = { Text(stringResource(R.string.question_hint)) },
            maxLines = 4,
        )
        Spacer(Modifier.width(8.dp))
        if (isAnswering) {
            FilledTonalButton(onClick = onStop) { Text(stringResource(R.string.action_stop)) }
        } else {
            Button(onClick = onSend, enabled = canSend) { Text(stringResource(R.string.action_send)) }
        }
    }
}
