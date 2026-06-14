package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.hibernate.generator.EventType
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a tracked instrument. Maps to table instrument.
 *
 * Follows the dual-key pattern: an auto-increment [id] for internal joins and a stable
 * [resourceId] for external exposure and relations. The resource id is the instrument's canonical
 * identifier ("TYPE.code", for example "STOCK_HK.00700"), which is also stored verbatim in [code]
 * and used by quote, candle and portfolio rows to refer to this instrument.
 *
 * @author RollW
 */
@Entity
@Table(name = "instrument")
class InstrumentEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "code", nullable = false, unique = true, length = 64)
    var code: String = ""

    @Column(name = "name", nullable = false, length = 128)
    var name: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    var type: InstrumentType = InstrumentType.STOCK_CN

    @Column(name = "currency", nullable = true, length = 8)
    var currency: String? = null

    @Column(name = "meta", nullable = true)
    var meta: String? = null

    /**
     * Whether this instrument is on a user's watchlist and therefore collected on schedule. Rows
     * landed only by a search lookup stay false so the scheduler does not poll the whole catalog.
     */
    @Column(name = "watched", nullable = false)
    var watched: Boolean = false

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = InstrumentResourceKind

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
     * Converts this row to its domain model. The stored [code] is the canonical "TYPE.code", so the
     * bare market code is recovered for the domain model's symbol.
     */
    fun toInstrument(): Instrument = Instrument(
        code = InstrumentId.parse(code).code,
        name = name,
        type = type,
        currency = currency,
        meta = MetaJson.parse(meta),
    )

    companion object {

        /**
         * Builds a persistable entity from a domain [Instrument]. The resource id and code are both
         * the instrument's canonical identifier, so a given instrument maps to exactly one row.
         */
        @JvmStatic
        fun Instrument.toEntity(): InstrumentEntity {
            val canonical = InstrumentId.of(type, code).canonical
            return InstrumentEntity().also { entity ->
                entity.resourceId = canonical
                entity.code = canonical
                entity.name = name
                entity.type = type
                entity.currency = currency
                entity.meta = MetaJson.write(meta)
            }
        }
    }
}
