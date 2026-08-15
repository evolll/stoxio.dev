package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.legal.LegalDocumentStore
import com.lamprism.stoxio.server.legal.model.LegalDocument
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentBundleView
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentUpdateRequest
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import tech.rollw.common.web.CommonErrorCode

/**
 * Administrator endpoints for local legal document management.
 *
 * @author RollW
 */
@AdminApi
class AdminLegalDocumentController(
    private val legalDocumentStore: LegalDocumentStore,
) {

    @GetMapping("/legal-documents")
    fun list(): HttpResponse<List<LegalDocumentBundleView>> = try {
        HttpResponse.success(legalDocumentStore.all().map(LegalDocumentBundleView::from))
    } catch (cause: IllegalArgumentException) {
        HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
    }

    @PutMapping("/legal-documents/{documentKey}")
    fun update(
        @PathVariable documentKey: String,
        @Valid @RequestBody request: LegalDocumentUpdateRequest,
    ): HttpResponse<LegalDocumentBundleView> {
        val updated = legalDocumentStore.save(
            key = documentKey,
            requiredForRegistration = request.requiredForRegistration,
            translations = request.translations.map { translation ->
                LegalDocument(
                    key = documentKey,
                    language = translation.language,
                    title = translation.title,
                    summary = translation.summary,
                    content = translation.content,
                    published = translation.published,
                    requiredForRegistration = request.requiredForRegistration,
                )
            },
        )
        return HttpResponse.success(LegalDocumentBundleView.from(updated))
    }
}
