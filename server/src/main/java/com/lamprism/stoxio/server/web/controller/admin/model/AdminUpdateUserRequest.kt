package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.user.Role
import com.lamprism.stoxio.user.UserStatus

/**
 * Administrator request for updating mutable user profile fields. Null fields are left unchanged.
 *
 * @author RollW
 */
data class AdminUpdateUserRequest(
    val username: String? = null,
    val email: String? = null,
    val password: String? = null,
    val role: Role? = null,
    val status: UserStatus? = null,
)
