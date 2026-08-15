package com.lamprism.stoxio.server.legal.model

/**
 * One legal document together with every configured language translation.
 *
 * @author RollW
 */
data class LegalDocumentBundle(
    val key: String,
    val requiredForRegistration: Boolean,
    val translations: List<LegalDocument>,
)
