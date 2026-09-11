package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.model.AiModelConnection
import com.lamprism.stoxio.agent.model.AiModelExecution
import com.lamprism.stoxio.agent.model.AiModelPricing
import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A model profile in the agent's catalog. One row represents one selectable connection and keeps
 * unrelated configuration groups as typed JSON objects.
 *
 * Dual identity, matching the notification entities: [id] is the internal auto-increment primary key,
 * [resourceId] is the stable external identifier used by clients and the agent tools.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_model",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ai_model_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_ai_model_order", columnNames = ["order"]),
    ],
)
class AiModelEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "\"order\"", nullable = false)
    var order: Int = 0

    @Column(name = "is_default", nullable = false)
    var isDefault: Boolean = false

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = false

    @Convert(converter = AiModelLabelsConverter::class)
    @Column(name = "labels", nullable = false, columnDefinition = "text")
    var labels: Map<String, String> = emptyMap()

    @Convert(converter = AiModelConnectionConverter::class)
    @Column(name = "connection", nullable = false, columnDefinition = "text")
    var connection: AiModelConnection = AiModelConnection.OpenAiCompatible()

    @Convert(converter = AiModelExecutionConverter::class)
    @Column(name = "execution", nullable = false, columnDefinition = "text")
    var execution: AiModelExecution = AiModelExecution()

    @Convert(converter = AiModelPricingConverter::class)
    @Column(name = "pricing", nullable = false, columnDefinition = "text")
    var pricing: AiModelPricing = AiModelPricing()

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = AiModelResourceKind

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
