package com.articlespost.ragnative.features.assistant.data.models

import kotlinx.serialization.Serializable

@Serializable
data class CompletionRequestModel(val prompt: String)

@Serializable
data class CompletionChunkModel(val text: String? = null)

@Serializable
data class RemoteErrorModel(val code: String = "unknown")
