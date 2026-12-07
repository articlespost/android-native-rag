package com.articlespost.ragproxy

import java.time.Duration
import java.time.Instant

class RateLimiter(
    private val maxRequests: Int,
    private val window: Duration,
    private val clock: () -> Instant = Instant::now,
) {
    private val hits = ArrayDeque<Instant>()

    @Synchronized
    fun tryAcquire(): Boolean {
        val now = clock()
        while (hits.isNotEmpty() && Duration.between(hits.first(), now) >= window) hits.removeFirst()
        if (hits.size >= maxRequests) return false
        hits.addLast(now)
        return true
    }
}
