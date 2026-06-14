package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Candle
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.LocalDate
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.hibernate.generator.EventType
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for one daily OHLCV bar. Maps to table candle, indexed on (code, trade_date)
 * so the recent-bars lookup that backs the read API stays cheap and duplicate detection is a fast
 * lookup rather than a scan.
 *
 * Follows the dual-key pattern: an auto-increment [id] for internal joins and a stable [resourceId]
 * for external exposure. A bar is a time-series row (many per instrument), so its resource id is a
 * generated ULID rather than the instrument's canonical id. The [code] column carries the canonical
 * instrument id ("TYPE.code") this bar belongs to.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "candle",
    indexes = [Index(name = "idx_candle_code_trade_date", columnList = "code,trade_date")],
)
class CandleEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "code", nullable = false, length = 64)
    var code: String = ""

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

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = CandleResourceKind

    override fun getCreateTime(): OffsetDateTime = createTimeColumn

    override fun getUpdateTime(): OffsetDateTime = updateTimeColumn

    @PrePersist
    fun onCreate() {
        val now = OffsetDateTime.now()
        createTimeColumn = now
        updateTimeColumn = now
    }

    @PreUpdate
    fun onUpdate() {
        updateTimeColumn = OffsetDateTime.now()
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

        /**
         * Builds a persistable bar for the instrument [canonicalCode] ("TYPE.code"), tagged with
         * the generated [resourceId].
         */
        private const val DEFAULT_CURRENCY = "CNY"

        @JvmStatic
        fun Candle.toEntity(canonicalCode: String, resourceId: String): CandleEntity {
            return CandleEntity().also { entity ->
                entity.resourceId = resourceId
                entity.code = canonicalCode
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
