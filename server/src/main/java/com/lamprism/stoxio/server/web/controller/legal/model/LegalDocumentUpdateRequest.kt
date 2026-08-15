package com.lamprism.stoxio.server.web.controller.legal.model

import jakarta.validation.constraints.NotBlank

/**
 * Administrator replacement request for one legal document.
 *
 * @author RollW
 */
data class LegalDocumentUpdateRequest(
    @field:NotBlank
    val title: String,
    val summary: String = "",
    @field:NotBlank
    val content: String,
    val published: Boolean,
    val requiredForRegistration: Boolean,
)
