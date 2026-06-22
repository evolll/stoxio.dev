package com.lamprism.stoxio.server.web.event

import jakarta.annotation.PreDestroy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import tools.jackson.databind.ObjectMapper

/**
 * In-memory [UserEventBus]. Emitters are held per user; publishing serializes the event once and
 * sends it to each of the user's emitters, pruning any that fail (the client is gone). Single-process
 * only: a multi-instance deployment would need a shared broker, but the interface stays the same.
 *
 * @author RollW
 */
@Component
class UserEventBusImpl(
    private val objectMapper: ObjectMapper,
) : UserEventBus {

    private val subscribers = ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>>()
    private val heartbeatTasks = ConcurrentHashMap<SseEmitter, ScheduledFuture<*>>()
    private val heartbeats: ScheduledExecutorService =
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "user-event-heartbeat").apply { isDaemon = true }
        }

    override fun subscribe(userId: Long): SseEmitter {
        val emitter = SseEmitter(STREAM_TIMEOUT_MS)
        val list = subscribers.computeIfAbsent(userId) { CopyOnWriteArrayList() }
        list.add(emitter)
        startHeartbeat(userId, emitter)
        emitter.onCompletion { remove(userId, emitter) }
        emitter.onTimeout { remove(userId, emitter) }
        emitter.onError { remove(userId, emitter) }
        return emitter
    }

    override fun publish(userId: Long, event: ServerEvent) {
        val list = subscribers[userId] ?: return
        val json = objectMapper.writeValueAsString(event)
        for (emitter in list) {
            if (!send(emitter, SseEmitter.event().data(json, MediaType.APPLICATION_JSON))) {
                remove(userId, emitter)
            }
        }
    }

    private fun remove(userId: Long, emitter: SseEmitter) {
        heartbeatTasks.remove(emitter)?.cancel(false)
        subscribers[userId]?.let { list ->
            list.remove(emitter)
            if (list.isEmpty()) {
                subscribers.remove(userId, list)
            }
        }
    }

    private fun startHeartbeat(userId: Long, emitter: SseEmitter) {
        val task = heartbeats.scheduleAtFixedRate(
            {
                if (!send(emitter, SseEmitter.event().comment("ping"))) {
                    remove(userId, emitter)
                }
            },
            HEARTBEAT_SECONDS,
            HEARTBEAT_SECONDS,
            TimeUnit.SECONDS,
        )
        heartbeatTasks[emitter] = task
    }

    private fun send(emitter: SseEmitter, event: SseEmitter.SseEventBuilder): Boolean = synchronized(emitter) {
        runCatching { emitter.send(event) }.isSuccess
    }

    @PreDestroy
    fun shutdown() {
        heartbeats.shutdownNow()
    }

    companion object {
        // Long-lived stream; the client reconnects if it ends. Set well above proxy idle windows so an
        // idle subscription is not reaped between infrequent status changes.
        private const val STREAM_TIMEOUT_MS = 3_600_000L
        private const val HEARTBEAT_SECONDS = 15L
    }
}
