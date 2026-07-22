package com.lamprism.stoxio.market.fund.schedule

import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Starts a non-blocking composition refresh for watched funds after application initialization.
 *
 * @author RollW
 */
@Component
class FundCompositionInitializer(
    private val scheduler: FundCompositionRefreshScheduler,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val logger = LoggerFactory.getLogger(FundCompositionInitializer::class.java)

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun initialize() {
        executor.execute {
            runCatching { scheduler.initializeMissing() }
                .onFailure { cause -> logger.warn("Initial fund composition refresh failed", cause) }
        }
    }
}
