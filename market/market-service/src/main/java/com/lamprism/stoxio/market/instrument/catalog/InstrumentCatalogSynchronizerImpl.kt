package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentCatalogItem
import com.lamprism.stoxio.market.instrument.InstrumentCatalogScope
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSource
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSyncReport
import com.lamprism.stoxio.market.instrument.InstrumentCatalogSynchronizer
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import java.time.Clock
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Component

/**
 * Persists paginated catalog snapshots and applies soft missing-state transitions.
 *
 * Network page reads are intentionally outside database transactions. Each item update owns a short
 * transaction in the repository, and missing transitions run only after a complete scope succeeds.
 *
 * @author RollW
 */
@Component
class InstrumentCatalogSynchronizerImpl(
    private val instrumentRepository: InstrumentRepository,
    private val clock: Clock,
) : InstrumentCatalogSynchronizer {

    override fun synchronize(source: InstrumentCatalogSource): InstrumentCatalogSyncReport {
        require(source.sourceName.isNotBlank()) {
            "Catalog source name must not be blank."
        }
        val observedAt = clock.instant()
        var observedCount = 0
        var missingCount = 0
        for (scope in source.scopes.sortedWith(compareBy({ it.type.ordinal }, { it.region.ordinal }))) {
            val observedIds = synchronizeScope(source, scope, observedAt)
            val minimumExpectedItemCount = source.minimumExpectedItemCount(scope)
            require(minimumExpectedItemCount > 0) {
                "Catalog source minimum expected item count must be positive."
            }
            check(observedIds.size >= minimumExpectedItemCount) {
                "Catalog source ${source.sourceName} returned ${observedIds.size} items for $scope; " +
                        "at least $minimumExpectedItemCount are required for a complete snapshot."
            }
            observedCount += observedIds.size
            missingCount += markMissing(scope, source.sourceName, observedIds, observedAt)
        }
        return InstrumentCatalogSyncReport(source.sourceName, observedCount, missingCount)
    }

    private fun synchronizeScope(
        source: InstrumentCatalogSource,
        scope: InstrumentCatalogScope,
        observedAt: Instant,
    ): Set<InstrumentId> {
        val observedIds = linkedSetOf<InstrumentId>()
        var offset = 0
        var hasMore: Boolean
        do {
            val page = source.fetchPage(scope, offset, SOURCE_PAGE_SIZE)
            if (page.hasMore && page.items.isEmpty()) {
                error("Catalog source returned an empty non-terminal page.")
            }
            for (item in page.items) {
                validateItem(scope, item)
                val instrument = item.instrument
                val id = InstrumentId.of(instrument.type, instrument.region, instrument.code)
                if (observedIds.add(id)) {
                    instrumentRepository.upsertCatalogItem(item, source.sourceName, observedAt)
                }
            }
            offset += page.items.size
            hasMore = page.hasMore
        } while (hasMore)
        return observedIds
    }

    private fun validateItem(
        scope: InstrumentCatalogScope,
        item: InstrumentCatalogItem,
    ) {
        val instrument = item.instrument
        require(instrument.type == scope.type && instrument.region == scope.region) {
            "Catalog item falls outside the requested source scope."
        }
        require(instrument.code.isNotBlank() && instrument.name.isNotBlank()) {
            "Catalog item code and name must not be blank."
        }
    }

    private fun markMissing(
        scope: InstrumentCatalogScope,
        sourceName: String,
        observedIds: Set<InstrumentId>,
        observedAt: Instant,
    ): Int {
        var pageNumber = 0
        var missingCount = 0
        var hasNext: Boolean
        do {
            val page = instrumentRepository.findCatalogScopePaged(
                scope,
                PageRequest.of(pageNumber, DATABASE_PAGE_SIZE),
            )
            for (entity in page.content) {
                if (entity.code !in observedIds &&
                    instrumentRepository.markCatalogMissing(entity.code, sourceName, observedAt)
                ) {
                    missingCount += 1
                }
            }
            pageNumber += 1
            hasNext = page.hasNext()
        } while (hasNext)
        return missingCount
    }

    companion object {
        private const val SOURCE_PAGE_SIZE = 500
        private const val DATABASE_PAGE_SIZE = 1_000
    }
}
