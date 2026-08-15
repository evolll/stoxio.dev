package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardDailySnapshot
import com.lamprism.stoxio.market.board.collector.BoardDailySnapshotCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Maps EastMoney's market-wide board snapshot onto the reviewed canonical taxonomy.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyBoardDailySnapshotCollector(
    private val client: EastMoneyBoardSnapshotClient,
    private val classificationCatalog: BoardClassificationCatalog,
    private val sourceHealth: MarketSourceHealth,
    objectMapper: ObjectMapper,
) : BoardDailySnapshotCollector {

    private val parser = EastMoneyBoardSnapshotParser(objectMapper)

    override val provider: String get() = PROVIDER

    override fun fetch(date: LocalDate): List<BoardDailySnapshot> {
        val permit = sourceHealth.tryAcquire(SOURCE_NAME) ?: return emptyList()
        return try {
            val sourceSnapshots = parser.parse(client.getIndustryBoards(permit.requestContext))
            if (sourceSnapshots.isEmpty()) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                return emptyList()
            }
            val canonicalSnapshots = selectCanonicalSnapshots(sourceSnapshots)
            if (canonicalSnapshots.isEmpty()) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                return emptyList()
            }
            sourceHealth.recordSuccess(permit)
            canonicalSnapshots
        } catch (cause: RuntimeException) {
            sourceHealth.recordFailure(permit, SourceFailureKind.from(cause))
            throw cause
        }
    }

    private fun selectCanonicalSnapshots(sourceSnapshots: List<BoardDailySnapshot>): List<BoardDailySnapshot> {
        val candidates = sourceSnapshots.mapNotNull { snapshot ->
            val definition = canonicalDefinition(snapshot) ?: return@mapNotNull null
            definition.code to snapshot
        }.groupBy(
            keySelector = { candidate -> candidate.first },
            valueTransform = { candidate -> candidate.second },
        )
        return candidates.mapNotNull { (canonicalCode, snapshots) ->
            val definition = classificationCatalog.boardByCode(canonicalCode) ?: return@mapNotNull null
            selectRepresentative(definition, snapshots)
        }
    }

    private fun canonicalDefinition(
        snapshot: BoardDailySnapshot,
    ): BoardClassificationCatalog.BoardDefinition? =
        classificationCatalog.boardByDisplayName(snapshot.board.name)
            ?: classificationCatalog.boardByAlias(
                BoardClassificationCatalog.CN_INDUSTRY_NAME_PROVIDER,
                snapshot.board.name,
            )

    private fun selectRepresentative(
        definition: BoardClassificationCatalog.BoardDefinition,
        snapshots: List<BoardDailySnapshot>,
    ): BoardDailySnapshot? {
        val exact = snapshots.singleOrNull { snapshot ->
            snapshot.board.name == definition.displayName
        }
        val selected = exact ?: snapshots.singleOrNull() ?: return null
        return selected.copy(
            board = RawBoardMembership(
                name = definition.displayName,
                code = selected.board.code,
                type = definition.type,
            ),
            canonicalBoardCode = definition.code,
        )
    }

    companion object {
        private const val PROVIDER = "eastmoney"
        private const val SOURCE_NAME = "eastmoney-board-snapshot"
    }
}
