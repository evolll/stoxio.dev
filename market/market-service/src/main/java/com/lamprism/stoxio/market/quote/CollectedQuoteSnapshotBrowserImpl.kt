package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.browse.CollectedMarketDataBrowser
import com.lamprism.stoxio.market.browse.CollectedQuoteSnapshot
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import org.springframework.stereotype.Component
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Browses stored quote snapshots for the admin data console.
 *
 * @author RollW
 */
@Component
class CollectedQuoteSnapshotBrowserImpl(
    private val quoteRepository: QuoteRepository,
) : CollectedMarketDataBrowser.Quotes {

    override fun browse(pageRequest: PageRequest): Page<CollectedQuoteSnapshot> {
        val page = quoteRepository.findAllPaged(
            SpringPageRequest.of(pageRequest.page, pageRequest.size),
        )
        return Page(
            content = page.content.map { entity ->
                CollectedQuoteSnapshot(
                    code = entity.code.canonical,
                    tradeDate = entity.tradeDate,
                    last = entity.last,
                    changePercent = entity.changePercent,
                    currency = entity.currency,
                )
            },
            page = page.number,
            size = page.size,
            total = page.totalElements,
        )
    }
}
