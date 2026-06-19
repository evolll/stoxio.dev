package com.lamprism.stoxio.server.web.event

import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.advisor.GeneratingStatusPublisher
import org.springframework.http.MediaType
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

/**
 * Single per-user server-to-client event stream. The client keeps one connection here and receives
 * every kind of [ServerEvent] for the authenticated user; new push features add a [ServerEvent]
 * subtype rather than a new endpoint.
 *
 * @author RollW
 */
@Api
class UserEventController(
    private val userEventBus: UserEventBus,
    private val generatingStatusPublisher: GeneratingStatusPublisher,
) {

    @GetMapping("/events/stream", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun stream(@AuthenticationPrincipal user: PrivilegedUser): SseEmitter {
        val emitter = userEventBus.subscribe(user.userId)
        // Push the current generating snapshot right after subscribing so a freshly opened tab or
        // device shows the right sidebar state without waiting for the next change. This goes through
        // the bus (reaching all of the user's emitters) to keep one serialization path; the redundant
        // frame other tabs receive is an idempotent state replacement.
        generatingStatusPublisher.publishFor(user.userId)
        return emitter
    }
}
