package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.RecommendationStatePayload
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
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Replaceable current recommendation state for one instrument type.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "recommendation_state",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_recommendation_state_type", columnNames = ["instrument_type"]),
    ],
)
class RecommendationStateEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "instrument_type", nullable = false, length = 16)
    var instrumentType: InstrumentType = InstrumentType.STOCK

    @Column(name = "generation", nullable = false)
    var generation: Long = 0

    @Column(name = "data_date", nullable = false)
    var dataDate: LocalDate = LocalDate.EPOCH

    @Column(name = "model_version", nullable = false, length = 64)
    var modelVersion: String = ""

    @Column(name = "payload", nullable = false, columnDefinition = "text")
    @Convert(converter = RecommendationStatePayloadConverter::class)
    var payload: RecommendationStatePayload = RecommendationStatePayload()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = RecommendationStateResourceKind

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
}
