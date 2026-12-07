package com.articlespost.ragnative.core.network

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class HttpException(val statusCode: Int, val code: String?) :
    IOException("HTTP $statusCode${code?.let { " ($it)" }.orEmpty()}")

class HttpTransport(
    private val dispatchers: AppDispatchers,
    private val connectTimeoutMillis: Int = 10_000,
    private val readTimeoutMillis: Int = 60_000,
) {
    suspend fun postJson(url: String, body: String): String = withContext(dispatchers.io) {
        val connection = open(url, accept = "application/json")
        try {
            connection.outputStream.use { it.write(body.toByteArray()) }
            val status = connection.responseCode
            if (status !in 200..299) throw errorOf(connection, status)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun getJson(url: String): String = withContext(dispatchers.io) {
        val connection = open(url, accept = "application/json", method = "GET")
        try {
            val status = connection.responseCode
            if (status !in 200..299) throw errorOf(connection, status)
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun postForEvents(url: String, body: String): Flow<SseEvent> = callbackFlow {
        val connection = open(url, accept = "text/event-stream")
        launch(dispatchers.io) {
            try {
                connection.outputStream.use { it.write(body.toByteArray()) }
                val status = connection.responseCode
                if (status !in 200..299) throw errorOf(connection, status)
                val decoder = SseDecoder()
                connection.inputStream.bufferedReader().use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        decoder.feed(line)?.let { send(it) }
                    }
                }
                decoder.finish()?.let { send(it) }
                close()
            } catch (error: Throwable) {
                close(error)
            }
        }
        awaitClose { connection.disconnect() }
    }

    private fun open(url: String, accept: String, method: String = "POST"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            doOutput = method == "POST"
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", accept)
        }

    private fun errorOf(connection: HttpURLConnection, status: Int): HttpException {
        val body = runCatching {
            connection.errorStream?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        val code = runCatching {
            body?.let { AppJson.parseToJsonElement(it) as? JsonObject }
                ?.get("code")?.jsonPrimitive?.contentOrNull
        }.getOrNull()
        return HttpException(status, code)
    }
}
