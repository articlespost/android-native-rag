package com.articlespost.ragnative.core.di

import android.content.Context
import com.articlespost.ragnative.core.config.AppConfig
import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.database.ObjectBoxStoreProvider
import com.articlespost.ragnative.core.network.HttpTransport
import com.articlespost.ragnative.features.assistant.data.datasource.GenerationDataSource
import com.articlespost.ragnative.features.assistant.data.repositories.GenerationRepositoryImpl
import com.articlespost.ragnative.features.assistant.data.services.AssistantService
import com.articlespost.ragnative.features.knowledge.data.datasource.EmbeddingModelDownloadDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.GeminiEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.KnowledgeAssetDataSource
import com.articlespost.ragnative.features.knowledge.data.datasource.OnDeviceEmbeddingDataSource
import com.articlespost.ragnative.features.knowledge.data.entities.MyObjectBox
import com.articlespost.ragnative.features.knowledge.data.repositories.EmbeddingModelRepositoryImpl
import com.articlespost.ragnative.features.knowledge.data.repositories.KnowledgeRepositoryImpl
import com.articlespost.ragnative.features.knowledge.data.services.IndexingService
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val config = AppConfig()
    private val dispatchers = AppDispatchers()
    private val transport = HttpTransport(dispatchers)
    private val modelFile: () -> File = {
        File(appContext.noBackupFilesDir, "models/${config.embeddingModel.fileName}")
    }

    private val storeProvider = ObjectBoxStoreProvider(dispatchers) {
        MyObjectBox.builder().androidContext(appContext).build()
    }

    private val knowledgeRepository = KnowledgeRepositoryImpl(
        storeProvider = storeProvider,
        assetDataSource = KnowledgeAssetDataSource({ appContext.assets }, dispatchers),
        onDeviceDataSource = OnDeviceEmbeddingDataSource(modelFile, dispatchers) { file ->
            TextEmbedder.createFromFile(appContext, file)
        },
        geminiDataSource = GeminiEmbeddingDataSource(transport, config.proxyBaseUrl),
        onDeviceModelId = config.embeddingModel.modelId,
        dispatchers = dispatchers,
    )

    private val modelRepository = EmbeddingModelRepositoryImpl(
        spec = config.embeddingModel,
        modelFile = modelFile,
        downloadDataSource = EmbeddingModelDownloadDataSource(dispatchers),
        dispatchers = dispatchers,
    )

    val indexingService = IndexingService(knowledgeRepository, modelRepository)

    val assistantService = AssistantService(
        knowledgeRepository = knowledgeRepository,
        generationRepository = GenerationRepositoryImpl(GenerationDataSource(transport, config.proxyBaseUrl)),
    )
}
