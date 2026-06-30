package com.lamprism.stoxio.server.web.controller.news

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.news.MarketNewsQuery
import com.lamprism.stoxio.market.news.NewsCategory
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.news.model.MarketNewsView
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Market news endpoints backed by the persisted read API. Restricted to authenticated users.
 *
 * @author RollW
 */
@Api
class NewsController(
    private val marketNewsQuery: MarketNewsQuery,
) {

    /**
     * Returns news filtered by keyword, instrument id, or category.
     */
    @GetMapping("/news")
    fun list(
        @RequestParam(name = "q", required = false) keyword: String?,
        @RequestParam(required = false) instrumentId: String?,
        @RequestParam(required = false) category: String?,
        @RequestParam(defaultValue = "10") limit: Int,
    ): HttpResponse<List<MarketNewsView>> {
        val news = when {
            !keyword.isNullOrBlank() -> marketNewsQuery.searchNews(keyword, limit)
            !instrumentId.isNullOrBlank() -> marketNewsQuery.recentForSymbol(instrumentId, limit)
            !category.isNullOrBlank() -> marketNewsQuery.recentByCategory(parseCategory(category), limit)
            else -> emptyList()
        }
        return HttpResponse.success(news.map { MarketNewsView.from(it) })
    }

    /**
     * Returns a single news item by id, or 404 if not found.
     */
    @GetMapping("/news/{newsId}")
    fun byId(@PathVariable newsId: String): HttpResponse<MarketNewsView> {
        val news = marketNewsQuery.findById(newsId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(MarketNewsView.from(news))
    }

    /**
     * Parses the path value into a category, raising a bad-request error rather than letting an
     * IllegalArgumentException surface as an opaque failure.
     */
    private fun parseCategory(raw: String): NewsCategory =
        try {
            NewsCategory.valueOf(raw.uppercase())
        } catch (cause: IllegalArgumentException) {
            throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, "Unknown news category: $raw", cause)
        }
}
