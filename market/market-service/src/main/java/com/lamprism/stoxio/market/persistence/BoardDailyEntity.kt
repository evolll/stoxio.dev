package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * One board's end-of-day value on a single date. Maps to table board_daily, keyed by an
 * auto-increment [id] with a unique natural key (board_id, date) so there is exactly one row per
 * board per day; re-collecting the same day updates the row rather than appending. Indexed on
 * (board_id, date) for the recent-series lookup.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "board_daily",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_board_daily", columnNames = ["board_id", "date"]),
    ],
    indexes = [Index(name = "idx_board_daily", columnList = "board_id, date")],
)
class BoardDailyEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "board_id", nullable = false, length = 64)
    var boardId: String = ""

    @Column(name = "date", nullable = false)
    var date: LocalDate = LocalDate.EPOCH

    @Column(name = "close_value", nullable = false, precision = 20, scale = 6)
    var closeValue: BigDecimal = BigDecimal.ZERO

    @Column(name = "change_percent", nullable = false, precision = 12, scale = 6)
    var changePercent: Double = 0.0

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = "CNY"

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = BoardDailyResourceKind

    @PrePersist
    fun prePersist() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun preUpdate() {
        updatedAt = Instant.now()
    }
}
