package com.lamprism.stoxio.server.web.controller.auth.model

import jakarta.validation.constraints.NotBlank

/**
 * Request body carrying the activation token from the email link.
 *
 * @author RollW
 */
data class ActivationRequest(
    @field:NotBlank
    val token: String,
)
