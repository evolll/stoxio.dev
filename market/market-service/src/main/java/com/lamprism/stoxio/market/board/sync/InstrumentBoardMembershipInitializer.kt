package com.lamprism.stoxio.market.board.sync

import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Starts non-blocking classification of known overseas instruments after initialization.
 *
 * @author RollW
 */
@Component
class InstrumentBoardMembershipInitializer(
    private val synchronizer: InstrumentBoardMembershipSynchronizer,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val logger = LoggerFactory.getLogger(InstrumentBoardMembershipInitializer::class.java)

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun initialize() {
        executor.execute {
            runCatching { synchronizer.synchronizeKnown() }
                .onFailure { cause -> logger.warn("Initial overseas board membership sync failed", cause) }
        }
    }
}
