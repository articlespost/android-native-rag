package com.articlespost.ragnative.features.knowledge.domain

import com.articlespost.ragnative.testing.KnowledgeFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextChunkerTest {
    private val chunker = TextChunker(maxChars = 600)

    @Test
    fun `separa por secao, guarda o titulo e ignora comentarios`() {
        val markdown = """
            # Política X
            <!-- Documento fictício. -->

            ## Primeira

            Parágrafo um.

            ## Segunda

            Parágrafo dois.
        """.trimIndent()

        val chunks = chunker.split("politica-x", markdown)

        assertEquals(listOf("Primeira", "Segunda"), chunks.map { it.section })
        assertEquals(listOf("Parágrafo um.", "Parágrafo dois."), chunks.map { it.text })
        assertTrue(chunks.all { it.documentTitle == "Política X" })
        assertEquals(listOf(0, 1), chunks.map { it.position })
    }

    @Test
    fun `quebra paragrafos longos por frase e repete a ultima frase como sobreposicao`() {
        val sentences = (1..30).map { "Esta é a frase número $it da política." }
        val markdown = "# Longa\n\n## Seção\n\n" + sentences.joinToString(" ")

        val chunks = chunker.split("longa", markdown)

        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.text.length <= 600 })
        chunks.zipWithNext().forEach { (previous, next) ->
            val lastSentence = previous.text.substringAfterLast(". ").let { if (it.endsWith(".")) it else "$it." }
            assertTrue(next.text.startsWith(lastSentence))
        }
        assertTrue(sentences.all { sentence -> chunks.any { sentence in it.text } })
    }

    @Test
    fun `os documentos reais geram trechos com os fatos e o link da fonte oficial`() {
        val chunks = KnowledgeFixtures.realDocuments().flatMap { chunker.split(it.id, it.markdown) }

        assertTrue(chunks.size >= 20)
        assertTrue(chunks.all { it.text.length <= 600 })
        assertTrue(chunks.any { "cerca de 5 segundos" in it.text && it.section == "Thread principal e ANR" })
        assertTrue(chunks.any { "rememberSaveable" in it.text && it.documentTitle == "Jetpack Compose" })
        assertTrue(chunks.all { it.sourceUrl?.startsWith("https://") == true })
        assertFalse(chunks.any { "fonte:" in it.text })
    }

    @Test
    fun `le o link da fonte do comentario e nao o coloca no texto`() {
        val chunks = chunker.split("doc", "# Doc\n\n<!-- fonte: https://exemplo.dev/pagina -->\n\n## Seção\n\nTexto.")

        assertEquals("https://exemplo.dev/pagina", chunks.single().sourceUrl)
        assertEquals("Texto.", chunks.single().text)
    }
}
