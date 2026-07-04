package com.lamprism.stoxio.market.quote.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.storage.InstrumentIdAttributeConverter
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
 * Persistent storage for a price snapshot. Maps to table quote, with one row per instrument per
 * trading day: [tradeDate] is the session day the snapshot belongs to (derived in the snapshot's
 * own market time zone), and a unique constraint on (code, trade_date) keeps re-collection on the
 * same day to a single row. The [code] column carries the canonical instrument id
 * ("TYPE.REGION.code"), stored via [InstrumentIdAttributeConverter].
 *
 * @author RollW
 */
@Entity
@Table(
    name = "quote",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_quote_code_trade_date", columnNames = ["code", "trade_date"]),
    ],
    indexes = [Index(name = "idx_quote_code_ts", columnList = "code,ts")],
)
class QuoteEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "code", nullable = false, length = 64)
    var code: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "trade_date", nullable = false)
    var tradeDate: LocalDate = LocalDate.EPOCH

    @Column(name = "last", nullable = false, precision = 20, scale = 6)
    var last: BigDecimal = BigDecimal.ZERO

    @Column(name = "change_percent", nullable = false)
    var changePercent: Double = 0.0

    @Column(name = "currency", nullable = true, length = 8)
    var currency: String? = null

    @Column(name = "ts", nullable = false)
    var ts: Instant = Instant.EPOCH

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = QuoteResourceKind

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
     * Converts this row to its domain model. The domain instrumentId is the bare market code
     * recovered from the canonical [code]. The display name is not stored on a quote; callers resolve
     * it from the instrument record when they need one.
     */
    fun toQuote(): Quote = Quote(
        instrumentId = code.code,
        last = Money.of(last, currency ?: DEFAULT_CURRENCY),
        changePercent = changePercent,
        timestamp = ts,
    )

    companion object {

        private const val DEFAULT_CURRENCY = "CNY"

        /**
         * Builds a persistable snapshot for the instrument [id], stamped with the session [tradeDate]
         * the snapshot belongs to.
         */
        @JvmStatic
        fun Quote.toEntity(id: InstrumentId, tradeDate: LocalDate): QuoteEntity {
            return QuoteEntity().also { entity ->
                entity.code = id
                entity.tradeDate = tradeDate
                entity.last = last.amount
                entity.changePercent = changePercent
                entity.currency = last.currency
                entity.ts = timestamp
            }
        }
    }
}
