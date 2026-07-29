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
 * Starts non-blocking classification of known overseas instruments after initialization.
 *
 * @author RollW
 */
@Component
class InstrumentBoardMembershipInitializer(
    private val synchronizer: InstrumentBoardMembershipSynchronizer,
    private val compositionArchive: CompositionArchive,
    private val boardRepository: BoardRepository,
    @param:Qualifier("applicationTaskExecutor") private val executor: Executor,
) {

    private val logger = LoggerFactory.getLogger(InstrumentBoardMembershipInitializer::class.java)

    @EventListener(ApplicationReadyEvent::class)
    @Order(Ordered.LOWEST_PRECEDENCE)
    fun initialize() {
        if (hasRegionalMemberships()) {
            return
        }
        executor.execute {
            runCatching { synchronizer.synchronizeKnown() }
                .onFailure { cause -> logger.warn("Initial overseas board membership sync failed", cause) }
        }
    }

    private fun hasRegionalMemberships(): Boolean =
        boardRepository.findByRegion(Region.US).any { board ->
            compositionArchive.compositions(
                CompositionOwnerType.BOARD,
                board.resourceId,
                CompositionType.BOARD_MEMBER,
            ).isNotEmpty()
        }
}
