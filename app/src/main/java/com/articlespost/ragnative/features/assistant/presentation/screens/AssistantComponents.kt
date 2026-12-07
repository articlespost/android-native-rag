package com.articlespost.ragnative.features.assistant.presentation.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.articlespost.ragnative.R
import com.articlespost.ragnative.features.assistant.presentation.state.AnswerMetrics
import com.articlespost.ragnative.features.assistant.presentation.state.AnswerStatus
import com.articlespost.ragnative.features.assistant.presentation.state.ChatEntry
import com.articlespost.ragnative.features.knowledge.domain.IndexState
import com.articlespost.ragnative.features.knowledge.domain.RetrievedChunk

private const val BYTES_PER_MB = 1024 * 1024

@Composable
fun IndexStatusCard(state: IndexState, onRetry: () -> Unit, onDownloadModel: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (state) {
                IndexState.Idle -> Text(stringResource(R.string.index_idle))
                IndexState.Syncing -> {
                    Text(stringResource(R.string.index_syncing))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                is IndexState.ModelMissing -> {
                    Text(stringResource(R.string.index_model_missing, (state.sizeBytes / BYTES_PER_MB).toInt()))
                    OutlinedButton(onClick = onDownloadModel) { Text(stringResource(R.string.index_download_action)) }
                }
                is IndexState.Downloading -> {
                    Text(
                        stringResource(
                            R.string.index_downloading,
                            (state.downloadedBytes / BYTES_PER_MB).toInt(),
                            (state.totalBytes / BYTES_PER_MB).toInt(),
                        ),
                    )
                    LinearProgressIndicator(
                        progress = { state.downloadedBytes.toFloat() / state.totalBytes.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is IndexState.Indexing -> {
                    Text(stringResource(R.string.index_indexing, state.done, state.total))
                    LinearProgressIndicator(
                        progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is IndexState.Ready -> Text(
                    if (state.indexedNow > 0) {
                        stringResource(
                            R.string.index_ready_with_time,
                            state.chunkCount,
                            state.indexedNow,
                            formatMillis(state.elapsedMillis),
                        )
                    } else {
                        stringResource(R.string.index_ready, state.chunkCount)
                    },
                )
                is IndexState.Failed -> {
                    Text(stringResource(R.string.index_failed, stringResource(state.reason.messageRes())))
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
    }
}

@Composable
fun QuestionBubble(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Text(text, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun AnswerCard(answer: ChatEntry.Answer) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (answer.status) {
                AnswerStatus.SEARCHING -> StatusText(stringResource(R.string.answer_searching))
                AnswerStatus.FAILED -> Text(
                    stringResource(
                        R.string.answer_failed,
                        answer.failure?.let { stringResource(it.messageRes()) }.orEmpty(),
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Unit
            }
            if (!answer.grounded) GeneralKnowledgeLabel()
            if (answer.text.isNotEmpty()) {
                Text(simpleMarkdown(answer.text), style = MaterialTheme.typography.bodyLarge)
            }
            if (answer.status == AnswerStatus.WRITING && answer.text.isEmpty()) {
                StatusText(stringResource(R.string.answer_writing))
            }
            if (answer.status == AnswerStatus.STOPPED) StatusText(stringResource(R.string.answer_stopped))
            if (answer.sources.isNotEmpty()) Sources(answer.sources)
            if (answer.metrics.embeddingMillis != null) Metrics(answer.metrics)
        }
    }
}

@Composable
private fun GeneralKnowledgeLabel() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Text(
            stringResource(R.string.answer_general_knowledge),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
    }
}

@Composable
private fun Sources(sources: List<RetrievedChunk>) {
    val uriHandler = LocalUriHandler.current
    Text(stringResource(R.string.answer_sources), style = MaterialTheme.typography.labelLarge)
    sources.forEachIndexed { index, source ->
        val details = listOfNotNull(
            source.vectorDistance?.let { stringResource(R.string.source_distance, it) },
            source.keywordMatches.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.source_keywords, it, it) },
        ).joinToString(" · ")
        Column {
            Text(
                stringResource(R.string.source_label, index + 1, source.documentTitle, source.section),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            if (details.isNotEmpty()) StatusText(details)
            source.sourceUrl?.let { url ->
                Text(
                    url,
                    modifier = Modifier.clickable { uriHandler.openUri(url) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun Metrics(metrics: AnswerMetrics) {
    StatusText(
        stringResource(
            R.string.answer_metrics,
            metrics.embeddingMillis.orDash(),
            metrics.searchMillis.orDash(),
            metrics.firstTokenMillis.orDash(),
            metrics.generationMillis.orDash(),
        ),
    )
}

@Composable
private fun StatusText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Long?.orDash(): String = this?.let { formatMillis(it) } ?: stringResource(R.string.metric_empty)

@Composable
private fun formatMillis(millis: Long): String =
    if (millis < 1000) {
        stringResource(R.string.metric_millis, millis)
    } else {
        stringResource(R.string.metric_seconds, millis / 1000.0)
    }

private fun simpleMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    text.lines().forEachIndexed { index, rawLine ->
        if (index > 0) append('\n')
        val line = when {
            rawLine.startsWith("* ") || rawLine.startsWith("- ") -> "• " + rawLine.drop(2)
            else -> rawLine
        }
        line.split("**").forEachIndexed { boldIndex, boldPart ->
            val weight = if (boldIndex % 2 == 1) FontWeight.SemiBold else null
            boldPart.split("`").forEachIndexed { codeIndex, codePart ->
                val family = if (codeIndex % 2 == 1) FontFamily.Monospace else null
                val italics = if (codeIndex % 2 == 1) listOf(codePart) else codePart.split("*")
                italics.forEachIndexed { italicIndex, part ->
                    val style = if (italicIndex % 2 == 1) FontStyle.Italic else null
                    withStyle(SpanStyle(fontWeight = weight, fontFamily = family, fontStyle = style)) { append(part) }
                }
            }
        }
    }
}
