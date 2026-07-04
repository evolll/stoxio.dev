package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCode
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
        fun from(code: InvitationCode): InvitationCodeView = InvitationCodeView(
            id = code.id,
            code = code.code,
            maxUses = code.maxUses,
            usedCount = code.usedCount,
            expiresAt = code.expiresAt,
            createdBy = code.createdBy,
            enabled = code.enabled,
            metadata = code.metadata,
            createdAt = code.createdAt,
            updatedAt = code.updatedAt,
        )
    }
}
