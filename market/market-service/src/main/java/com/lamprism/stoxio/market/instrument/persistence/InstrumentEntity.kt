package com.lamprism.stoxio.market.instrument.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.instrument.InstrumentCatalogStatus
import com.lamprism.stoxio.market.instrument.catalog.InstrumentCatalogMetadata
import com.lamprism.stoxio.market.instrument.catalog.InstrumentCatalogMetadataConverter
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Persistent storage for a tracked instrument. Maps to table instrument.
 *
 * Keyed by an auto-increment [id]. The instrument's canonical identifier ("TYPE.REGION.code", for
 * example "STOCK.HK.00700") lives in [code] with a unique constraint, and is what quote, candle and
 * portfolio rows use to refer to this instrument. The asset class and market are also stored as their
 * own columns ([type], [region]) so the catalog can be filtered by either dimension without parsing.
 *
 * @author RollW
 */
@Entity
@Table(name = "instrument")
class InstrumentEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "code", nullable = false, unique = true, length = 64)
    var code: InstrumentId = InstrumentId(InstrumentType.STOCK, Region.CN, "")

    @Column(name = "name", nullable = false, length = 128)
    var name: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "instrument_type", nullable = false, length = 16)
    var type: InstrumentType = InstrumentType.STOCK

    @Enumerated(EnumType.STRING)
    @Column(name = "region", nullable = false, length = 8)
    var region: Region = Region.CN

    /**
     * Whether this instrument is on a user's watchlist and therefore collected on schedule. Rows
     * landed only by a search lookup stay false so the scheduler does not poll the whole catalog.
     */
    @Column(name = "watched", nullable = false)
    var watched: Boolean = false

    @Enumerated(EnumType.STRING)
    @Column(name = "catalog_status", nullable = false, length = 16)
    var catalogStatus: InstrumentCatalogStatus = InstrumentCatalogStatus.ACTIVE

    @Column(name = "last_cataloged_at", nullable = true)
    var lastCatalogedAt: Instant? = null

    @Column(name = "catalog_metadata", nullable = false, columnDefinition = "text")
    @Convert(converter = InstrumentCatalogMetadataConverter::class)
    var catalogMetadata: InstrumentCatalogMetadata = InstrumentCatalogMetadata()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = InstrumentResourceKind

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
     * Converts this row to its domain model. The stored [code] is the canonical id, so the bare
     * market code is recovered for the domain model.
     */
    fun toInstrument(): Instrument = Instrument(
        code = code.code,
        name = name,
        type = type,
        region = region,
        catalogStatus = catalogStatus,
        lastCatalogedAt = lastCatalogedAt,
    )

    companion object {

        /**
         * Builds a persistable entity from a domain [Instrument]. The code is the instrument's
         * canonical identifier, so a given instrument maps to exactly one row.
         */
        @JvmStatic
        fun Instrument.toEntity(): InstrumentEntity {
            val instrument = this
            return InstrumentEntity().also { entity ->
                entity.code = InstrumentId.of(instrument.type, instrument.region, instrument.code)
                entity.name = instrument.name
                entity.type = instrument.type
                entity.region = instrument.region
                entity.catalogStatus = instrument.catalogStatus
                entity.lastCatalogedAt = instrument.lastCatalogedAt
            }
        }
    }
}
