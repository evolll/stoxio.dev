package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.model.LegalDocument

/**
 * Full readable or editable representation of a legal document.
 *
 * @author RollW
 */
data class LegalDocumentDetailView(
    val key: String,
    val language: String,
    val title: String,
    val summary: String,
    val content: String,
    val published: Boolean,
    val requiredForRegistration: Boolean,
) {
    companion object {
        fun from(document: LegalDocument): LegalDocumentDetailView =
            LegalDocumentDetailView(
                key = document.key,
                language = document.language,
                title = document.title,
                summary = document.summary,
                content = document.content,
                published = document.published,
                requiredForRegistration = document.requiredForRegistration,
            )
    }
}
