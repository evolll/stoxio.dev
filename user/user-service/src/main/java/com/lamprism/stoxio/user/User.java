/*
 * Copyright (C) 2023 RollW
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

package com.lamprism.stoxio.user;

import com.lamprism.stoxio.DataEntity;
import com.lamprism.stoxio.LongEntityBuilder;
import space.lingu.NonNull;
import tech.rollw.common.web.system.SystemResourceKind;

import java.time.Instant;
import java.util.Objects;

/**
 * @author RollW
 */
public class User implements AttributedUserDetails, DataEntity<Long> {
    private final Long id;
    private final String username;
    private final String password;
    private final Role role;
    private final Instant registeredAt;
    private final Instant updateTime;
    private final String email;
    private final String phone;
    private final UserStatus status;

    public User(Long id, String username, String password,
                Role role, Instant registeredAt,
                Instant updateTime, String email, String phone,
                UserStatus status) {
        this.id = id;
        this.username = username;
        this.password = password;
        this.role = role;
        this.registeredAt = registeredAt;
        this.updateTime = updateTime;
        this.email = email;
        this.phone = phone;
        this.status = status;
    }

    @Override
    public Long getEntityId() {
        return id;
    }

    @NonNull
    @Override
    public Long getResourceId() {
        return Objects.requireNonNull(id, "Id has not be set.");
    }

    @NonNull
    @Override
    public Instant getCreatedAt() {
        return registeredAt;
    }

    @NonNull
    @Override
    public Instant getUpdatedAt() {
        return updateTime;
    }

    @Override
    public long getUserId() {
        return id;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public Role getRole() {
        return role;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    @NonNull
    @Override
    public UserStatus getStatus() {
        return status;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) return false;
        User user = (User) o;
        return registeredAt == user.registeredAt && status == user.status && Objects.equals(id, user.id) && Objects.equals(username, user.username) && Objects.equals(password, user.password) && role == user.role && Objects.equals(email, user.email) && Objects.equals(phone, user.phone);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, username, password, role, registeredAt, email, phone, status);
    }

    @Override
    public String toString() {
        return "User{" +
                "id=" + id +
                ", username='" + username + '\'' +
                ", password='" + password + '\'' +
                ", role=" + role +
                ", registeredAt=" + registeredAt +
                ", email='" + email + '\'' +
                ", phone='" + phone + '\'' +
                ", status=" + status +
                '}';
    }

    public static boolean isInvalidId(Long userId) {
        if (userId == null) {
            return true;
        }
        return userId <= 0;
    }

    @NonNull
    @Override
    public SystemResourceKind getSystemResourceKind() {
        return UserResourceKind.INSTANCE;
    }

    public static final class Builder implements LongEntityBuilder<User> {
        private Long id = null;
        private String username;
        private String password;
        private Role role = Role.USER;
        private Instant registeredAt;
        private Instant updateTime;
        private String email;
        private String phone;
        private UserStatus status = UserStatus.DISABLED;

        public Builder() {

        }

        public Builder(User user) {
            this.id = user.id;
            this.username = user.username;
            this.password = user.password;
            this.role = user.role;
            this.registeredAt = user.registeredAt;
            this.email = user.email;
            this.phone = user.phone;
            this.status = user.status;
        }

        @Override
        public Builder setEntityId(Long id) {
            this.id = id;
            return this;
        }

        public Builder setUsername(String username) {
            this.username = username;
            return this;
        }

        public Builder setPassword(String password) {
            this.password = password;
            return this;
        }

        public Builder setRole(Role role) {
            this.role = role;
            return this;
        }

        public Builder setRegisteredAt(Instant registeredAt) {
            this.registeredAt = registeredAt;
            return this;
        }

        public Builder setUpdateTime(Instant updateTime) {
            this.updateTime = updateTime;
            return this;
        }

        public Builder setEmail(String email) {
            this.email = email;
            return this;
        }

        public Builder setPhone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder setStatus(UserStatus status) {
            this.status = status;
            return this;
        }

        @Override
        public User build() {
            return new User(
                    id, username, password,
                    role, registeredAt,
                    updateTime, email, phone, status
            );
        }
    }
}
