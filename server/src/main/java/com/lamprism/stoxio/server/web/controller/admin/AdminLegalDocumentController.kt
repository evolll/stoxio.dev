package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.legal.LegalDocumentStore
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
        HttpResponse.success(legalDocumentStore.list(language).map { document ->
            LegalDocumentDetailView.from(document, legalDocumentStore.content(document.document.key, language))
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
        if (!legalDocumentStore.hasDocument(documentKey)) {
            return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        }
        val updated = legalDocumentStore.update(documentKey, language, request.toUpdate())
        return HttpResponse.success(LegalDocumentDetailView.from(updated, legalDocumentStore.content(documentKey, language)))
    }
}
