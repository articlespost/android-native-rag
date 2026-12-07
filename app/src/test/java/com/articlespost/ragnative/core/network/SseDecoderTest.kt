package com.articlespost.ragnative.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SseDecoderTest {
    private fun decode(vararg lines: String): List<SseEvent> {
        val decoder = SseDecoder()
        return lines.mapNotNull(decoder::feed) + listOfNotNull(decoder.finish())
    }

    @Test
    fun `separa eventos por linha em branco e junta linhas de data`() {
        val events = decode("data: um", "data: dois", "", "event: done", "data: {}", "")

        assertEquals(listOf(SseEvent(null, "um\ndois"), SseEvent("done", "{}")), events)
    }

    @Test
    fun `ignora comentarios e entrega o ultimo evento sem linha em branco`() {
        val events = decode(": ping", "", "data: final")

        assertEquals(listOf(SseEvent(null, "final")), events)
    }

    @Test
    fun `evento sem data nao gera nada`() {
        assertNull(SseDecoder().apply { feed("event: vazio") }.feed(""))
    }
}
