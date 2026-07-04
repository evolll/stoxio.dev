package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.security.authentication.registration.invitation.InvitationCodeUsage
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
            usage: InvitationCodeUsage,
            user: AttributedUser?,
        ): InvitationCodeUsageView = InvitationCodeUsageView(
            id = usage.id,
            invitationCodeId = usage.invitationCodeId,
            code = usage.code,
            userId = usage.userId,
            username = user?.username,
            email = user?.email,
            registeredAt = usage.registeredAt,
        )
    }
}
