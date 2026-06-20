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

package com.lamprism.stoxio.security.authentication.registration;

import com.lamprism.stoxio.DataEntity;
import com.lamprism.stoxio.EntityBuilder;
import com.lamprism.stoxio.security.authentication.VerifiableToken;
import space.lingu.NonNull;
import tech.rollw.common.web.system.SystemResourceKind;

import java.time.Duration;
import java.time.Instant;

/**
 * Register Verification Token.
 *
 * @author RollW
 */
public record RegisterVerificationToken(
        Long id,
        String token,
        long userId,
        Instant expiresAt,
        boolean used
) implements VerifiableToken, DataEntity<Long> {

    public boolean isExpired() {
        return Instant.now().isAfter(expiresAt);
    }

    private static final int EXPIRATION = 60 * 24;

    public static Instant calculateExpiryDate(int expiryTimeInMinutes) {
        return Instant.now().plus(Duration.ofMinutes(expiryTimeInMinutes));
    }

    public static Instant calculateExpiryDate() {
        return calculateExpiryDate(EXPIRATION);
    }

    @Override
    public Long getEntityId() {
        return id;
    }

    @NonNull
    @Override
    public Instant getCreatedAt() {
        return NONE_TIME;
    }

    @NonNull
    @Override
    public Instant getUpdatedAt() {
        return NONE_TIME;
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    @NonNull
    @Override
    public SystemResourceKind getSystemResourceKind() {
        return RegisterTokenResourceKind.INSTANCE;
    }

    public static Builder builder() {
        return new Builder();
    }

    public RegisterVerificationToken markVerified() {
        return toBuilder().setUsed(true).build();
    }

    @Override
    public long getUserId() {
        return userId;
    }

    @Override
    public boolean isUsable() {
        return !used && !isExpired();
    }

    public static final class Builder implements EntityBuilder<RegisterVerificationToken, Long> {
        private Long id;
        private String token;
        private long userId;
        private Instant expiresAt;
        private boolean used;

        public Builder() {
        }

        public Builder(RegisterVerificationToken source) {
            this.id = source.id;
            this.token = source.token;
            this.userId = source.userId;
            this.expiresAt = source.expiresAt;
            this.used = source.used;
        }

        @Override
        public Builder setEntityId(Long id) {
            return setId(id);
        }

        public Builder setId(Long id) {
            this.id = id;
            return this;
        }

        public Builder setToken(String token) {
            this.token = token;
            return this;
        }

        public Builder setUserId(long userId) {
            this.userId = userId;
            return this;
        }

        public Builder setExpiresAt(Instant expiresAt) {
            this.expiresAt = expiresAt;
            return this;
        }

        public Builder setUsed(boolean used) {
            this.used = used;
            return this;
        }

        @Override
        public RegisterVerificationToken build() {
            return new RegisterVerificationToken(id, token, userId, expiresAt, used);
        }
    }
}
