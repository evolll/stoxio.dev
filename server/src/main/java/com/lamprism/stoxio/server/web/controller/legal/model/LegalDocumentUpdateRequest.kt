package com.lamprism.stoxio.server.web.controller.legal.model

import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank

/**
 * Administrator replacement request for one legal document and every configured translation.
 *
 * @author RollW
 */
data class LegalDocumentUpdateRequest(
    val requiredForRegistration: Boolean,
    @field:Valid
    val translations: List<LegalDocumentTranslationUpdateRequest>,
) {

    /**
     * One language translation of a legal document.
     */
    data class LegalDocumentTranslationUpdateRequest(
        @field:NotBlank
        val language: String,
        @field:NotBlank
        val title: String,
        val summary: String = "",
        @field:NotBlank
        val content: String,
        val published: Boolean,
    )
}
