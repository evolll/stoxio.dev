package com.lamprism.stoxio.server.legal.model

/**
 * Localized metadata for a legal document.
 *
 * @author RollW
 */
data class LegalDocumentSummary(
    val key: String,
    val title: String,
    val summary: String,
    val published: Boolean,
    val requiredForRegistration: Boolean,
)
