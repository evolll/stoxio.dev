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

package com.lamprism.stoxio.security.authentication.registration.invitation

import java.time.Instant

/**
 * A registration invitation code exposed to application layers.
 *
 * @author RollW
 */
data class InvitationCode(
    val id: Long,
    val code: String,
    val maxUses: Int,
    val usedCount: Int,
    val expiresAt: Instant,
    val createdBy: Long,
    val enabled: Boolean,
    val metadata: InvitationCodeMetadata?,
    val createdAt: Instant,
    val updatedAt: Instant,
)
