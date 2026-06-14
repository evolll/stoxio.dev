package com.lamprism.stoxio.server.web.controller.user.model

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * Request to change the caller's own password. The current password is verified before the new one
 * is stored, so both are required and the new one is length-checked on the boundary.
 *
 * @author RollW
 */
data class ChangePasswordRequest(
    @field:NotBlank
    val oldPassword: String,
    @field:NotBlank
    @field:Size(min = 8)
    val newPassword: String,
)
