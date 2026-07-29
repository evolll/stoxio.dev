package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.collector.BoardMembershipScope
import com.lamprism.stoxio.market.board.identity.BoardIdentityResolver
import com.lamprism.stoxio.market.instrument.InstrumentCatalog
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Synchronizes reviewed canonical memberships for known instruments outside the full CN snapshot.
 *
 * @author RollW
 */
@Component
class InstrumentBoardMembershipSynchronizer(
    private val instrumentCatalog: InstrumentCatalog,
    private val collectors: List<BoardMembershipCollector>,
    private val boardIdentityResolver: BoardIdentityResolver,
    private val membershipWriter: InstrumentBoardMembershipWriter,
) {

    private val logger = LoggerFactory.getLogger(InstrumentBoardMembershipSynchronizer::class.java)

    fun synchronizeKnown(): KnownInstrumentBoardSyncReport {
        var pageNumber = 0
        var instrumentCount = 0
        var membershipCount = 0
        while (true) {
            val instruments = instrumentCatalog.activeInstruments(
                type = InstrumentType.STOCK,
                region = Region.US,
                page = pageNumber,
                pageSize = PAGE_SIZE,
            )
            for (instrument in instruments) {
                val id = InstrumentId.of(instrument.type, instrument.region, instrument.code)
                val observed = synchronize(id)
                instrumentCount += 1
                membershipCount += observed
            }
            if (instruments.size < PAGE_SIZE) {
                return KnownInstrumentBoardSyncReport(instrumentCount, membershipCount)
            }
            pageNumber += 1
        }
    }

    fun synchronize(id: InstrumentId): Int {
        val sourceProviders = BoardMembershipProviderPolicy.sourcesFor(id)
        val compositionProvider = BoardMembershipProviderPolicy.compositionProviderFor(id)
        if (sourceProviders.isEmpty() || compositionProvider == null) {
            return 0
        }
        for (collector in collectors) {
            if (collector.provider !in sourceProviders) {
                continue
            }
            val memberships = runCatching { collector.collect(id) }
                .getOrElse { cause ->
                    logger.warn("Failed to synchronize boards for {} from {}", id.canonical, collector.provider, cause)
                    emptyList()
                }
            val boards = memberships.mapNotNull(BoardMembershipScope::normalize)
                .distinctBy { membership -> membership.code }
                .map { membership -> boardIdentityResolver.resolve(collector.provider, membership) }
            if (boards.isEmpty()) {
                continue
            }
            return membershipWriter.replace(
                instrumentId = id,
                provider = compositionProvider,
                sourceProvider = collector.provider,
                boards = boards,
            )
        }
        return 0
    }

    companion object {
        private const val PAGE_SIZE = 500
    }
}
