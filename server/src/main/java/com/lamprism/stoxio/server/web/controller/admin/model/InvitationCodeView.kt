package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeEntity
import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeMetadata
import java.time.Instant

/**
 * Admin-facing view of an invitation code, including its usage limits and current consumption.
 *
 * @author RollW
 */
data class InvitationCodeView(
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
) {
    companion object {
        @JvmStatic
        fun from(entity: InvitationCodeEntity): InvitationCodeView = InvitationCodeView(
            id = entity.id!!,
            code = entity.code,
            maxUses = entity.maxUses,
            usedCount = entity.usedCount,
            expiresAt = entity.expiresAt,
            createdBy = entity.createdBy,
            enabled = entity.enabled,
            metadata = entity.metadata,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt,
        )
    }
}
