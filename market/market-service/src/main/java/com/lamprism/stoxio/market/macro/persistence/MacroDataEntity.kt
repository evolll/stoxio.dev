package com.lamprism.stoxio.market.macro.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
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
 * Persistent storage for a macro-economic data observation. Maps to table macro_data, indexed on
 * (indicator, region) and (indicator, region, data_date) so the latest-value and history lookups
 * stay cheap.
 *
 * Follows the dual-key pattern: an auto-increment [id] for internal joins and a stable
 * [resourceId] for external exposure. The macro domain model has no natural identifier, so the
 * resource id is generated at persistence time by a ResourceIdGenerator.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "macro_data",
    indexes = [
        Index(name = "idx_macro_data_indicator_region", columnList = "indicator,region"),
        Index(name = "idx_macro_data_indicator_region_date", columnList = "indicator,region,data_date"),
    ],
)
class MacroDataEntity : DataEntity<String> {

    @Column(name = "id", nullable = false, insertable = false, updatable = false)
    @Generated(event = [EventType.INSERT])
    var id: Long? = null

    @Id
    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "indicator", nullable = false, length = 32)
    var indicator: MacroIndicator = MacroIndicator.GDP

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

    @Column(name = "create_time", nullable = false)
    var createTimeColumn: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTimeColumn: OffsetDateTime = OffsetDateTime.now()

    override fun getEntityId(): String? = resourceId.ifEmpty { null }

    override fun getSystemResourceKind(): SystemResourceKind = MacroDataResourceKind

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
    fun toMacroDataPoint(): MacroDataPoint = MacroDataPoint(
        indicator = indicator,
        region = region,
        date = dataDate,
        value = value,
        period = period,
        unit = unit,
    )

    companion object {

        /**
         * Builds a persistable entity from a domain [MacroDataPoint]. The [resourceId] is supplied by
         * the caller because the macro domain model has no natural identifier; centralizing the field
         * copy here keeps every persistence path consistent and free of duplicated mapping.
         */
        @JvmStatic
        fun MacroDataPoint.toEntity(resourceId: String): MacroDataEntity {
            return MacroDataEntity().also { entity ->
                entity.resourceId = resourceId
                entity.indicator = indicator
                entity.region = region
                entity.dataDate = date
                entity.value = value
                entity.period = period
                entity.unit = unit
            }
        }
    }
}
