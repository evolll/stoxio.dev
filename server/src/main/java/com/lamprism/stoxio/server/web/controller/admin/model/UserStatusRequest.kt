package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.user.UserStatus

/**
 * Request to set the lifecycle status of a user account.
 *
 * @author RollW
 */
data class UserStatusRequest(
    val status: UserStatus,
)
