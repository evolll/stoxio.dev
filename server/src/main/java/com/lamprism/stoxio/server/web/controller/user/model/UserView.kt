package com.lamprism.stoxio.server.web.controller.user.model

import com.lamprism.stoxio.user.AttributedUser
import com.lamprism.stoxio.user.Role
import java.time.Instant

/**
 * @author RollW
 */
data class UserView(
    val userId: Long,
    val username: String,
    val email: String,
    val role: Role,
    val enabled: Boolean,
    val locked: Boolean,
    val canceled: Boolean,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(user: AttributedUser): UserView = UserView(
            userId = user.userId,
            username = user.username,
            email = user.email,
            role = user.role,
            enabled = user.isEnabled,
            locked = user.isLocked,
            canceled = user.isCanceled,
            createdAt = user.createdAt,
            updatedAt = user.updatedAt,
        )
    }
}
