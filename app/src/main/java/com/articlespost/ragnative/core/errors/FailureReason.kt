package com.articlespost.ragnative.core.errors

import com.articlespost.ragnative.core.network.HttpException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

enum class FailureReason {
    PROXY_UNAVAILABLE,
    KEY_REJECTED,
    MODEL_NOT_FOUND,
    QUOTA_EXCEEDED,
    RATE_LIMITED,
    BLOCKED,
    INTERRUPTED,
    DOWNLOAD_FAILED,
    MODEL_INTEGRITY,
    INSUFFICIENT_STORAGE,
    ON_DEVICE_EMBEDDING,
    UNEXPECTED,
}

fun Throwable.toFailureReason(): FailureReason = when (this) {
    is ModelIntegrityException -> FailureReason.MODEL_INTEGRITY
    is InsufficientStorageException -> FailureReason.INSUFFICIENT_STORAGE
    is RemoteServiceException -> reasonFor(code)
    is HttpException -> code?.let(::reasonFor) ?: FailureReason.PROXY_UNAVAILABLE
    is ConnectException, is SocketTimeoutException, is UnknownHostException -> FailureReason.PROXY_UNAVAILABLE
    else -> FailureReason.UNEXPECTED
}

private fun reasonFor(code: String): FailureReason = when (code) {
    "permission_denied" -> FailureReason.KEY_REJECTED
    "model_not_found" -> FailureReason.MODEL_NOT_FOUND
    "quota_exceeded" -> FailureReason.QUOTA_EXCEEDED
    "rate_limited", "busy" -> FailureReason.RATE_LIMITED
    "blocked" -> FailureReason.BLOCKED
    RemoteServiceException.INTERRUPTED -> FailureReason.INTERRUPTED
    else -> FailureReason.PROXY_UNAVAILABLE
}
