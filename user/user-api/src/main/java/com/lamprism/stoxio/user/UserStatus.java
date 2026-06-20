/*
 * Copyright (C) 2026 RollW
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

/**
 * Lifecycle status of a user account. Replaces the former orthogonal enabled/locked/canceled
 * booleans with a single mutually exclusive state: an account is in exactly one status at a time.
 *
 * @author RollW
 */
public enum UserStatus {
    /**
     * The account is usable and may authenticate.
     */
    ACTIVE,

    /**
     * The account is administratively disabled or not yet activated. It exists but cannot
     * authenticate until enabled.
     */
    DISABLED,

    /**
     * The account is locked (e.g. by a security policy). Distinct from disabled: a locked account
     * was active and got temporarily barred.
     */
    LOCKED,

    /**
     * The account has been canceled (deactivated by the user or an admin). Terminal state; its
     * username/email are freed for reuse.
     */
    CANCELED,
}
