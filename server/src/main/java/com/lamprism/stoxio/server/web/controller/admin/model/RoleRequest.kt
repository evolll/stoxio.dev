package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.user.Role

/**
 * Request to reassign a user's authorization role.
 *
 * @author RollW
 */
data class RoleRequest(
    val role: Role,
)
