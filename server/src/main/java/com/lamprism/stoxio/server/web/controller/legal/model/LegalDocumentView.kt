package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.LegalDocumentStore

/**
 * Public metadata for an operator-managed legal document.
 *
 * @author RollW
 */
data class LegalDocumentView(
    val key: String,
    val title: String,
    val summary: String,
    val requiredForRegistration: Boolean,
) {
    companion object {
        fun from(document: LegalDocumentStore.LocalizedDocument): LegalDocumentView = LegalDocumentView(
            key = document.document.key,
            title = document.translation.title,
            summary = document.translation.summary,
            requiredForRegistration = document.document.requiredForRegistration,
        )
    }
}
