package com.lamprism.stoxio.user.repository

import com.lamprism.stoxio.DataEntity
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
import java.time.Instant
import tech.rollw.common.web.system.SystemResourceKind

/**
 * One key-value preference row for a user. Keyed by an auto-increment [id] with a unique natural key
 * (user_id, pref_key) so a user has at most one value per key.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "user_preference",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_user_preference", columnNames = ["user_id", "pref_key"]),
    ],
    indexes = [Index(name = "idx_user_pref_user", columnList = "user_id")],
)
class UserPreferenceEntity : DataEntity<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    var id: Long? = null

    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Column(name = "pref_key", nullable = false, length = 64)
    var prefKey: String = ""

    @Column(name = "pref_value", nullable = false, length = 512)
    var prefValue: String = ""

    @Column(name = "created_at", nullable = false)
    override var createdAt: Instant = Instant.EPOCH

    @Column(name = "updated_at", nullable = false)
    override var updatedAt: Instant = Instant.EPOCH

    override fun getEntityId(): Long? = id

    override fun getSystemResourceKind(): SystemResourceKind = UserPreferenceResourceKind

    @PrePersist
    fun prePersist() {
        val now = Instant.now()
        createdAt = now
        updatedAt = now
    }

    @PreUpdate
    fun preUpdate() {
        updatedAt = Instant.now()
    }
}
