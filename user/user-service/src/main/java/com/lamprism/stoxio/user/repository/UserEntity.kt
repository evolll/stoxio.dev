/*
 * Copyright (C) 2023-2026 RollW
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.lamprism.stoxio.user.repository

import com.lamprism.stoxio.DataEntity
import com.lamprism.stoxio.user.AttributedUserDetails
import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.User
import com.lamprism.stoxio.user.UserResourceKind
import com.lamprism.stoxio.user.UserStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.io.Serializable
import java.time.Instant
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import space.lingu.NonNull
import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
@Entity
@Table(
    name = "user", uniqueConstraints = [
        UniqueConstraint(columnNames = ["username"], name = "index__username")
    ]
)
class UserEntity(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private var id: Long? = null,

    @Column(name = "username", length = 120, nullable = false)
    private var username: String = "",

    @Column(name = "password", length = 120, nullable = false)
    private var password: String = "",

    @Column(name = "role", length = 20, nullable = false)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private var role: Role = Role.USER,

    @Column(name = "registered_at", nullable = false)
    var registeredAt: Instant = Instant.EPOCH,

    @Column(name = "updated_at", nullable = false)
    private var updateTime: Instant = Instant.EPOCH,

    @Column(name = "email", length = 255, nullable = false)
    private var email: String = "",

    // TODO: phone encryption
    @Column(name = "phone", length = 255, nullable = false)
    var phone: String = "",

    @Column(name = "status", length = 20, nullable = false)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private var status: UserStatus = UserStatus.DISABLED
) : Serializable, DataEntity<Long>, AttributedUserDetails {
    override fun getEntityId(): Long? {
        return id
    }

    fun setId(id: Long?) {
        this.id = id
    }

    override fun getResourceId(): Long {
        return id!!
    }

    @NonNull
    override fun getSystemResourceKind(): SystemResourceKind {
        return UserResourceKind
    }

    override val createdAt: Instant
        get() = registeredAt

    override val updatedAt: Instant
        get() = updateTime

    fun setUpdateTime(updateTime: Instant) {
        this.updateTime = updateTime
    }

    override fun getUserId(): Long {
        return id!!
    }

    override fun getEmail(): String {
        return email
    }

    fun setEmail(email: String) {
        this.email = email
    }

    override fun getRole(): Role {
        return role
    }

    fun setRole(role: Role) {
        this.role = role
    }

    override fun getStatus(): UserStatus {
        return status
    }

    fun setStatus(status: UserStatus) {
        this.status = status
    }

    override fun getPassword(): String {
        return password
    }

    fun setPassword(password: String) {
        this.password = password
    }

    override fun getUsername(): String {
        return username
    }

    override fun toString(): String {
        return "UserEntity{" +
                "id=" + id +
                ", username='" + username + '\'' +
                ", password='" + password + '\'' +
                ", role=" + role +
                ", registeredAt=" + registeredAt +
                ", updateTime=" + updateTime +
                ", email='" + email + '\'' +
                ", phone='" + phone + '\'' +
                ", status=" + status +
                '}'
    }

    fun lock(): User {
        return User(
            id, username, password, role,
            registeredAt, updateTime, email, phone,
            status
        )
    }

    fun toBuilder() = Builder(this)

    class Builder {
        private var id: Long? = null
        private var username: String = ""
        private var password: String = ""
        private var role: Role = Role.USER
        private var registeredAt: Instant = Instant.EPOCH
        private var updateTime: Instant = Instant.EPOCH
        private var email: String = ""
        private var phone: String = ""
        private var status = UserStatus.DISABLED

        constructor()

        constructor(other: UserEntity) {
            this.id = other.id
            this.username = other.username
            this.password = other.password
            this.role = other.role
            this.registeredAt = other.registeredAt
            this.updateTime = other.updateTime
            this.email = other.email
            this.phone = other.phone
            this.status = other.status
        }

        fun setId(id: Long?) = apply {
            this.id = id
        }

        fun setUsername(username: String) = apply {
            this.username = username
        }

        fun setPassword(password: String) = apply {
            this.password = password
        }

        fun setRole(role: Role) = apply {
            this.role = role
        }

        fun setRegisteredAt(registeredAt: Instant) = apply {
            this.registeredAt = registeredAt
        }

        fun setUpdateTime(updateTime: Instant) = apply {
            this.updateTime = updateTime
        }

        fun setEmail(email: String) = apply {
            this.email = email
        }

        fun setPhone(phone: String) = apply {
            this.phone = phone
        }

        fun setStatus(status: UserStatus) = apply {
            this.status = status
        }

        fun build(): UserEntity {
            return UserEntity(
                id,
                username,
                password,
                role,
                registeredAt,
                updateTime,
                email,
                phone,
                status
            )
        }
    }

    companion object {
        @JvmStatic
        fun User.toEntity(): UserEntity {
            return UserEntity(
                entityId, username, password, role,
                registeredAt, updatedAt, email, phone,
                status
            )
        }

        @JvmStatic
        fun builder(): Builder = Builder()
    }
}
