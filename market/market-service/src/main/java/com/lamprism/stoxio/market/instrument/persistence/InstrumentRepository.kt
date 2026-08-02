package com.lamprism.stoxio.market.instrument.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.instrument.InstrumentCatalogItem
import com.lamprism.stoxio.market.instrument.InstrumentCatalogScope
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import com.lamprism.stoxio.market.instrument.catalog.InstrumentCatalogMetadataUpdater
import com.lamprism.stoxio.market.instrument.persistence.InstrumentEntity.Companion.toEntity
import com.lamprism.stoxio.market.storage.MarketDataStoragePolicy
import java.time.Instant
import java.time.LocalDate
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Access to the instrument table, including the keyword search that backs instrument lookup.
 *
 * @author RollW
 */
@Component
class InstrumentRepository(
    instrumentDao: InstrumentDao,
) : CommonRepository<InstrumentEntity, Long>(instrumentDao) {

    private val catalogMetadataUpdater = InstrumentCatalogMetadataUpdater()

    /**
     * Returns all stored instruments.
     */
    fun findAllPaged(pageRequest: PageRequest): Page<InstrumentEntity> =
        findAll(
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE)
            )
        )

    /**
     * Returns the instruments on a watchlist, which are the ones the scheduler collects. Rows that
     * exist only because a search landed them (watched = false) are excluded.
     */
    fun findWatched(): List<InstrumentEntity> =
        findAll(
            { root, _, cb -> cb.isTrue(root.get(InstrumentEntity_.watched)) },
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        ).filterPersistent()

    /**
     * Returns one page of watched instruments for scheduled collection.
     */
    fun findWatchedPaged(pageRequest: PageRequest): Page<InstrumentEntity> =
        findAll(
            { root, _, cb -> cb.isTrue(root.get(InstrumentEntity_.watched)) },
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
            ),
        )

    /**
     * Returns all stored instruments of the given [type].
     */
    fun findAllByType(type: InstrumentType): List<InstrumentEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(InstrumentEntity_.type), type) },
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        ).filterPersistent()

    fun findCatalogScopePaged(
        scope: InstrumentCatalogScope,
        pageRequest: PageRequest,
    ): Page<InstrumentEntity> = findAll(
        { root, _, cb ->
            cb.and(
                cb.equal(root.get(InstrumentEntity_.type), scope.type),
                cb.equal(root.get(InstrumentEntity_.region), scope.region),
            )
        },
        PageRequest.of(
            pageRequest.pageNumber,
            pageRequest.pageSize,
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        ),
    )

    fun findActiveCatalogPaged(
        type: InstrumentType,
        region: Region,
        pageRequest: PageRequest,
    ): Page<InstrumentEntity> = findAll(
        { root, _, cb ->
            cb.and(
                cb.equal(root.get(InstrumentEntity_.type), type),
                cb.equal(root.get(InstrumentEntity_.region), region),
                cb.equal(root.get(InstrumentEntity_.catalogStatus), InstrumentCatalogStatus.ACTIVE),
            )
        },
        PageRequest.of(
            pageRequest.pageNumber,
            pageRequest.pageSize,
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        ),
    )

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun upsertCatalogItem(
        item: InstrumentCatalogItem,
        source: String,
        observedAt: Instant,
    ) {
        val instrument = item.instrument
        val id = InstrumentId.of(instrument.type, instrument.region, instrument.code)
        if (!MarketDataStoragePolicy.shouldPersist(id)) {
            return
        }
        val entity = findByCode(id) ?: instrument.toEntity()
        entity.name = instrument.name
        entity.type = instrument.type
        entity.region = instrument.region
        entity.catalogMetadata = catalogMetadataUpdater.observe(
            entity.catalogMetadata,
            source,
            item.evidence,
            observedAt,
            item.details,
        )
        entity.catalogStatus = catalogMetadataUpdater.aggregateStatus(entity.catalogStatus, entity.catalogMetadata)
        entity.lastCatalogedAt = observedAt
        save(entity)
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun markCatalogMissing(
        id: InstrumentId,
        source: String,
        observedAt: Instant,
    ): Boolean {
        val entity = findByCode(id) ?: return false
        val metadata = catalogMetadataUpdater.markMissing(entity.catalogMetadata, source, observedAt)
        if (metadata == entity.catalogMetadata) {
            return false
        }
        entity.catalogMetadata = metadata
        entity.catalogStatus = catalogMetadataUpdater.aggregateStatus(entity.catalogStatus, metadata)
        save(entity)
        return true
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun recordObservationRange(
        id: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        verifiedFromDate: LocalDate,
        verifiedThroughDate: LocalDate,
        observedDates: List<LocalDate>,
        source: String,
    ) {
        val entity = findByCode(id) ?: return
        entity.catalogMetadata = catalogMetadataUpdater.recordObservationRange(
            metadata = entity.catalogMetadata,
            adjustmentBasis = adjustmentBasis,
            verifiedFromDate = verifiedFromDate,
            verifiedThroughDate = verifiedThroughDate,
            observedDates = observedDates,
            inactive = entity.catalogStatus == InstrumentCatalogStatus.INACTIVE,
            source = source,
        )
        save(entity)
    }

    /**
     * Returns one page of watched instruments whose type is one of [types].
     */
    fun findWatchedByTypesPaged(
        types: Collection<InstrumentType>,
        pageRequest: PageRequest,
    ): Page<InstrumentEntity> {
        if (types.isEmpty()) {
            return Page.empty(pageRequest)
        }
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(InstrumentEntity_.watched)),
                    root.get(InstrumentEntity_.type).`in`(types),
                )
            },
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
            ),
        )
    }

    /**
     * Returns the instrument with the given canonical [code], or null if not found.
     */
    fun findByCode(code: InstrumentId): InstrumentEntity? {
        if (!MarketDataStoragePolicy.shouldPersist(code)) {
            return null
        }
        return findAll { root, _, cb ->
            cb.equal(root.get(InstrumentEntity_.code), code)
        }.firstOrNull()
    }

    fun findByCodes(codes: Collection<InstrumentId>): List<InstrumentEntity> {
        val persistentCodes = codes
            .asSequence()
            .filter(MarketDataStoragePolicy::shouldPersist)
            .distinctBy(InstrumentId::canonical)
            .toList()
        if (persistentCodes.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, _ ->
            root.get(InstrumentEntity_.code).`in`(persistentCodes)
        }
    }

    /**
     * Creates placeholder rows for observed ids that are not in the catalog yet.
     *
     * Existing rows are intentionally untouched because this operation has no metadata to upgrade.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun upsertNames(ids: Collection<InstrumentId>) {
        val persistentIds = ids
            .asSequence()
            .filter(MarketDataStoragePolicy::shouldPersist)
            .distinctBy(InstrumentId::canonical)
            .toList()
        if (persistentIds.isEmpty()) {
            return
        }
        val existingCodes = findByCodes(persistentIds)
            .asSequence()
            .map { entity -> entity.code.canonical }
            .toSet()
        val missing = persistentIds.filterNot { id -> id.canonical in existingCodes }
        if (missing.isEmpty()) {
            return
        }
        saveAllAndFlush(
            missing.map { id ->
                Instrument(
                    code = id.code,
                    name = id.code,
                    type = id.type,
                    region = id.region,
                ).toEntity()
            },
        )
    }

    /**
     * Finds a stored persistent instrument by its bare market code without scanning all instruments.
     */
    fun findStoredByBareCode(code: String): InstrumentEntity? {
        if (code.isBlank()) {
            return null
        }
        val candidates = InstrumentType.entries.flatMap { type ->
            Region.entries.map { region -> InstrumentId.of(type, region, code) }
        }.filter(MarketDataStoragePolicy::shouldPersist)
        return findAll(
            { root, _, _ -> root.get(InstrumentEntity_.code).`in`(candidates) },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE)),
        ).content.firstOrNull()
    }

    /**
     * Seeds or name-upgrades the instrument row for [id] from a collected quote.
     *
     * - No row yet: creates one with the real [name] (falling back to the bare code when [name] is
     *   blank/null) and the type and region from [id].
     * - Row exists but still carries the bare-code placeholder name (it was auto-created by a
     *   candle-only or name-less path): upgrades it to the real [name]. A row that already has a real
     *   name is left untouched, so a user/discovery-provided name is never clobbered by an upstream
     *   abbreviation and the hot path does not rewrite a good row.
     *
     * Runs in its own transaction so a seeding write never poisons the caller's (often read-path)
     * transaction, mirroring [QuoteRepository.saveQuote].
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun upsertName(id: InstrumentId, name: String?) {
        if (!MarketDataStoragePolicy.shouldPersist(id)) {
            return
        }
        val bareCode = id.code
        val realName = name?.takeIf { it.isNotBlank() }
        val existing = findByCode(id)
        if (existing == null) {
            val instrument = Instrument(
                code = bareCode,
                name = realName ?: bareCode,
                type = id.type,
                region = id.region,
            )
            runCatching { save(instrument.toEntity()) }
            return
        }
        // Only upgrade when the stored name is still the placeholder and a real name is now available.
        val isPlaceholder = existing.name == bareCode || existing.name == id.canonical || existing.name.isBlank()
        val needsName = realName != null && isPlaceholder
        if (!needsName) {
            return
        }
        existing.name = realName
        runCatching { save(existing) }
    }

    /**
     * Returns instruments whose canonical code or name contains [keyword], case-insensitive, capped
     * at 20.
     *
     * The code column is stored through [InstrumentIdAttributeConverter], so its Criteria path is typed
     * [InstrumentId]. `Expression.as(String)` casts that path to its underlying varchar so a single
     * SQL-side `LIKE` still scans the column (no in-memory full-table scan), keeping the query in pure
     * Criteria with no raw SQL/JPQL.
     */
    fun searchByKeyword(keyword: String): List<InstrumentEntity> {
        val pattern = "%${keyword.lowercase()}%"
        return findAll(
            { root, _, cb ->
                cb.or(
                    cb.like(root.get(InstrumentEntity_.code).`as`(String::class.java), pattern),
                    cb.like(root.get(InstrumentEntity_.name), pattern),
                )
            },
            PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE)),
        ).content.filterPersistent()
    }

    override fun shouldPersist(entity: InstrumentEntity): Boolean {
        return MarketDataStoragePolicy.shouldPersist(entity.code)
    }

    private fun List<InstrumentEntity>.filterPersistent(): List<InstrumentEntity> {
        return filter { shouldPersist(it) }
    }
}
