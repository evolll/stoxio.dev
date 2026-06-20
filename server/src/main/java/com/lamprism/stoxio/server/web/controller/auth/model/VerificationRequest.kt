package com.lamprism.stoxio.server.web.controller.auth.model

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank

/**
 * Request body to resend a verification email to the given address.
 *
 * @author RollW
 */
data class VerificationRequest(
    @field:NotBlank
    @field:Email
    val email: String,
)
