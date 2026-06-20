package com.lamprism.stoxio.server.web.controller.user.model

import com.lamprism.stoxio.user.AttributedUser
import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.UserStatus
import java.time.Instant

/**
 * @author RollW
 */
data class UserView(
    val userId: Long,
    val username: String,
    val email: String,
    val role: Role,
    val status: UserStatus,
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
            status = user.status,
            createdAt = user.createdAt,
            updatedAt = user.updatedAt,
        )
    }
}
