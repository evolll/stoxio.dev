package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.persistence.BoardRepository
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
    private val boardRepository: BoardRepository,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val logger = LoggerFactory.getLogger(BoardCompositionInitializer::class.java)

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun initialize() {
        if (hasRegionalCompositions()) {
            return
        }
        executor.execute {
            runCatching { synchronizer.synchronize() }
                .onFailure { cause -> logger.warn("Initial board composition sync failed", cause) }
        }
    }

    private fun hasRegionalCompositions(): Boolean =
        boardRepository.findByRegion(Region.CN).any { board ->
            compositionArchive.compositions(
                CompositionOwnerType.BOARD,
                board.resourceId,
                CompositionType.BOARD_MEMBER,
            ).isNotEmpty()
        }
}
