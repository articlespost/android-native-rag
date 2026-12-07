package com.articlespost.ragnative.core.text

import java.text.Normalizer

object TextNormalizer {
    private val diacritics = Regex("\\p{Mn}+")
    private val separators = Regex("[^a-z0-9]+")
    private val stopWords = setOf(
        "que", "qual", "quais", "quanto", "quantos", "quantas", "como", "para", "por", "com",
        "uma", "umas", "uns", "dos", "das", "nos", "nas", "aos", "ser", "meu", "minha", "meus",
        "minhas", "posso", "pode", "podem", "tem", "sobre", "mais", "quando", "onde", "depois",
        "antes", "esta", "isso", "essa", "esse", "sao", "fazer", "preciso", "tenho", "serve",
        "empresa", "existe", "ate", "cada", "pela", "pelo", "seu", "sua", "ter", "precisa",
        "precisam", "deve", "devem", "nao", "sim", "quero", "gostaria", "saber",
    )

    fun normalize(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(diacritics, "")

    fun keywords(text: String): List<String> =
        normalize(text)
            .split(separators)
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()
}
