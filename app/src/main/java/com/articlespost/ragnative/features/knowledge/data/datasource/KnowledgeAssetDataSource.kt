package com.articlespost.ragnative.features.knowledge.data.datasource

import android.content.res.AssetManager
import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.result.safeCall
import com.articlespost.ragnative.features.knowledge.data.models.KnowledgeDocumentModel
import kotlinx.coroutines.withContext

open class KnowledgeAssetDataSource(
    private val assets: () -> AssetManager,
    private val dispatchers: AppDispatchers,
    private val folder: String = "knowledge",
) {
    open suspend fun loadDocuments(): Result<List<KnowledgeDocumentModel>> = safeCall {
        withContext(dispatchers.io) {
            val manager = assets()
            manager.list(folder).orEmpty()
                .filter { it.endsWith(".md") }
                .sorted()
                .map { name ->
                    KnowledgeDocumentModel(
                        id = name.removeSuffix(".md"),
                        markdown = manager.open("$folder/$name").bufferedReader().use { it.readText() },
                    )
                }
        }
    }
}
