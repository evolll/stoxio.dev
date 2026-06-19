package com.lamprism.stoxio.server.web.controller.advisor

import com.lamprism.stoxio.server.web.event.ServerEvent
import com.lamprism.stoxio.server.web.event.UserEventBus
import org.springframework.stereotype.Component

/**
 * Default [GeneratingStatusPublisher]: reads the running set from [ActiveGenerationRegistry] and
 * pushes it as a [ServerEvent.Generating] over the [UserEventBus].
 *
 * @author RollW
 */
@Component
class GeneratingStatusPublisherImpl(
    private val registry: ActiveGenerationRegistry,
    private val userEventBus: UserEventBus,
) : GeneratingStatusPublisher {

    override fun publishFor(userId: Long) {
        userEventBus.publish(userId, ServerEvent.Generating(registry.runningConversationIds(userId)))
    }
}
