package com.lamprism.stoxio.server.legal

import com.lamprism.stoxio.server.legal.model.LegalDocument
import com.lamprism.stoxio.server.legal.model.LegalDocumentBundle
import com.lamprism.stoxio.server.legal.model.LegalDocumentSummary

/**
 * Accesses the operator-managed legal document catalog and its localized content.
 *
 * @author RollW
 */
interface LegalDocumentStore {

    fun list(language: String): List<LegalDocumentSummary>

    fun document(key: String, language: String): LegalDocument?

    fun publishedDocument(key: String, language: String): LegalDocument?

    fun all(): List<LegalDocumentBundle>

    fun save(key: String, requiredForRegistration: Boolean, translations: List<LegalDocument>): LegalDocumentBundle

    fun requireAcceptedRegistrationDocuments(acceptedKeys: Set<String>, language: String)
}
