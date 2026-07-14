package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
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
import jakarta.persistence.Version
import java.time.Instant
import java.time.LocalDate
import tech.rollw.common.web.system.SystemResourceKind

/**
 * Published recommendation evidence with independently mutable evaluations.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "recommendation_edition",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_recommendation_edition_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(
            name = "uk_recommendation_edition_business_key",
            columnNames = ["instrument_type", "data_date", "model_version"],
        ),
    ],
)
class RecommendationEditionEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "instrument_type", nullable = false, length = 16)
    var instrumentType: InstrumentType = InstrumentType.STOCK

    @Column(name = "data_date", nullable = false)
    var dataDate: LocalDate = LocalDate.EPOCH

    @Column(name = "model_version", nullable = false, length = 64)
    var modelVersion: String = ""

    @Version
    @Column(name = "lock_version", nullable = false)
    var lockVersion: Long = 0

    @Column(name = "snapshot_payload", nullable = false, columnDefinition = "text")
    @Convert(converter = RecommendationEditionSnapshotPayloadConverter::class)
    var snapshotPayload: RecommendationEditionSnapshotPayload = RecommendationEditionSnapshotPayload()

    @Column(name = "evaluation_payload", nullable = false, columnDefinition = "text")
    @Convert(converter = RecommendationEvaluationPayloadConverter::class)
    var evaluationPayload: RecommendationEvaluationPayload = RecommendationEvaluationPayload()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = RecommendationEditionResourceKind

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
