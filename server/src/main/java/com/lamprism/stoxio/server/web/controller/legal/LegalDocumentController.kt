package com.lamprism.stoxio.server.web.controller.legal

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.server.legal.LegalDocumentStore
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentDetailView
import com.lamprism.stoxio.server.web.controller.legal.model.LegalDocumentView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Public read endpoints for published legal documents.
 *
 * @author RollW
 */
@Api
class LegalDocumentController(
    private val legalDocumentStore: LegalDocumentStore,
) {

    @GetMapping("/legal/documents")
    fun list(
        @RequestParam(defaultValue = "en") language: String,
    ): HttpResponse<List<LegalDocumentView>> = HttpResponse.success(
        legalDocumentStore.list(language)
            .filter { it.translation.published }
            .map { LegalDocumentView.from(it) },
    )

    @GetMapping("/legal/documents/{documentKey}")
    fun get(
        @PathVariable documentKey: String,
        @RequestParam(defaultValue = "en") language: String,
    ): HttpResponse<LegalDocumentDetailView> {
        val documentContent = legalDocumentStore.publishedContent(documentKey, language)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(LegalDocumentDetailView.from(documentContent.document, documentContent.content))
    }
}
