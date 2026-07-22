package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
import java.util.concurrent.Executor
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Starts non-blocking board membership initialization after the local taxonomy is seeded.
 *
 * @author RollW
 */
@Component
class BoardCompositionInitializer(
    private val synchronizer: BoardCompositionSynchronizer,
    private val compositionArchive: CompositionArchive,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val logger = LoggerFactory.getLogger(BoardCompositionInitializer::class.java)

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun initialize() {
        if (compositionArchive.hasCompositions(CompositionOwnerType.BOARD, CompositionType.BOARD_MEMBER)) {
            return
        }
        executor.execute {
            runCatching { synchronizer.synchronize() }
                .onFailure { cause -> logger.warn("Initial board composition sync failed", cause) }
        }
    }
}
