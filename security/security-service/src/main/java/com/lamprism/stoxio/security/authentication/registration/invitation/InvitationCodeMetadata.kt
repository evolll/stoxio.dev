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

import com.fasterxml.jackson.annotation.JsonInclude

/**
 * Free-form, extensible metadata attached to an invitation code. Stored as a single JSON column so
 * that descriptive attributes can evolve without schema changes, while the gating-critical fields
 * ([InvitationCodeEntity.maxUses], [InvitationCodeEntity.usedCount], [InvitationCodeEntity.expiresAt],
 * [InvitationCodeEntity.enabled]) remain dedicated columns for querying.
 *
 * @param note admin note describing what the batch is for.
 * @param batch batch identifier shared by codes generated in one call, for aggregate tracing.
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class InvitationCodeMetadata(
    val note: String? = null,
    val batch: String? = null,
)
