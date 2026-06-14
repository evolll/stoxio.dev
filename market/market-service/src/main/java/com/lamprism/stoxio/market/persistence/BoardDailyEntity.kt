package com.lamprism.stoxio.market.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * One board's end-of-day value on a single date. Maps to table board_daily, keyed by (board_id,
 * date) so there is exactly one row per board per day; re-collecting the same day updates the row
 * rather than appending. Indexed on (board_id, date) for the recent-series lookup.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "board_daily",
    indexes = [Index(name = "idx_board_daily", columnList = "board_id, date")],
)
@IdClass(BoardDailyId::class)
class BoardDailyEntity {

    @Id
    @Column(name = "board_id", nullable = false, length = 64)
    var boardId: String = ""

    @Id
    @Column(name = "date", nullable = false)
    var date: LocalDate = LocalDate.EPOCH

    @Column(name = "close_value", nullable = false, precision = 20, scale = 6)
    var closeValue: BigDecimal = BigDecimal.ZERO

    @Column(name = "change_percent", nullable = false)
    var changePercent: Double = 0.0

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = "CNY"

    @Column(name = "create_time", nullable = false)
    var createTime: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTime: OffsetDateTime = OffsetDateTime.now()

    @PrePersist
    fun prePersist() {
        val now = OffsetDateTime.now()
        createTime = now
        updateTime = now
    }

    @PreUpdate
    fun preUpdate() {
        updateTime = OffsetDateTime.now()
    }
}
