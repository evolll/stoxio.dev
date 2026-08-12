package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.Region
import jakarta.persistence.criteria.Predicate
import org.springframework.data.domain.Page
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the board table, keyed by the self-owned canonical board id.
 *
 * @author RollW
 */
@Component
class BoardRepository(
    boardDao: BoardDao,
) : CommonRepository<BoardEntity, Long>(boardDao) {

    fun findAllBoards(): List<BoardEntity> = findAll(BOARD_SORT)

    fun findAllBoardsPaged(pageRequest: PageRequest): Page<BoardEntity> =
        findAll(
            PageRequest.of(
                pageRequest.pageNumber,
                pageRequest.pageSize,
                BOARD_SORT,
            ),
        )

    /**
     * Returns the board with canonical [id], or null when not stored.
     */
    fun findByBoardId(id: String): BoardEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardEntity_.resourceId), id) },
        ).firstOrNull()

    /**
     * Returns boards with an exact display [name]. Exact-name matching is intentionally conservative:
     * different upstreams can expose similar but not equivalent board taxonomies, so fuzzy merging is
     * handled outside the write path.
     */
    fun findByName(name: String): List<BoardEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardEntity_.displayName), name) },
        )

    fun findAllBoardsAfter(afterResourceId: String?, limit: Int): List<BoardEntity> =
        findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                afterResourceId?.let { after ->
                    predicates.add(cb.greaterThan(root.get(BoardEntity_.resourceId), after))
                }
                cb.and(*predicates.toTypedArray())
            },
            PageRequest.of(0, limit.coerceIn(MIN_BATCH_SIZE, MAX_BATCH_SIZE), RESOURCE_ID_SORT),
        ).content

    /**
     * Returns the boards with the given canonical [ids], for resolving an instrument's memberships
     * to their board rows in one query.
     */
    fun findByBoardIds(ids: Collection<String>): List<BoardEntity> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get(BoardEntity_.resourceId).`in`(ids) },
        )
    }

    fun findByResourceIds(ids: Collection<String>): List<BoardEntity> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get(BoardEntity_.resourceId).`in`(ids) },
        )
    }

    fun findByRegion(region: Region): List<BoardEntity> {
        val indexed = findAll(
            { root, _, cb -> cb.equal(root.get(BoardEntity_.region), region) },
            BOARD_SORT,
        ).filter { board -> board.region() == region }
        if (indexed.isNotEmpty()) {
            return indexed
        }
        return findAllBoards().filter { board -> board.region() == region }
    }

    fun findByRegionAndTaxonomyCode(region: Region, taxonomyCode: String): BoardEntity? {
        val indexed = findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardEntity_.region), region),
                    cb.equal(root.get(BoardEntity_.taxonomyCode), taxonomyCode),
                )
            },
        ).firstOrNull { board -> board.region() == region && board.taxonomyCode() == taxonomyCode }
        if (indexed != null) {
            return indexed
        }
        return findAllBoards().firstOrNull { board ->
            board.region() == region && board.taxonomyCode() == taxonomyCode
        }
    }

    companion object {
        private const val MIN_BATCH_SIZE = 1
        private const val MAX_BATCH_SIZE = 500
        private val BOARD_SORT = Sort.by(
            Sort.Order.asc(BoardEntity_.DISPLAY_NAME),
            Sort.Order.asc(BoardEntity_.RESOURCE_ID),
        )
        private val RESOURCE_ID_SORT = Sort.by(Sort.Order.asc(BoardEntity_.RESOURCE_ID))
    }
}
