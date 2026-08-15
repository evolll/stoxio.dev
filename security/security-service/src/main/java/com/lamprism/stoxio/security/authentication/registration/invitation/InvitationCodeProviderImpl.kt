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
import org.apache.commons.lang3.RandomStringUtils
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tech.rollw.common.web.AuthErrorCode
import tech.rollw.common.web.system.AuthenticationException

/**
 * @author RollW
 */
@Service
class InvitationCodeProviderImpl(
    private val invitationCodeRepository: InvitationCodeRepository,
    private val invitationCodeUsageRepository: InvitationCodeUsageRepository,
) : InvitationCodeProvider {

    @Transactional
    override fun batchGenerate(
        count: Int,
        maxUses: Int,
        expiresAt: Instant,
        operatorId: Long,
        metadata: InvitationCodeMetadata?,
    ): List<InvitationCode> {
        require(count in 1..MAX_BATCH_SIZE) {
            "count must be in 1..$MAX_BATCH_SIZE, but was $count"
        }
        val codes = HashSet<String>(count)
        while (codes.size < count) {
            val candidate = generateCode()
            // Dedup within the batch and against the table to avoid unique-constraint violations.
            if (candidate in codes || invitationCodeRepository.findByCode(candidate).isPresent) {
                continue
            }
            codes.add(candidate)
        }
        val entities = codes.map { code ->
            InvitationCodeEntity().apply {
                this.code = code
                this.maxUses = maxUses
                this.expiresAt = expiresAt
                this.createdBy = operatorId
                this.enabled = true
                this.metadata = metadata
            }
        }
        return invitationCodeRepository.saveAll(entities).map { it.toInvitationCode() }
    }

    override fun validate(code: String) {
        val entity = invitationCodeRepository.findByCode(code)
            .orElseThrow {
                AuthenticationException(AuthErrorCode.ERROR_INVALID_TOKEN, "Invitation code does not exist")
            }
        if (!entity.isUsable()) {
            throw AuthenticationException(AuthErrorCode.ERROR_INVALID_TOKEN, "Invitation code is no longer usable")
        }
    }

    @Transactional
    override fun recordUsage(code: String, userId: Long) {
        val entity = invitationCodeRepository.findByCode(code)
            .orElseThrow {
                AuthenticationException(AuthErrorCode.ERROR_INVALID_TOKEN, "Invitation code does not exist")
            }
        val usage = InvitationCodeUsageEntity().apply {
            this.invitationCodeId = entity.id!!
            this.code = entity.code
            this.userId = userId
        }
        invitationCodeUsageRepository.save(usage)
        entity.incrementUsedCount()
        invitationCodeRepository.save(entity)
    }

    override fun list(createdBy: Long?, pageRequest: PageRequest): Page<InvitationCode> =
        invitationCodeRepository.findByCreatedBy(createdBy, pageRequest).map { it.toInvitationCode() }

    override fun listUsages(invitationCodeId: Long, pageRequest: PageRequest): Page<InvitationCodeUsage> =
        invitationCodeUsageRepository.findByInvitationCodeId(invitationCodeId, pageRequest)
            .map { it.toInvitationCodeUsage() }

    override fun listUsagesByUser(userId: Long, pageRequest: PageRequest): Page<InvitationCodeUsage> =
        invitationCodeUsageRepository.findByUserId(userId, pageRequest)
            .map { it.toInvitationCodeUsage() }

    override fun countUsagesByUser(userId: Long): Long {
        return invitationCodeUsageRepository.countByUserId(userId)
    }

    @Transactional
    override fun setEnabled(id: Long, enabled: Boolean): InvitationCode {
        val entity = invitationCodeRepository.findById(id)
            .orElseThrow {
                AuthenticationException(AuthErrorCode.ERROR_INVALID_TOKEN, "Invitation code does not exist")
            }
        entity.enabled = enabled
        return invitationCodeRepository.save(entity).toInvitationCode()
    }

    @Transactional
    override fun delete(id: Long) {
        invitationCodeRepository.deleteById(id)
    }

    private fun generateCode(): String {
        return RandomStringUtils.secure().next(CODE_LENGTH, CODE_ALPHABET)
    }

    private fun InvitationCodeEntity.toInvitationCode(): InvitationCode {
        return InvitationCode(
            id = requireNotNull(id),
            code = code,
            maxUses = maxUses,
            usedCount = usedCount,
            expiresAt = expiresAt,
            createdBy = createdBy,
            enabled = enabled,
            metadata = metadata,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun InvitationCodeUsageEntity.toInvitationCodeUsage(): InvitationCodeUsage {
        return InvitationCodeUsage(
            id = requireNotNull(id),
            invitationCodeId = invitationCodeId,
            code = code,
            userId = userId,
            registeredAt = createdAt,
        )
    }

    companion object {
        private const val CODE_LENGTH = 10

        /**
         * Alphanumeric alphabet with ambiguous characters (0/O/1/I/l) removed.
         */
        private const val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

        private const val MAX_BATCH_SIZE = 1000
    }
}
