package com.lamprism.stoxio.server.web.event

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

/**
 * A per-user server-to-client event channel. A user may hold several subscriptions at once (multiple
 * tabs or devices); [publish] fans an event out to all of them. Pure infrastructure: it carries
 * [ServerEvent]s without knowing what they mean, so any feature can push to a user by publishing its
 * own event subtype.
 *
 * @author RollW
 */
interface UserEventBus {

    /**
     * Registers a new subscription for [userId] and returns the [SseEmitter] to hand back as the
     * streaming response. The emitter is removed automatically on completion, timeout, or error.
     */
    fun subscribe(userId: Long): SseEmitter

    /** Delivers [event] to every live subscription of [userId]; dead emitters are pruned. */
    fun publish(userId: Long, event: ServerEvent)
}
