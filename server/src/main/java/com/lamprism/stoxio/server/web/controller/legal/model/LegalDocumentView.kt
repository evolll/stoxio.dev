package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.model.LegalDocumentSummary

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
        fun from(document: LegalDocumentSummary): LegalDocumentView = LegalDocumentView(
            key = document.key,
            title = document.title,
            summary = document.summary,
            requiredForRegistration = document.requiredForRegistration,
        )
    }
}
