package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.board.RankingDirection
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the board_daily table. Keyed by an auto-increment id with a unique natural key
 * (board_resource_id, date); queries go through Specifications and the generated metamodel rather than JPQL,
 * matching the rest of the codebase.
 *
 * @author RollW
 */
@Component
class BoardDailyRepository(
    boardDailyDao: BoardDailyDao,
) : CommonRepository<BoardDailyEntity, Long>(boardDailyDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    /**
     * Returns up to [limit] most recent stored daily points for [boardId], oldest first.
     */
    fun findRecentByBoard(boardId: String, limit: Int): List<BoardDailyEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId) },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, BoardDailyEntity_.DATE)),
        ).content.reversed()

    /**
     * Returns the latest row for each board, ordered by the requested ranking direction.
     */
    fun findLatestRanked(limit: Int, direction: RankingDirection): List<BoardDailyEntity> {
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(BoardDailyEntity::class.java)
        val root = query.from(BoardDailyEntity::class.java)
        val latestDate = query.subquery(LocalDate::class.java)
        val latestRoot = latestDate.from(BoardDailyEntity::class.java)
        latestDate.select(criteriaBuilder.greatest(latestRoot.get<LocalDate>(BoardDailyEntity_.date)))
        latestDate.where(
            criteriaBuilder.equal(
                latestRoot.get(BoardDailyEntity_.boardResourceId),
                root.get(BoardDailyEntity_.boardResourceId),
            ),
        )
        query.select(root)
        query.where(criteriaBuilder.equal(root.get<LocalDate>(BoardDailyEntity_.date), latestDate))
        val changePercent = root.get<Double>(BoardDailyEntity_.changePercent)
        val boardId = root.get<String>(BoardDailyEntity_.boardResourceId)
        val primaryOrder = when (direction) {
            RankingDirection.UP -> criteriaBuilder.desc(changePercent)
            RankingDirection.DOWN -> criteriaBuilder.asc(changePercent)
        }
        query.orderBy(primaryOrder, criteriaBuilder.asc(boardId))
        return entityManager.createQuery(query)
            .setMaxResults(limit)
            .resultList
    }

    /**
     * Returns the most recent stored point before [date], or null when the board has no history.
     */
    fun findLatestBefore(boardId: String, date: LocalDate): BoardDailyEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId),
                    cb.lessThan(root.get(BoardDailyEntity_.date), date),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, BoardDailyEntity_.DATE)),
        ).content.firstOrNull()

    /**
     * Returns the stored point for [boardId] on [date], or null if none exists.
     */
    fun findByBoardAndDate(boardId: String, date: LocalDate): BoardDailyEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId),
                cb.equal(root.get(BoardDailyEntity_.date), date),
            )
        }.orElse(null)
}
