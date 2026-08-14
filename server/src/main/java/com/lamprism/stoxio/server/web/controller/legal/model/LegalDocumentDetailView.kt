package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.LegalDocumentStore

/**
 * Full readable or editable representation of a legal document.
 *
 * @author RollW
 */
data class LegalDocumentDetailView(
    val key: String,
    val title: String,
    val summary: String,
    val content: String,
    val published: Boolean,
    val requiredForRegistration: Boolean,
) {
    companion object {
        fun from(document: LegalDocumentStore.LocalizedDocument, content: String): LegalDocumentDetailView =
            LegalDocumentDetailView(
                key = document.document.key,
                title = document.translation.title,
                summary = document.translation.summary,
                content = content,
                published = document.translation.published,
                requiredForRegistration = document.document.requiredForRegistration,
            )
    }
}
