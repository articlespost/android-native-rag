package com.articlespost.ragproxy

import java.util.concurrent.CountDownLatch
import kotlin.system.exitProcess

fun main() {
    val config = try {
        ProxyConfig.fromEnvironment(System.getenv())
    } catch (failure: ProxyConfigException) {
        System.err.println(failure.message)
        exitProcess(64)
    }
    val server = ProxyServer(config, log = ::println)
    val port = server.start()
    println("Proxy do Gemini em http://127.0.0.1:$port")
    println("Geração: ${config.generationModel} | Embeddings: ${config.embeddingModel} (${config.embeddingDimensions} dimensões)")
    println("Ctrl+C para encerrar.")
    val stopped = CountDownLatch(1)
    Runtime.getRuntime().addShutdownHook(
        Thread {
            server.stop()
            println("Proxy encerrado.")
            stopped.countDown()
        },
    )
    stopped.await()
}
