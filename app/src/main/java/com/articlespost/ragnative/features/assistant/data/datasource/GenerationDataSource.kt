package com.articlespost.ragnative.features.assistant.data.datasource

import com.articlespost.ragnative.core.errors.RemoteServiceException
import com.articlespost.ragnative.core.network.AppJson
import com.articlespost.ragnative.core.network.HttpTransport
import com.articlespost.ragnative.features.assistant.data.models.CompletionChunkModel
import com.articlespost.ragnative.features.assistant.data.models.CompletionRequestModel
import com.articlespost.ragnative.features.assistant.data.models.RemoteErrorModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

open class GenerationDataSource(
    private val transport: HttpTransport,
    private val baseUrl: String,
) {
    open fun streamCompletion(prompt: String): Flow<String> = flow {
        var finished = false
        val body = AppJson.encodeToString(CompletionRequestModel(prompt))
        transport.postForEvents("$baseUrl/v1/completions:stream", body).collect { event ->
            when (event.event) {
                null, "message" -> AppJson.decodeFromString<CompletionChunkModel>(event.data).text?.let { emit(it) }
                "error" -> throw RemoteServiceException(AppJson.decodeFromString<RemoteErrorModel>(event.data).code)
                "done" -> finished = true
            }
        }
        if (!finished) throw RemoteServiceException(RemoteServiceException.INTERRUPTED)
    }
}
