package com.lamprism.stoxio.server.legal.model

/**
 * Complete localized legal document managed by the operator.
 *
 * @author RollW
 */
data class LegalDocument(
    val key: String,
    val language: String,
    val title: String,
    val summary: String,
    val content: String,
    val published: Boolean,
    val requiredForRegistration: Boolean,
)
