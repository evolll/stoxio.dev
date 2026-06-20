package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeMetadata
import jakarta.validation.constraints.Min
import java.time.Instant

/**
 * Request to batch-generate invitation codes. [expiresAt] null means the codes never expire;
 * [maxUses] -1 means unlimited uses.
 *
 * @author RollW
 */
data class GenerateInvitationCodeRequest(
    @field:Min(1)
    val count: Int,
    val maxUses: Int = -1,
    val expiresAt: Instant? = null,
    val note: String? = null,
) {
    fun toMetadata(): InvitationCodeMetadata? {
        if (note.isNullOrBlank()) {
            return null
        }
        return InvitationCodeMetadata(note = note)
    }
}
