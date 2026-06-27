package com.lamprism.stoxio.portfolio.analysis.pnl.persistence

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
 * Pre-computed daily P/L for one instrument in a user's portfolio on a single date, stored in the
 * instrument's native currency. Aggregation and currency conversion happen at query time.
 *
 * Keyed by an auto-increment [id]; the natural key (user, instrument, date) is a unique constraint
 * so there is exactly one row per user/instrument/day.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "portfolio_daily_pnl",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_daily_pnl", columnNames = ["user_id", "instrument_id", "date"]),
    ],
    indexes = [Index(name = "idx_daily_pnl_user_date", columnList = "user_id, date")],
)
class DailyPnlEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Column(name = "date", nullable = false)
    var date: LocalDate = LocalDate.EPOCH

    @Column(name = "profit_loss", nullable = false, precision = 20, scale = 6)
    var profitLoss: BigDecimal = BigDecimal.ZERO

    @Column(name = "close_value", nullable = false, precision = 20, scale = 6)
    var closeValue: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = ""

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = DailyPnlResourceKind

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
