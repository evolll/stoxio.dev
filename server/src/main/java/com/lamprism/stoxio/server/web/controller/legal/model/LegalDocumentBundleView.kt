package com.lamprism.stoxio.server.web.controller.legal.model

import com.lamprism.stoxio.server.legal.model.LegalDocumentBundle

/**
 * Administrator view of one legal document with all configured translations.
 *
 * @author RollW
 */
data class LegalDocumentBundleView(
    val key: String,
    val requiredForRegistration: Boolean,
    val translations: List<LegalDocumentDetailView>,
) {
    companion object {
        fun from(document: LegalDocumentBundle): LegalDocumentBundleView =
            LegalDocumentBundleView(
                key = document.key,
                requiredForRegistration = document.requiredForRegistration,
                translations = document.translations.map(LegalDocumentDetailView::from),
            )
    }
}
