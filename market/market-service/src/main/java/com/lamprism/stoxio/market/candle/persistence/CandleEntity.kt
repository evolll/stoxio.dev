package com.lamprism.stoxio.market.candle.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one OHLCV bar. Maps to table candle, with a unique constraint on
 * (code, period, bar_at, adjustment_basis) so adjusted and raw bars can coexist.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "candle",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_candle_code_period_bar_basis",
            columnNames = ["code", "period", "bar_at", "adjustment_basis"],
        ),
    ],
)
class CandleEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "code", nullable = false, length = 64)
    var code: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Enumerated(EnumType.STRING)
    @Column(name = "period", nullable = false, length = 16)
    var period: CandlePeriod = CandlePeriod.DAILY

    @Column(name = "bar_at", nullable = false)
    var barAt: OffsetDateTime = OffsetDateTime.ofInstant(Instant.EPOCH, ZoneOffset.UTC)

    @Column(name = "adjustment_basis", nullable = false, length = 32)
    @Enumerated(EnumType.STRING)
    var adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED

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
            barAt = barAt,
            open = Money.of(open, cur),
            high = Money.of(high, cur),
            low = Money.of(low, cur),
            close = Money.of(close, cur),
            volume = volume,
            period = period,
        )
    }

    companion object {

        private const val DEFAULT_CURRENCY = "CNY"

        /**
         * Builds a persistable bar for the instrument [id].
         */
        @JvmStatic
        fun Candle.toEntity(
            id: InstrumentId,
            adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
        ): CandleEntity {
            return CandleEntity().also { entity ->
                entity.code = id
                entity.period = period
                entity.barAt = barAt
                entity.adjustmentBasis = adjustmentBasis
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
