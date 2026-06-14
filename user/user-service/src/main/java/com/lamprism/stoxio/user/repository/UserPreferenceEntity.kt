package com.lamprism.stoxio.user.repository

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Index
import jakarta.persistence.PrePersist
import jakarta.persistence.PreUpdate
import jakarta.persistence.Table
import java.time.OffsetDateTime

/**
 * One key-value preference row for a user.
 *
 * @author RollW
 */
@Entity
@Table(
    name = "user_preference",
    indexes = [Index(name = "idx_user_pref_user", columnList = "user_id")],
)
@IdClass(UserPreferenceId::class)
class UserPreferenceEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    var userId: Long = 0

    @Id
    @Column(name = "pref_key", nullable = false, length = 64)
    var prefKey: String = ""

    @Column(name = "pref_value", nullable = false, length = 512)
    var prefValue: String = ""

    @Column(name = "create_time", nullable = false)
    var createTime: OffsetDateTime = OffsetDateTime.now()

    @Column(name = "update_time", nullable = false)
    var updateTime: OffsetDateTime = OffsetDateTime.now()

    @PrePersist
    fun prePersist() {
        val now = OffsetDateTime.now()
        createTime = now
        updateTime = now
    }

    @PreUpdate
    fun preUpdate() {
        updateTime = OffsetDateTime.now()
    }
}
