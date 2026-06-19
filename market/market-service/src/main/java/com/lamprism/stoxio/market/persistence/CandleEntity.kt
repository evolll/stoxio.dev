package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one daily OHLCV bar. Maps to table candle, with a unique constraint on
 * (code, trade_date) so the recent-bars lookup that backs the read API stays cheap and re-collecting
 * an overlapping range never produces a duplicate row. The [code] column carries the canonical
 * instrument id ("TYPE.REGION.code") this bar belongs to, stored via [InstrumentIdAttributeConverter].
 *
 * @author RollW
 */
@Entity
@Table(
    name = "candle",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_candle_code_trade_date", columnNames = ["code", "trade_date"]),
    ],
)
class CandleEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "code", nullable = false, length = 64)
    var code: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "trade_date", nullable = false)
    var tradeDate: LocalDate = LocalDate.now()

    @Column(name = "open", nullable = false, precision = 20, scale = 6)
    var open: BigDecimal = BigDecimal.ZERO

    @Column(name = "high", nullable = false, precision = 20, scale = 6)
    var high: BigDecimal = BigDecimal.ZERO

    @Column(name = "low", nullable = false, precision = 20, scale = 6)
    var low: BigDecimal = BigDecimal.ZERO

    @Column(name = "close", nullable = false, precision = 20, scale = 6)
    var close: BigDecimal = BigDecimal.ZERO

    @Column(name = "volume", nullable = false)
    var volume: Long = 0L

    @Column(name = "currency", nullable = true, length = 8)
    var currency: String? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = CandleResourceKind

    @PrePersist
    fun onCreate() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun onUpdate() {
        updatedAt = Instant.now()
    }

    /**
     * Converts this row to its domain model.
     */
    fun toCandle(): Candle {
        val cur = currency ?: DEFAULT_CURRENCY
        return Candle(
            date = tradeDate,
            open = Money.of(open, cur),
            high = Money.of(high, cur),
            low = Money.of(low, cur),
            close = Money.of(close, cur),
            volume = volume,
        )
    }

    companion object {

        private const val DEFAULT_CURRENCY = "CNY"

        /**
         * Builds a persistable bar for the instrument [id].
         */
        @JvmStatic
        fun Candle.toEntity(id: InstrumentId): CandleEntity {
            return CandleEntity().also { entity ->
                entity.code = id
                entity.tradeDate = date
                entity.open = open.amount
                entity.high = high.amount
                entity.low = low.amount
                entity.close = close.amount
                entity.currency = close.currency
                entity.volume = volume
            }
        }
    }
}
