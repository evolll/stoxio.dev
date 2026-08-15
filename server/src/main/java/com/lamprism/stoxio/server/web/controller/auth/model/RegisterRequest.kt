package com.lamprism.stoxio.server.web.controller.auth.model

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

/**
 * Registration request body. Mirrors the registrar constraints so a malformed signup is rejected
 * before any service work happens.
 *
 * @author RollW
 */
data class RegisterRequest(
    @field:NotBlank
    val username: String,
    @field:NotBlank
    @field:Email
    val email: String,
    @field:NotBlank
    @field:Size(min = 6)
    val password: String,
    val invitationCode: String? = null,
    val acceptedLegalDocuments: Set<String> = emptySet(),
    val language: String = "en",
)
