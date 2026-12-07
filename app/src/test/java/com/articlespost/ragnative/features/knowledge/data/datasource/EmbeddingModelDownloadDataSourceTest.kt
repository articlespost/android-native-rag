package com.articlespost.ragnative.features.knowledge.data.datasource

import com.articlespost.ragnative.core.config.EmbeddingModelSpec
import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.errors.ModelIntegrityException
import com.articlespost.ragnative.testing.LocalHttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class EmbeddingModelDownloadDataSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val payload = ByteArray(5 * 1024 * 1024) { (it % 251).toByte() }
    private val payloadSha = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") { "%02x".format(it) }
    private val server = LocalHttpServer { exchange ->
        exchange.sendResponseHeaders(200, payload.size.toLong())
        exchange.responseBody.use { it.write(payload) }
    }
    private val dataSource = EmbeddingModelDownloadDataSource(AppDispatchers())

    @After
    fun tearDown() = server.stop()

    private fun spec(sha: String) = EmbeddingModelSpec("model.task", "${server.baseUrl}/model.task", sha, payload.size.toLong())

    @Test
    fun `baixa, confere o SHA-256 e so entao publica o arquivo`() = runBlocking {
        val target = folder.root.resolve("models/model.task")

        val progress = dataSource.download(spec(payloadSha)) { target }.toList()

        assertEquals(payload.size.toLong(), progress.last().downloadedBytes)
        assertArrayEquals(payload, target.readBytes())
        assertFalse(folder.root.resolve("models/model.task.part").exists())
    }

    @Test
    fun `descarta o arquivo quando o SHA-256 nao confere`() = runBlocking {
        val target = folder.root.resolve("models/model.task")

        val failure = runCatching { dataSource.download(spec("0".repeat(64))) { target }.toList() }.exceptionOrNull()

        assertTrue(failure is ModelIntegrityException)
        assertFalse(target.exists())
        assertFalse(folder.root.resolve("models/model.task.part").exists())
    }
}
