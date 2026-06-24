package com.lamprism.stoxio.server.web.controller.advisor

import com.lamprism.stoxio.common.StoxioErrorCode
import com.lamprism.stoxio.common.StoxioException
import jakarta.annotation.PreDestroy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tools.jackson.databind.ObjectMapper

/**
 * Process-wide registry of in-flight generations, keyed by conversation id. It lets a client that
 * navigated away or refreshed reconnect to a still-running generation (via [get]) and replay the
 * answer so far instead of waiting for the whole turn to finish and persist. Sessions are kept for a
 * short TTL after they terminate so a refresh landing just as generation completes still replays the
 * tail; afterwards they are swept and the client falls back to the persisted transcript.
 *
 * @author RollW
 */
@Component
class ActiveGenerationRegistry(
    private val objectMapper: ObjectMapper,
) {

    private val sessions = ConcurrentHashMap<String, GenerationSession>()

    private val scheduler: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "advisor-generation-sweep").apply { isDaemon = true }
        }

    init {
        scheduler.scheduleAtFixedRate(
            { runCatching { sweep() }.onFailure { logger.warn("Generation sweep failed", it) } },
            SWEEP_SECONDS,
            SWEEP_SECONDS,
            TimeUnit.SECONDS,
        )
    }

    /**
     * Creates the session for a new turn and attaches the request's emitter to it. Rejects with a 409
     * if a generation for this conversation is already running (a duplicate concurrent send): the two
     * generations would interleave into one buffer and the library exposes no way to cancel the
     * in-flight one. A finished (terminal) session for the same conversation is simply replaced: a
     * new turn on an existing conversation is legitimate.
     */
    fun startOrReject(conversationId: String, userId: Long, emitter: SseEmitter): GenerationSession {
        val session = sessions.compute(conversationId) { _, existing ->
            if (existing != null && existing.status == GenerationSession.Status.RUNNING) {
                throw StoxioException(StoxioErrorCode.ERROR_GENERATION_IN_PROGRESS)
            }
            GenerationSession(conversationId, userId, objectMapper, scheduler)
        }!!
        // New turn: nothing buffered yet, so this just installs the emitter as the live sink.
        session.attach(emitter, afterSeq = -1L)
        return session
    }

    fun get(conversationId: String): GenerationSession? = sessions[conversationId]

    /** The ids of [userId]'s conversations that are currently generating an answer. */
    fun runningConversationIds(userId: Long): List<String> =
        sessions.values
            .filter { it.userId == userId && it.status == GenerationSession.Status.RUNNING }
            .map { it.conversationId }

    /** Signals cooperative cancellation; the generation thread unwinds at its next checkpoint. */
    fun cancel(conversationId: String) {
        sessions[conversationId]?.markCancelled()
    }

    /** Evicts terminal sessions past their retention TTL and runaway sessions past the stream timeout. */
    private fun sweep() {
        val now = java.time.Instant.now()
        sessions.entries.removeIf { (_, session) ->
            when (session.status) {
                GenerationSession.Status.RUNNING ->
                    session.startedAt.plusMillis(RUNNING_MAX_MS).isBefore(now)

                else ->
                    session.completedAt?.plusSeconds(TERMINAL_TTL_SECONDS)?.isBefore(now) ?: false
            }
        }
    }

    @PreDestroy
    fun shutdown() {
        scheduler.shutdownNow()
    }

    companion object {
        private val logger = LoggerFactory.getLogger(ActiveGenerationRegistry::class.java)

        private const val SWEEP_SECONDS = 30L

        /** How long a finished session is kept so a refresh can still replay its tail. */
        private const val TERMINAL_TTL_SECONDS = 120L

        /** Backstop for a session whose generation never terminates; above the emitter timeout. */
        private const val RUNNING_MAX_MS = 600_000L
    }
}
