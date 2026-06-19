package com.lamprism.stoxio.server.web.event

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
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

    override fun subscribe(userId: Long): SseEmitter {
        val emitter = SseEmitter(STREAM_TIMEOUT_MS)
        val list = subscribers.computeIfAbsent(userId) { CopyOnWriteArrayList() }
        list.add(emitter)
        emitter.onCompletion { remove(userId, emitter) }
        emitter.onTimeout { remove(userId, emitter) }
        emitter.onError { remove(userId, emitter) }
        return emitter
    }

    override fun publish(userId: Long, event: ServerEvent) {
        val list = subscribers[userId] ?: return
        val json = objectMapper.writeValueAsString(event)
        for (emitter in list) {
            val delivered = runCatching {
                emitter.send(SseEmitter.event().data(json, MediaType.APPLICATION_JSON))
            }
            if (delivered.isFailure) {
                remove(userId, emitter)
            }
        }
    }

    private fun remove(userId: Long, emitter: SseEmitter) {
        subscribers[userId]?.let { list ->
            list.remove(emitter)
            if (list.isEmpty()) {
                subscribers.remove(userId, list)
            }
        }
    }

    companion object {
        // Long-lived stream; the client reconnects if it ends. Set well above proxy idle windows so an
        // idle subscription is not reaped between infrequent status changes.
        private const val STREAM_TIMEOUT_MS = 3_600_000L
    }
}
