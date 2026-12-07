package com.articlespost.ragnative.core.database

import com.articlespost.ragnative.core.coroutines.AppDispatchers
import io.objectbox.BoxStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ObjectBoxStoreProvider(
    private val dispatchers: AppDispatchers,
    private val open: () -> BoxStore,
) {
    private val mutex = Mutex()
    @Volatile private var store: BoxStore? = null

    suspend fun get(): BoxStore = store ?: mutex.withLock {
        store ?: withContext(dispatchers.io) { open() }.also { store = it }
    }

    fun close() {
        store?.close()
        store = null
    }
}
