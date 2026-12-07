package com.articlespost.ragnative.features.assistant.presentation.screens

import androidx.annotation.StringRes
import com.articlespost.ragnative.R
import com.articlespost.ragnative.core.errors.FailureReason

@StringRes
fun FailureReason.messageRes(): Int = when (this) {
    FailureReason.PROXY_UNAVAILABLE -> R.string.failure_proxy_unavailable
    FailureReason.KEY_REJECTED -> R.string.failure_key_rejected
    FailureReason.MODEL_NOT_FOUND -> R.string.failure_model_not_found
    FailureReason.QUOTA_EXCEEDED -> R.string.failure_quota_exceeded
    FailureReason.RATE_LIMITED -> R.string.failure_rate_limited
    FailureReason.BLOCKED -> R.string.failure_blocked
    FailureReason.INTERRUPTED -> R.string.failure_interrupted
    FailureReason.DOWNLOAD_FAILED -> R.string.failure_download_failed
    FailureReason.MODEL_INTEGRITY -> R.string.failure_model_integrity
    FailureReason.INSUFFICIENT_STORAGE -> R.string.failure_insufficient_storage
    FailureReason.ON_DEVICE_EMBEDDING -> R.string.failure_on_device_embedding
    FailureReason.UNEXPECTED -> R.string.failure_unexpected
}
