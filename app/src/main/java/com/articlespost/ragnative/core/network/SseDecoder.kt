package com.articlespost.ragnative.core.network

data class SseEvent(val event: String?, val data: String)

class SseDecoder {
    private var event: String? = null
    private val data = mutableListOf<String>()

    fun feed(line: String): SseEvent? {
        if (line.isEmpty()) return dispatch()
        if (line.startsWith(":")) return null
        val colon = line.indexOf(':')
        val field = if (colon == -1) line else line.substring(0, colon)
        val value = if (colon == -1) "" else line.substring(colon + 1).removePrefix(" ")
        when (field) {
            "event" -> event = value
            "data" -> data += value
        }
        return null
    }

    fun finish(): SseEvent? = dispatch()

    private fun dispatch(): SseEvent? {
        val result = if (data.isEmpty()) null else SseEvent(event, data.joinToString("\n"))
        event = null
        data.clear()
        return result
    }
}
