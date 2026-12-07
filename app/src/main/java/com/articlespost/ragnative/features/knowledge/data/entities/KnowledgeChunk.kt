package com.articlespost.ragnative.features.knowledge.data.entities

import io.objectbox.annotation.Entity
import io.objectbox.annotation.HnswIndex
import io.objectbox.annotation.Id
import io.objectbox.annotation.Index
import io.objectbox.annotation.VectorDistanceType

@Entity
class KnowledgeChunk(
    @Id var id: Long = 0,
    @Index var documentId: String = "",
    var documentTitle: String = "",
    var section: String = "",
    var position: Int = 0,
    var text: String = "",
    var searchText: String = "",
    var contentHash: String = "",
    @HnswIndex(dimensions = 768, distanceType = VectorDistanceType.COSINE)
    var onDeviceEmbedding: FloatArray? = null,
    @HnswIndex(dimensions = 768, distanceType = VectorDistanceType.COSINE)
    var geminiEmbedding: FloatArray? = null,
    var onDeviceEmbeddingModel: String? = null,
    var geminiEmbeddingModel: String? = null,
    var sourceUrl: String? = null,
)
