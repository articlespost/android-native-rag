package com.articlespost.ragproxy

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.sqrt

class ProxyServerTest {
    private val apiKey = "chave-sintetica-de-teste"
    private lateinit var gemini: FakeGemini
    private lateinit var proxy: ProxyServer
    private lateinit var baseUrl: String
    private val logs = CopyOnWriteArrayList<String>()
    private val client: HttpClient = HttpClient.newHttpClient()

    @Before
    fun setUp() {
        gemini = FakeGemini()
    }

    @After
    fun tearDown() {
        proxy.stop()
        gemini.stop()
    }

    private fun start(config: ProxyConfig.() -> ProxyConfig = { this }) {
        val base = ProxyConfig(apiKey = apiKey, port = 0, apiBaseUrl = gemini.baseUrl, retryBaseDelay = Duration.ofMillis(1))
        proxy = ProxyServer(base.config(), log = { logs += it })
        baseUrl = "http://127.0.0.1:${proxy.start()}"
    }

    private fun post(path: String, body: String, contentType: String = "application/json"): HttpResponse<String> =
        client.send(
            HttpRequest.newBuilder(URI.create(baseUrl + path))
                .header("Content-Type", contentType)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build(),
            HttpResponse.BodyHandlers.ofString(),
        )

    private fun waitForLog() {
        repeat(200) {
            if (logs.isNotEmpty()) return
            Thread.sleep(10)
        }
    }

