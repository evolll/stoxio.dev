package com.lamprism.stoxio.market.macro.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroIndicatorCatalog
import com.lamprism.stoxio.market.macro.MacroRegion
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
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
 * Persistent storage for a macroeconomic data observation. Maps to table macro_data, with a unique
 * constraint on (indicator, region, data_date) so re-collecting an observation overwrites it rather
 * than duplicating, and an index on (indicator, region) for the latest-value lookup.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "macro_data",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_macro_data_indicator_region_date",
            columnNames = ["indicator", "region", "data_date"],
        ),
    ],
    indexes = [
        Index(name = "idx_macro_data_indicator_region", columnList = "indicator,region"),
    ],
)
class MacroDataEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "indicator", nullable = false, length = 32)
    var indicator: String = MacroIndicatorCatalog.GDP.code

    @Enumerated(EnumType.STRING)
    @Column(name = "region", nullable = false, length = 8)
    var region: MacroRegion = MacroRegion.CN

    @Column(name = "data_date", nullable = false)
    var dataDate: LocalDate = LocalDate.now()

    @Column(name = "value", nullable = false)
    var value: BigDecimal = BigDecimal.ZERO

    @Column(name = "period", nullable = true, length = 64)
    var period: String? = null

    @Column(name = "unit", nullable = true, length = 32)
    var unit: String? = null

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = MacroDataResourceKind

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
    fun toMacroDataPoint(): MacroDataPoint = MacroDataPoint(
        indicator = MacroIndicator.of(indicator),
        region = region,
        date = dataDate,
        value = value,
        period = period,
        unit = unit,
    )

    companion object {

        /**
         * Builds a persistable entity from a domain [MacroDataPoint]. Centralizing the field copy here
         * keeps every persistence path consistent and free of duplicated mapping.
         */
        @JvmStatic
        fun MacroDataPoint.toEntity(): MacroDataEntity {
            return MacroDataEntity().also { entity ->
                entity.indicator = indicator.code
                entity.region = region
                entity.dataDate = date
                entity.value = value
                entity.period = period
                entity.unit = unit
            }
        }
    }
}
