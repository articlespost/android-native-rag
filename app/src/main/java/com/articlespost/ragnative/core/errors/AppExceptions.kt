package com.articlespost.ragnative.core.errors

import java.io.IOException

class RemoteServiceException(val code: String) : IOException("Remote service error: $code") {
    companion object {
        const val INTERRUPTED = "interrupted"
    }
}

class ModelIntegrityException(val expected: String, val actual: String) :
    IOException("Model checksum mismatch: expected $expected, got $actual")

class InsufficientStorageException(val requiredBytes: Long, val availableBytes: Long) :
    IOException("Not enough storage: required $requiredBytes, available $availableBytes")
