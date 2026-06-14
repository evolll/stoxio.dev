package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentType
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the instrument table, including the keyword search that backs instrument lookup.
 *
 * @author RollW
 */
@Component
class InstrumentRepository(
    instrumentDao: InstrumentDao,
) : CommonRepository<InstrumentEntity, String>(instrumentDao) {

    /**
     * Returns all stored instruments.
     */
    fun findAllInstruments(): List<InstrumentEntity> =
        findAll(Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE))

    /**
     * Returns the instruments on a watchlist, which are the ones the scheduler collects. Rows that
     * exist only because a search landed them (watched = false) are excluded.
     */
    fun findWatched(): List<InstrumentEntity> =
        findAll(
            { root, _, cb -> cb.isTrue(root.get(InstrumentEntity_.WATCHED)) },
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        )

    /**
     * Returns all stored instruments of the given [type].
     */
    fun findAllByType(type: InstrumentType): List<InstrumentEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<InstrumentType>(InstrumentEntity_.TYPE), type) },
            Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE),
        )

    /**
     * Returns the instrument with the given canonical [code], or null if not found.
     */
    fun findByCode(code: String): InstrumentEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(InstrumentEntity_.CODE), code) },
        ).firstOrNull()

    /**
     * Returns instruments whose code or name contains [keyword], case-insensitive, capped at 20.
     */
    fun searchByKeyword(keyword: String): List<InstrumentEntity> {
        val pattern = "%${keyword.lowercase()}%"
        return findAll(
            { root, _, cb ->
                cb.or(
                    cb.like(cb.lower(root.get<String>(InstrumentEntity_.CODE)), pattern),
                    cb.like(cb.lower(root.get<String>(InstrumentEntity_.NAME)), pattern),
                )
            },
            PageRequest.of(0, 20, Sort.by(Sort.Direction.ASC, InstrumentEntity_.CODE)),
        ).content
    }
}
