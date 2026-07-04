package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.browse.CollectedMarketDataBrowser
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.admin.model.DataInstrumentView
import com.lamprism.stoxio.server.web.controller.admin.model.DataMacroView
import com.lamprism.stoxio.server.web.controller.admin.model.DataNewsView
import com.lamprism.stoxio.server.web.controller.admin.model.DataQuoteView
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
    private val collectedMarketDataBrowser: CollectedMarketDataBrowser,
) {

    @GetMapping("/data/instruments")
    fun instruments(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataInstrumentView>> {
        return HttpResponse.success(
            collectedMarketDataBrowser.instruments(PageRequest(page, size))
                .map { DataInstrumentView.from(it) },
        )
    }

    @GetMapping("/data/quotes")
    fun quotes(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataQuoteView>> {
        return HttpResponse.success(
            collectedMarketDataBrowser.quotes(PageRequest(page, size))
                .map { DataQuoteView.from(it) },
        )
    }

    @GetMapping("/data/news")
    fun news(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataNewsView>> {
        return HttpResponse.success(
            collectedMarketDataBrowser.news(PageRequest(page, size))
                .map { DataNewsView.from(it) },
        )
    }

    @GetMapping("/data/macro")
    fun macro(
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<DataMacroView>> {
        return HttpResponse.success(
            collectedMarketDataBrowser.macro(PageRequest(page, size))
                .map { DataMacroView.from(it) },
        )
    }
}
