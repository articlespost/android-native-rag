package com.articlespost.ragnative.features.knowledge.data.datasource

import com.articlespost.ragnative.core.config.EmbeddingModelSpec
import com.articlespost.ragnative.core.coroutines.AppDispatchers
import com.articlespost.ragnative.core.errors.InsufficientStorageException
import com.articlespost.ragnative.core.errors.ModelIntegrityException
import com.articlespost.ragnative.core.network.HttpException
import com.articlespost.ragnative.features.knowledge.data.models.DownloadProgressModel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

open class EmbeddingModelDownloadDataSource(
    private val dispatchers: AppDispatchers,
    private val connectTimeoutMillis: Int = 15_000,
    private val readTimeoutMillis: Int = 30_000,
) {
    open fun download(spec: EmbeddingModelSpec, targetProvider: () -> File): Flow<DownloadProgressModel> = flow {
        val target = targetProvider()
        val directory = target.absoluteFile.parentFile ?: throw IOException("Invalid target: $target")
        directory.mkdirs()
        val required = spec.sizeBytes + SAFETY_MARGIN_BYTES
        if (directory.usableSpace < required) {
            throw InsufficientStorageException(required, directory.usableSpace)
        }
        val partial = File(directory, "${target.name}.part")
        val connection = (URL(spec.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMillis
            readTimeout = readTimeoutMillis
            instanceFollowRedirects = true
        }
        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) throw HttpException(status, null)
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: spec.sizeBytes
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastEmitted = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastEmitted >= PROGRESS_STEP_BYTES) {
                            emit(DownloadProgressModel(downloaded, total))
                            lastEmitted = downloaded
                        }
                    }
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(spec.sha256, ignoreCase = true)) throw ModelIntegrityException(spec.sha256, actual)
            if (!partial.renameTo(target)) throw IOException("Could not move the model to $target")
            emit(DownloadProgressModel(downloaded, total))
        } catch (error: Throwable) {
            partial.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }.flowOn(dispatchers.io)

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEP_BYTES = 2L * 1024 * 1024
        const val SAFETY_MARGIN_BYTES = 50L * 1024 * 1024
    }
}
