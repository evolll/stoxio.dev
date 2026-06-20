package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeUsageEntity
import com.lamprism.stoxio.user.AttributedUser
import java.time.Instant

/**
 * A traced redemption of an invitation code: which user registered with it and when. [username] and
 * [email] are resolved from the user behind [userId] for the admin trace view; they are null when the
 * user can no longer be resolved.
 *
 * @author RollW
 */
data class InvitationCodeUsageView(
    val id: Long,
    val invitationCodeId: Long,
    val code: String,
    val userId: Long,
    val username: String?,
    val email: String?,
    val registeredAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(
            entity: InvitationCodeUsageEntity,
            user: AttributedUser?,
        ): InvitationCodeUsageView = InvitationCodeUsageView(
            id = entity.id!!,
            invitationCodeId = entity.invitationCodeId,
            code = entity.code,
            userId = entity.userId,
            username = user?.username,
            email = user?.email,
            registeredAt = entity.createdAt,
        )
    }
}
