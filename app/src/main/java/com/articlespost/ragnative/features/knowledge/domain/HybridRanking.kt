package com.articlespost.ragnative.features.knowledge.domain

data class VectorHit(val id: Long, val distance: Float)

data class KeywordHit(val id: Long, val matches: Int)

data class RankedHit(val id: Long, val vectorDistance: Float?, val keywordMatches: Int, val fusedScore: Double)

class HybridRanking(
    private val maxDistance: Float,
    private val minKeywordMatches: Int = 2,
    private val rrfK: Int = 60,
) {
    fun rank(vectorHits: List<VectorHit>, keywordHits: List<KeywordHit>, limit: Int): List<RankedHit> {
        val relevantVectors = vectorHits.filter { it.distance <= maxDistance }.sortedBy { it.distance }
        val relevantKeywords = keywordHits
            .filter { it.matches >= minKeywordMatches }
            .sortedByDescending { it.matches }
        val scores = LinkedHashMap<Long, Double>()
        listOf(relevantVectors.map { it.id }, relevantKeywords.map { it.id }).forEach { ranking ->
            ranking.forEachIndexed { index, id ->
                scores[id] = (scores[id] ?: 0.0) + 1.0 / (rrfK + index + 1)
            }
        }
        val distances = vectorHits.associate { it.id to it.distance }
        val matches = keywordHits.associate { it.id to it.matches }
        return scores.entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { (id, score) -> RankedHit(id, distances[id], matches[id] ?: 0, score) }
    }
}
