package com.articlespost.ragproxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ProxyConfigTest {
    @Test
    fun `exige a chave da API`() {
        assertThrows(ProxyConfigException::class.java) { ProxyConfig.fromEnvironment(emptyMap()) }
    }

    @Test
    fun `usa os modelos gratuitos e a porta padrao`() {
        val config = ProxyConfig.fromEnvironment(mapOf("GEMINI_API_KEY" to "chave-sintetica"))

        assertEquals("gemini-3.5-flash-lite", config.generationModel)
        assertEquals("gemini-embedding-2", config.embeddingModel)
        assertEquals(768, config.embeddingDimensions)
        assertEquals(8787, config.port)
    }

    @Test
    fun `le modelos e porta das variaveis e rejeita valores invalidos`() {
        val config = ProxyConfig.fromEnvironment(
            mapOf(
                "GEMINI_API_KEY" to "chave-sintetica",
                "GEMINI_MODEL" to "gemini-2.5-flash-lite",
                "GEMINI_EMBEDDING_MODEL" to "gemini-embedding-001",
                "PROXY_PORT" to "9090",
            ),
        )
        assertEquals("gemini-2.5-flash-lite", config.generationModel)
        assertEquals("gemini-embedding-001", config.embeddingModel)
        assertEquals(9090, config.port)

        assertThrows(ProxyConfigException::class.java) {
            ProxyConfig.fromEnvironment(mapOf("GEMINI_API_KEY" to "k", "GEMINI_MODEL" to "../x"))
        }
        assertThrows(ProxyConfigException::class.java) {
            ProxyConfig.fromEnvironment(mapOf("GEMINI_API_KEY" to "k", "PROXY_PORT" to "80"))
        }
    }

    @Test
    fun `limitador libera de novo quando a janela passa`() {
        var now = Instant.parse("2026-12-07T12:00:00Z")
        val limiter = RateLimiter(2, Duration.ofMinutes(1)) { now }

        assertTrue(limiter.tryAcquire())
        assertTrue(limiter.tryAcquire())
        assertFalse(limiter.tryAcquire())
        now = now.plus(Duration.ofMinutes(1))
        assertTrue(limiter.tryAcquire())
    }
}
