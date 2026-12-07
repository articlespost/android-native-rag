package com.articlespost.ragnative.features.knowledge.domain

class TextChunker(
    private val maxChars: Int = 600,
) {
    private val htmlComments = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val sourceComment = Regex("""<!--\s*fonte:\s*(\S+)\s*-->""")
    private val sentenceEnd = Regex("(?<=[.!?])\\s+")

    fun split(documentId: String, markdown: String): List<ChunkDraft> {
        val sourceUrl = sourceComment.find(markdown)?.groupValues?.get(1)
        val lines = markdown.replace(htmlComments, "").lines()
        val title = lines.firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim() ?: documentId
        val drafts = mutableListOf<ChunkDraft>()
        for ((section, paragraphs) in sectionsOf(lines, title)) {
            for (text in pack(paragraphs.flatMap(::unitsOf))) {
                drafts += ChunkDraft(documentId, title, section, drafts.size, text, sourceUrl)
            }
        }
        return drafts
    }

    private fun sectionsOf(lines: List<String>, title: String): List<Pair<String, List<String>>> {
        val sections = mutableListOf<Pair<String, MutableList<String>>>()
        var current = title to mutableListOf<String>()
        val paragraph = StringBuilder()
        fun closeParagraph() {
            if (paragraph.isNotBlank()) current.second += paragraph.toString().trim()
            paragraph.clear()
        }
        for (line in lines) {
            when {
                line.startsWith("# ") -> closeParagraph()
                line.startsWith("## ") -> {
                    closeParagraph()
                    if (current.second.isNotEmpty()) sections += current
                    current = line.removePrefix("## ").trim() to mutableListOf()
                }
                line.isBlank() -> closeParagraph()
                else -> paragraph.append(line.trim()).append(' ')
            }
        }
        closeParagraph()
        if (current.second.isNotEmpty()) sections += current
        return sections
    }

    private fun unitsOf(paragraph: String): List<String> =
        if (paragraph.length <= maxChars) listOf(paragraph) else paragraph.split(sentenceEnd)

    private fun pack(units: List<String>): List<String> {
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        var lastSentence = ""
        for (unit in units) {
            val separator = if (current.isEmpty()) "" else " "
            if (current.length + separator.length + unit.length > maxChars && current.isNotEmpty()) {
                chunks += current.toString()
                current.clear()
                if (lastSentence.length + 1 + unit.length <= maxChars) current.append(lastSentence)
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(unit)
            lastSentence = unit.split(sentenceEnd).last()
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }
}
