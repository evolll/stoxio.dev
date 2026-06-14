package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Quote
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.hibernate.generator.EventType
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a price snapshot. Maps to table quote, indexed on code so the latest
 * snapshot per instrument can be looked up cheaply.
 *
 * Follows the dual-key pattern: an auto-increment [id] for internal joins and a stable [resourceId]
 * for external exposure. A quote is a time-series row (many per instrument), so its resource id is a
 * generated ULID rather than the instrument's canonical id. The [code] column carries the canonical
 * instrument id ("TYPE.code") this snapshot belongs to.
 *
 * @author RollW
 */
@Entity
@Table(name = "quote", indexes = [Index(name = "idx_quote_code_ts", columnList = "code,ts")])
class QuoteEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "code", nullable = false, length = 64)
    var code: String = ""

    @Column(name = "name", nullable = false, length = 128)
    var name: String = ""

    @Column(name = "last", nullable = false, precision = 20, scale = 6)
    var last: BigDecimal = BigDecimal.ZERO

    @Column(name = "change_percent", nullable = false)
    var changePercent: Double = 0.0

    @Column(name = "currency", nullable = true, length = 8)
    var currency: String? = null

    @Column(name = "ts", nullable = false)
    var ts: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = QuoteResourceKind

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
     * Converts this row to its domain model. The domain instrumentId is the bare market code
     * recovered from the canonical [code].
     */
    fun toQuote(): Quote = Quote(
        instrumentId = InstrumentId.parse(code).code,
        name = name,
        last = Money.of(last, currency ?: DEFAULT_CURRENCY),
        changePercent = changePercent,
        timestamp = ts,
    )

    companion object {

        /**
         * Builds a persistable snapshot for the instrument [canonicalCode] ("TYPE.code"), tagged
         * with the generated [resourceId].
         */
        private const val DEFAULT_CURRENCY = "CNY"

        @JvmStatic
        fun Quote.toEntity(canonicalCode: String, resourceId: String): QuoteEntity {
            return QuoteEntity().also { entity ->
                entity.resourceId = resourceId
                entity.code = canonicalCode
                entity.name = name
                entity.last = last.amount
                entity.changePercent = changePercent
                entity.currency = last.currency
                entity.ts = timestamp
            }
        }
    }
}
