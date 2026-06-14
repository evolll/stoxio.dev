package com.lamprism.stoxio.server.web.controller.user.model

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank

/**
 * Request to change the caller's own contact email. Validated on the boundary so a malformed
 * address never reaches the profile service.
 *
 * @author RollW
 */
data class UpdateEmailRequest(
    @field:NotBlank
    @field:Email
    val email: String,
)