    @Test
    fun `embeddings usam prefixos do gemini-embedding-2, 768 dimensoes e a chave so no cabecalho`() {
        start()

        val response = post(
            ProxyServer.EMBEDDINGS_PATH,
            """{"role":"document","inputs":[{"title":"Coroutines","text":"Use Dispatchers.IO para o banco"}]}""",
        )

        assertEquals(200, response.statusCode())
        val sent = gemini.received.single()
        assertEquals(apiKey, sent.apiKey)
        assertTrue(sent.path.endsWith("/v1beta/models/gemini-embedding-2:batchEmbedContents"))
        assertFalse(sent.path.contains(apiKey))
        val request = Json.parseToJsonElement(sent.body).jsonObject["requests"]!!.jsonArray.single().jsonObject
        assertEquals(768, request["outputDimensionality"]!!.jsonPrimitive.int)
        assertEquals(
            "title: Coroutines | text: Use Dispatchers.IO para o banco",
            request["content"]!!.jsonObject["parts"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content,
        )
        assertFalse(request.containsKey("taskType"))
        val vectors = Json.parseToJsonElement(response.body()).jsonObject["vectors"]!!.jsonArray
        assertEquals(768, vectors.single().jsonArray.size)
    }

    @Test
    fun `consulta usa o prefixo de busca`() {
        start()

        post(ProxyServer.EMBEDDINGS_PATH, """{"role":"query","inputs":[{"text":"Qual dispatcher usar?"}]}""")

        val request = Json.parseToJsonElement(gemini.received.single().body).jsonObject["requests"]!!.jsonArray.single()
        assertEquals(
            "task: search result | query: Qual dispatcher usar?",
            request.jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray.single().jsonObject["text"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun `gemini-embedding-001 usa taskType e title e normaliza vetores reduzidos`() {
        start { copy(embeddingModel = "gemini-embedding-001") }
        gemini.embeddingBody = { count -> FakeGemini.embeddingsJson(count, 768, value = 2f) }

        val response = post(
            ProxyServer.EMBEDDINGS_PATH,
            """{"role":"document","inputs":[{"title":"Navegação","text":"Rotas declaradas em um só lugar"}]}""",
        )

        val request = Json.parseToJsonElement(gemini.received.single().body).jsonObject["requests"]!!.jsonArray.single().jsonObject
        assertEquals("RETRIEVAL_DOCUMENT", request["taskType"]!!.jsonPrimitive.content)
        assertEquals("Navegação", request["title"]!!.jsonPrimitive.content)
        val vector = Json.parseToJsonElement(response.body()).jsonObject["vectors"]!!.jsonArray.single().jsonArray
        val norm = sqrt(vector.sumOf { (it.jsonPrimitive.float * it.jsonPrimitive.float).toDouble() })
        assertTrue(abs(norm - 1.0) < 1e-3)
    }

    @Test
    fun `valida o pedido de embeddings antes de chamar o Gemini`() {
        start()

        val tooMany = (1..33).joinToString(",") { """{"text":"t$it"}""" }
        assertEquals(400, post(ProxyServer.EMBEDDINGS_PATH, """{"role":"document","inputs":[]}""").statusCode())
        assertEquals(400, post(ProxyServer.EMBEDDINGS_PATH, """{"role":"document","inputs":[$tooMany]}""").statusCode())
        assertEquals(400, post(ProxyServer.EMBEDDINGS_PATH, """{"role":"admin","inputs":[{"text":"a"}]}""").statusCode())
        assertEquals(400, post(ProxyServer.EMBEDDINGS_PATH, "texto", contentType = "text/plain").statusCode())
        assertEquals(0, gemini.requestCount.get())
    }

    @Test
    fun `refaz com backoff quando o Gemini esta indisponivel e nao repete erro definitivo`() {
        start()
        gemini.statusQueue += listOf(503, 429)

        val recovered = post(ProxyServer.EMBEDDINGS_PATH, """{"role":"query","inputs":[{"text":"oi"}]}""")
        assertEquals(200, recovered.statusCode())
        assertEquals(3, gemini.requestCount.get())

        gemini.statusQueue += 403
        val rejected = post(ProxyServer.EMBEDDINGS_PATH, """{"role":"query","inputs":[{"text":"oi"}]}""")
        assertEquals(502, rejected.statusCode())
        assertTrue(rejected.body().contains("\"code\":\"permission_denied\""))
        assertEquals(4, gemini.requestCount.get())
    }

    @Test
    fun `completions repassa o texto em SSE, ignora raciocinio e termina com done`() {
        start()
        gemini.sseChunks = listOf(
            FakeGemini.textChunk("pensando", thought = true),
            FakeGemini.textChunk("Até três "),
            FakeGemini.textChunk("dias [1]."),
        )

        val response = post(ProxyServer.COMPLETIONS_PATH, """{"prompt":"Quantos dias de home office?"}""")

        assertEquals(200, response.statusCode())
        assertEquals(
            "data: {\"text\":\"Até três \"}\n\ndata: {\"text\":\"dias [1].\"}\n\nevent: done\ndata: {}\n\n",
            response.body(),
        )
        val sent = gemini.received.single()
        assertTrue(sent.path.endsWith("/v1beta/models/gemini-3.5-flash-lite:streamGenerateContent?alt=sse"))
        assertEquals(apiKey, sent.apiKey)
        assertTrue(sent.body.contains("Quantos dias de home office?"))
        waitForLog()
        assertFalse(logs.joinToString().contains("Quantos dias"))
        assertFalse(logs.joinToString().contains(apiKey))
    }

    @Test
    fun `erros do Gemini viram eventos de erro com codigo`() {
        start()
        gemini.statusQueue += 404

        val notFound = post(ProxyServer.COMPLETIONS_PATH, """{"prompt":"oi"}""")
        assertTrue(notFound.body().startsWith("event: error\ndata: {\"code\":\"model_not_found\""))

        gemini.sseChunks = listOf("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        val blocked = post(ProxyServer.COMPLETIONS_PATH, """{"prompt":"oi"}""")
        assertTrue(blocked.body().startsWith("event: error\ndata: {\"code\":\"blocked\""))
    }

    @Test
    fun `cancela a chamada ao Gemini quando o app desiste`() {
        start()
        gemini.chunkDelayMillis = 20
        gemini.sseChunks = (0 until 200).map { FakeGemini.textChunk("pedaço $it ") }

        val stream = client.send(
            HttpRequest.newBuilder(URI.create(baseUrl + ProxyServer.COMPLETIONS_PATH))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""{"prompt":"resposta longa"}"""))
                .build(),
            HttpResponse.BodyHandlers.ofInputStream(),
        ).body()
        val firstLine = stream.bufferedReader().readLine()
        stream.close()

        assertTrue(firstLine.contains("pedaço 0"))
        repeat(300) {
            if (gemini.proxyClosedEarly.get()) return@repeat
            Thread.sleep(20)
        }
        assertTrue(gemini.proxyClosedEarly.get())
        waitForLog()
        assertTrue(logs.any { it.contains("client_closed") })
    }

    @Test
    fun `limita a taxa de geracao e responde ao health check sem expor a chave`() {
        start { copy(generationRequestsPerMinute = 1) }
        gemini.sseChunks = listOf(FakeGemini.textChunk("ok"))

        assertEquals(200, post(ProxyServer.COMPLETIONS_PATH, """{"prompt":"oi"}""").statusCode())
        val limited = post(ProxyServer.COMPLETIONS_PATH, """{"prompt":"oi de novo"}""")
        assertEquals(429, limited.statusCode())
        assertTrue(limited.body().contains("rate_limited"))

        val health = client.send(
            HttpRequest.newBuilder(URI.create(baseUrl + ProxyServer.HEALTH_PATH)).GET().build(),
            HttpResponse.BodyHandlers.ofString(),
        )
        assertEquals(200, health.statusCode())
        assertTrue(health.body().contains("gemini-embedding-2"))
        assertFalse(health.body().contains(apiKey))
    }
}
