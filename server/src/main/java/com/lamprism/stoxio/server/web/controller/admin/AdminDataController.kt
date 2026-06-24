package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import com.lamprism.stoxio.market.persistence.InstrumentRepository
import com.lamprism.stoxio.market.persistence.QuoteRepository
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.DataInstrumentView
import com.lamprism.stoxio.server.web.controller.admin.model.DataMacroView
import com.lamprism.stoxio.server.web.controller.admin.model.DataNewsView
import com.lamprism.stoxio.server.web.controller.admin.model.DataQuoteView
import org.springframework.data.domain.PageRequest
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam

/**
 * Admin endpoints to browse collected data: instruments, quotes (price snapshots), news articles,
 * and macro indicators. Each returns a paged list with key fields; detail drill-in is out of scope.
 *
 * @author RollW
 */
@AdminApi
class AdminDataController(
    private val instrumentRepository: InstrumentRepository,
    private val quoteRepository: QuoteRepository,
    private val marketNewsRepository: MarketNewsRepository,
    private val macroDataRepository: MacroDataRepository,
) {

    @GetMapping("/data/instruments")
    fun instruments(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataInstrumentView>> {
        val springPage = instrumentRepository.findAllPaged(PageRequest.of(page, size))
        return HttpResponse.success(
            Page(
                content = springPage.content.map { DataInstrumentView.from(it) },
                page = springPage.number,
                size = springPage.size,
                total = springPage.totalElements,
            )
        )
    }

    @GetMapping("/data/quotes")
    fun quotes(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataQuoteView>> {
        val springPage = quoteRepository.findAllPaged(PageRequest.of(page, size))
        return HttpResponse.success(
            Page(
                content = springPage.content.map { DataQuoteView.from(it) },
                page = springPage.number,
                size = springPage.size,
                total = springPage.totalElements,
            )
        )
    }

    @GetMapping("/data/news")
    fun news(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataNewsView>> {
        val springPage = marketNewsRepository.findAllPaged(PageRequest.of(page, size))
        return HttpResponse.success(
            Page(
                content = springPage.content.map { DataNewsView.from(it) },
                page = springPage.number,
                size = springPage.size,
                total = springPage.totalElements,
            )
        )
    }

    @GetMapping("/data/macro")
    fun macro(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataMacroView>> {
        val springPage = macroDataRepository.findAllPaged(PageRequest.of(page, size))
        return HttpResponse.success(
            Page(
                content = springPage.content.map { DataMacroView.from(it) },
                page = springPage.number,
                size = springPage.size,
                total = springPage.totalElements,
            )
        )
    }
}
