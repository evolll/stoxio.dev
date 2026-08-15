package com.lamprism.stoxio.server.legal

import com.lamprism.stoxio.server.legal.model.LegalDocument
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

    fun save(document: LegalDocument): LegalDocument

    fun requireAcceptedRegistrationDocuments(acceptedKeys: Set<String>)
}
