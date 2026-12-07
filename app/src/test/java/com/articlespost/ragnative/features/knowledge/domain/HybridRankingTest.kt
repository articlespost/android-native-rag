package com.articlespost.ragnative.features.knowledge.domain

import com.articlespost.ragnative.core.text.TextNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridRankingTest {
    private val ranking = HybridRanking(maxDistance = 0.6f, minKeywordMatches = 2)

    @Test
    fun `quem aparece nas duas listas sobe no ranking`() {
        val result = ranking.rank(
            vectorHits = listOf(VectorHit(1, 0.10f), VectorHit(2, 0.20f), VectorHit(3, 0.30f)),
            keywordHits = listOf(KeywordHit(3, 4), KeywordHit(4, 3)),
            limit = 3,
        )

        assertEquals(listOf(3L, 1L, 2L), result.map { it.id })
        assertEquals(0.30f, result.first().vectorDistance)
        assertEquals(4, result.first().keywordMatches)
    }

    @Test
    fun `descarta vetores distantes e palavras-chave fracas`() {
        val result = ranking.rank(
            vectorHits = listOf(VectorHit(1, 0.9f)),
            keywordHits = listOf(KeywordHit(2, 1)),
            limit = 4,
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun `palavras-chave fortes entram mesmo sem vetor proximo`() {
        val result = ranking.rank(emptyList(), listOf(KeywordHit(7, 3)), limit = 4)

        assertEquals(7L, result.single().id)
        assertEquals(null, result.single().vectorDistance)
    }

    @Test
    fun `normaliza acentos e remove palavras vazias`() {
        assertEquals(listOf("animacao", "compose", "transicao"), TextNormalizer.keywords("Qual a ANIMAÇÃO do Compose em transição?"))
    }
}
