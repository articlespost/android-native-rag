package com.articlespost.ragnative.core.result

import kotlin.coroutines.cancellation.CancellationException

suspend inline fun <T> safeCall(crossinline block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Result.failure(error)
    }
