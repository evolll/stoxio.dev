package com.lamprism.stoxio.server.web.controller.auth.model

import jakarta.validation.constraints.NotBlank

/**
 * Login request body for the authentication endpoint. Validated on the web boundary so empty
 * credentials never reach the authenticator.
 *
 * @author RollW
 */
data class LoginRequest(
    @field:NotBlank
    val username: String,
    @field:NotBlank
    val password: String,
)
