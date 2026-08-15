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

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import java.time.Instant

/**
 * Manages invitation codes that may gate registration.
 *
 * @author RollW
 */
interface InvitationCodeProvider {

    /**
     * Generates [count] fresh invitation codes in one batch, all sharing the given [maxUses],
     * [expiresAt], [metadata], and [operatorId].
     */
    fun batchGenerate(
        count: Int,
        maxUses: Int,
        expiresAt: Instant,
        operatorId: Long,
        metadata: InvitationCodeMetadata? = null,
    ): List<InvitationCode>

    /**
     * Validates that [code] is currently usable for registration.
     */
    fun validate(code: String)

    /**
     * Records that [userId] registered with [code].
     */
    fun recordUsage(code: String, userId: Long)

    /**
     * Lists invitation codes, optionally filtered by the operator who created them.
     */
    fun list(createdBy: Long?, pageRequest: PageRequest): Page<InvitationCode>

    /**
     * Lists the redemption records of the code identified by [invitationCodeId].
     */
    fun listUsages(invitationCodeId: Long, pageRequest: PageRequest): Page<InvitationCodeUsage>

    /**
     * Lists the redemption records of the user identified by [userId].
     */
    fun listUsagesByUser(userId: Long, pageRequest: PageRequest): Page<InvitationCodeUsage>

    /**
     * Counts how many invitation codes the user identified by [userId] has redeemed.
     */
    fun countUsagesByUser(userId: Long): Long

    /**
     * Enables or disables the code identified by [id].
     */
    fun setEnabled(id: Long, enabled: Boolean): InvitationCode

    /**
     * Deletes the code identified by [id]. Existing usage rows are kept for audit.
     */
    fun delete(id: Long)
}
