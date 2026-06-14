package com.lamprism.stoxio.portfolio.persistence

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
 * Pre-computed daily P/L for one instrument in a user's portfolio on a single date, stored in the
 * instrument's native currency. Aggregation and currency conversion happen at query time.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "portfolio_daily_pnl",
    indexes = [Index(name = "idx_daily_pnl_user_date", columnList = "user_id, date")],
)
@IdClass(DailyPnlId::class)
class DailyPnlEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Id
    @Column(name = "instrument_id", nullable = false, length = 64)
    var instrumentId: String = ""

    @Id
    @Column(name = "date", nullable = false)
    var date: LocalDate = LocalDate.EPOCH

    @Column(name = "profit_loss", nullable = false, precision = 20, scale = 6)
    var profitLoss: BigDecimal = BigDecimal.ZERO

    @Column(name = "close_value", nullable = false, precision = 20, scale = 6)
    var closeValue: BigDecimal = BigDecimal.ZERO

    @Column(name = "currency", nullable = false, length = 8)
    var currency: String = ""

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
