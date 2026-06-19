package com.lamprism.stoxio.agent.config

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Background executor for off-turn LLM work: conversation title generation and summary compaction.
 * Kept small and daemon-threaded: these are best-effort, low-frequency tasks that must never block a
 * chat turn or hold the JVM open at shutdown.
 *
 * @author RollW
 */
@Configuration
class AgentAsyncConfig {

    @Bean(name = ["agentBackgroundExecutor"], destroyMethod = "shutdown")
    fun agentBackgroundExecutor(): ExecutorService =
        Executors.newFixedThreadPool(2) { runnable ->
            Thread(runnable, "agent-background").apply { isDaemon = true }
        }
}
