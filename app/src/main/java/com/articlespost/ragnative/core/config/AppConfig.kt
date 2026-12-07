package com.articlespost.ragnative.core.config

import com.articlespost.ragnative.BuildConfig

class AppConfig(
    val proxyBaseUrl: String = BuildConfig.PROXY_URL.trimEnd('/'),
    val embeddingModel: EmbeddingModelSpec = EmbeddingModelSpec.EmbeddingGemma300M,
)

data class EmbeddingModelSpec(
    val fileName: String,
    val url: String,
    val sha256: String,
    val sizeBytes: Long,
) {
    val modelId: String get() = "${fileName.substringBeforeLast('.')}@${sha256.take(12)}"

    companion object {
        val EmbeddingGemma300M = EmbeddingModelSpec(
            fileName = "embedding_gemma.task",
            url = "https://huggingface.co/litert-community/MediaPipe-TextEmbedder-EmbeddingGemma-300M" +
                "/resolve/93c96b51d328c85e4cbbfe3039d3cd9b98d8a55d/embedding_gemma.task",
            sha256 = "913b7a1edc7c7c3d1da3979ec1d0648ed9e0a370f181bb59ab177ca4b97707ad",
            sizeBytes = 183_816_181,
        )
    }
}
