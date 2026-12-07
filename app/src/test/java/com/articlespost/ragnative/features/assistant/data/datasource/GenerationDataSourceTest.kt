package com.articlespost.ragnative.features.assistant.data.datasource

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.errors.FailureReason
import com.articlespost.ragnative.core.errors.RemoteServiceException
import com.articlespost.ragnative.core.errors.toFailureReason
import com.articlespost.ragnative.core.network.HttpException
import com.articlespost.ragnative.core.network.HttpTransport
import com.articlespost.ragnative.testing.LocalHttpServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

class GenerationDataSourceTest {
    private var server: LocalHttpServer? = null

    @After
    fun tearDown() {
        server?.stop()
    }

    private fun serve(status: Int = 200, body: String, delayMillis: Long = 0, clientGone: AtomicBoolean? = null): GenerationDataSource {
        val local = LocalHttpServer { exchange ->
            exchange.requestBody.readBytes()
            exchange.responseHeaders.add("Content-Type", if (status == 200) "text/event-stream" else "application/json")
            exchange.sendResponseHeaders(status, 0)
            try {
                exchange.responseBody.use { output ->
                    body.split("\n\n").filter { it.isNotEmpty() }.forEach { frame ->
                        if (delayMillis > 0) Thread.sleep(delayMillis)
                        output.write("$frame\n\n".toByteArray())
                        output.flush()
                    }
                }
            } catch (failure: IOException) {
                clientGone?.set(true)
            }
        }
        server = local
        return GenerationDataSource(HttpTransport(AppDispatchers()), local.baseUrl)
    }

    private suspend fun failureOf(block: suspend () -> Unit): Throwable {
        try {
            block()
        } catch (failure: Throwable) {
            return failure
        }
        fail("expected a failure")
        error("unreachable")
    }

    @Test
    fun `le o SSE do proxy ate o evento done`() = runBlocking {
        val dataSource = serve(body = "data: {\"text\":\"Até \"}\n\ndata: {\"text\":\"três.\"}\n\nevent: done\ndata: {}\n\n")

        assertEquals(listOf("Até ", "três."), dataSource.streamCompletion("oi").toList())
    }

    @Test
    fun `evento de erro e fim sem done viram falhas com codigo`() = runBlocking {
        val quota = failureOf {
            serve(body = "event: error\ndata: {\"code\":\"quota_exceeded\"}\n\n").streamCompletion("oi").toList()
        }
        assertEquals(FailureReason.QUOTA_EXCEEDED, quota.toFailureReason())
        server?.stop()

        val truncated = failureOf { serve(body = "data: {\"text\":\"meia\"}\n\n").streamCompletion("oi").toList() }
        assertEquals(RemoteServiceException.INTERRUPTED, (truncated as RemoteServiceException).code)
    }

    @Test
    fun `erro HTTP do proxy traz o codigo do corpo`() = runBlocking {
        val failure = failureOf { serve(status = 429, body = "{\"code\":\"rate_limited\"}").streamCompletion("oi").toList() }

        assertEquals(429, (failure as HttpException).statusCode)
        assertEquals(FailureReason.RATE_LIMITED, failure.toFailureReason())
    }

    @Test
    fun `cancelar a coleta fecha a conexao com o proxy`() = runBlocking {
        val clientGone = AtomicBoolean(false)
        val frames = (0 until 200).joinToString("") { "data: {\"text\":\"pedaço $it\"}\n\n" }
        val dataSource = serve(body = frames, delayMillis = 20, clientGone = clientGone)

        assertEquals("pedaço 0", dataSource.streamCompletion("oi").first())

        repeat(300) {
            if (clientGone.get()) return@repeat
            Thread.sleep(20)
        }
        assertTrue(clientGone.get())
    }
}
