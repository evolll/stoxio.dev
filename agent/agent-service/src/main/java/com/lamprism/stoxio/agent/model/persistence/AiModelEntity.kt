package com.lamprism.stoxio.agent.model.persistence

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.agent.model.AiModelTier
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
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * A model in the agent's catalog. Each row is one connectable model: the provider details, the
 * pricing tier, and whether it is currently available to users. Supersedes the global
 * `agent.model-name` / `agent.base-url` / `agent.api-key` config keys: the active model for a user
 * is now resolved from a catalog row (via user preference or a per-request override), not from a
 * single global value.
 *
 * Dual identity, matching the notification entities: [id] is the internal auto-increment primary key,
 * [slug] is the stable external identifier used by clients and the agent tools.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "ai_model",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_ai_model_resource_id", columnNames = ["resource_id"]),
        UniqueConstraint(name = "uk_ai_model_tier", columnNames = ["tier"]),
    ],
    indexes = [
        Index(name = "idx_ai_model_enabled", columnList = "enabled"),
    ],
)
class AiModelEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "resource_id", nullable = false, length = 64, unique = true)
    var resourceId: String = ""

    @Column(name = "slug", nullable = false, length = 64)
    var slug: String = ""

    @Column(name = "display_name", nullable = false, length = 128)
    var displayName: String = ""

    /** The protocol the endpoint speaks: "openai" (OpenAI-compatible). */
    @Column(name = "provider", nullable = false, length = 32)
    var provider: String = "openai"

    @Column(name = "base_url", nullable = false, length = 512)
    var baseUrl: String = ""

    @Column(name = "api_key", nullable = false, length = 512)
    var apiKey: String = ""

    @Column(name = "model_name", nullable = false, length = 128)
    var modelName: String = ""

    @Enumerated(EnumType.STRING)
    @Column(name = "tier", nullable = false, length = 16)
    var tier: AiModelTier = AiModelTier.FREE

    @Column(name = "context_window", nullable = false)
    var contextWindow: Int = 128000

    @Column(name = "enabled", nullable = false)
    var enabled: Boolean = true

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
