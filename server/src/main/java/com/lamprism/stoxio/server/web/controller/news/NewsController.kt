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
     * Returns up to [limit] stored news items whose title contains [keyword], newest first.
     *
     * Declared before the id route so the literal "search" segment is not captured as an id.
     */
    @GetMapping("/news/search")
    fun search(
        @RequestParam keyword: String,
        @RequestParam(defaultValue = "10") limit: Int,
    ): HttpResponse<List<MarketNewsView>> =
        HttpResponse.success(marketNewsQuery.searchNews(keyword, limit).map { MarketNewsView.from(it) })

    /**
     * Returns a single news item by id, or 404 if not found.
     */
    @GetMapping("/news/{id}")
    fun byId(@PathVariable id: String): HttpResponse<MarketNewsView> {
        val news = marketNewsQuery.findById(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(MarketNewsView.from(news))
    }

    /**
     * Returns up to [limit] most recent news items about the symbol, newest first.
     */
    @GetMapping("/news/symbol/{symbol}")
    fun bySymbol(
        @PathVariable symbol: String,
        @RequestParam(defaultValue = "10") limit: Int,
    ): HttpResponse<List<MarketNewsView>> =
        HttpResponse.success(marketNewsQuery.recentForSymbol(symbol, limit).map { MarketNewsView.from(it) })

    /**
     * Returns up to [limit] most recent news items for the category, newest first.
     */
    @GetMapping("/news/category/{category}")
    fun byCategory(
        @PathVariable category: String,
        @RequestParam(defaultValue = "10") limit: Int,
    ): HttpResponse<List<MarketNewsView>> {
        val parsed = parseCategory(category)
        return HttpResponse.success(marketNewsQuery.recentByCategory(parsed, limit).map { MarketNewsView.from(it) })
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
