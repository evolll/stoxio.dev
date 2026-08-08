package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.network.health.SourceFailureKind
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Selects the first complete board source and persists its full membership snapshot.
 *
 * @author RollW
 */
@Component
class BoardCompositionSynchronizer(
    private val sources: List<BoardCompositionSource>,
    private val snapshotWriter: BoardCompositionSnapshotWriter,
    private val sourceHealth: MarketSourceHealth,
) {

    private val logger = LoggerFactory.getLogger(BoardCompositionSynchronizer::class.java)

    fun synchronize(): BoardCompositionSyncReport {
        require(sources.isNotEmpty()) {
            "At least one board composition source must be configured."
        }
        for (source in sources) {
            val permit = sourceHealth.tryAcquire(source.sourceName) ?: continue
            val loaded = runCatching { source.fetch(permit.requestContext) }
            if (loaded.isFailure) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                logger.warn("Board composition source {} failed", source.sourceName, loaded.exceptionOrNull())
                continue
            }
            val observations = loaded.getOrThrow()
            if (observations.isEmpty()) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                continue
            }
            sourceHealth.recordSuccess(permit)
            snapshotWriter.replace(source.provider, source.quality, observations)
            return BoardCompositionSyncReport(
                sourceName = source.sourceName,
                boardCount = observations.size,
                membershipCount = observations.sumOf { observation -> observation.constituents.size },
            )
        }
        error("No complete board composition source is currently available.")
    }
}
