package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.LegalDocumentStore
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
) {
    fun toUpdate(): LegalDocumentStore.DocumentUpdate = LegalDocumentStore.DocumentUpdate(
        title = title,
        summary = summary,
        content = content,
        published = published,
        requiredForRegistration = requiredForRegistration,
    )
}
