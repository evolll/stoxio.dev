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

import com.lamprism.stoxio.TimeAttributed;
import org.jspecify.annotations.NonNull;

import java.time.Instant;

/**
 * @author RollW
 */
public interface AttributedUser extends UserIdentity, TimeAttributed {
    /**
     * The single lifecycle status of the account. The orthogonal Spring Security flags below are
     * all derived from this one value.
     */
    @NonNull
    UserStatus getStatus();

    @NonNull
    @Override
    Instant getCreatedAt();

    @Override
    @NonNull
    Instant getUpdatedAt();

    default boolean isEnabled() {
        return getStatus() == UserStatus.ACTIVE;
    }

    default boolean isLocked() {
        return getStatus() == UserStatus.LOCKED;
    }

    default boolean isCanceled() {
        return getStatus() == UserStatus.CANCELED;
    }

    default boolean isNormal() {
        return getStatus() == UserStatus.ACTIVE;
    }
}
