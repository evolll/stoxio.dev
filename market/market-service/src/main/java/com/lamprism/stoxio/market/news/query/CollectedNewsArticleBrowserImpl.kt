package com.lamprism.stoxio.market.news.query

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.browse.CollectedMarketDataBrowser
import com.lamprism.stoxio.market.browse.CollectedNewsArticle
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import org.springframework.stereotype.Component
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Browses stored news articles for the admin data console.
 *
 * @author RollW
 */
@Component
class CollectedNewsArticleBrowserImpl(
    private val marketNewsRepository: MarketNewsRepository,
) : CollectedMarketDataBrowser.News {

    override fun browse(pageRequest: PageRequest): Page<CollectedNewsArticle> {
        val page = marketNewsRepository.findAllPaged(
            SpringPageRequest.of(pageRequest.page, pageRequest.size),
        )
        return Page(
            content = page.content.map { entity ->
                CollectedNewsArticle(
                    id = entity.resourceId,
                    title = entity.title,
                    category = entity.category,
                    source = entity.source,
                    publishedAt = entity.publishedAt,
                )
            },
            page = page.number,
            size = page.size,
            total = page.totalElements,
        )
    }
}
