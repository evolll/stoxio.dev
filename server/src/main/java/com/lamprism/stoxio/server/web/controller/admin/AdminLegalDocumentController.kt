package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.legal.LegalDocumentStore
import com.lamprism.stoxio.server.legal.model.LegalDocument
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentDetailView
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentUpdateRequest
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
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
    fun list(
        @RequestParam(defaultValue = "zh-Hans") language: String,
    ): HttpResponse<List<LegalDocumentDetailView>> = try {
        HttpResponse.success(legalDocumentStore.list(language).mapNotNull { document ->
            legalDocumentStore.document(document.key, language)?.let(LegalDocumentDetailView::from)
        })
    } catch (cause: IllegalArgumentException) {
        HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
    }

    @PutMapping("/legal-documents/{documentKey}")
    fun update(
        @PathVariable documentKey: String,
        @RequestParam(defaultValue = "zh-Hans") language: String,
        @Valid @RequestBody request: LegalDocumentUpdateRequest,
    ): HttpResponse<LegalDocumentDetailView> {
        val existing = legalDocumentStore.document(documentKey, language)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val updated = legalDocumentStore.save(
            LegalDocument(
                key = existing.key,
                language = existing.language,
                title = request.title,
                summary = request.summary,
                content = request.content,
                published = request.published,
                requiredForRegistration = request.requiredForRegistration,
            ),
        )
        return HttpResponse.success(LegalDocumentDetailView.from(updated))
    }
}
