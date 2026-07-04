package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.collection.MarketCollectionOperations
import com.lamprism.stoxio.market.collection.MarketCollectionStatus
import org.springframework.stereotype.Component

/**
 * Composes feature-owned market collection operations.
 *
 * @author RollW
 */
@Component
class MarketCollectionOperationsImpl(
    private val quotes: MarketCollectionOperations.Quotes,
    private val news: MarketCollectionOperations.News,
    private val macro: MarketCollectionOperations.Macro,
) : MarketCollectionOperations {

    override fun status(): MarketCollectionStatus {
        return MarketCollectionStatus(
            quoteCount = quotes.count(),
            newsCount = news.count(),
            lastQuoteTime = quotes.latestTimestamp(),
            lastNewsTime = news.latestPublishedAt(),
            lastMacroTime = macro.latestTimestamp(),
        )
    }

    override fun collect() {
        quotes.collect()
        news.collect()
        macro.collect()
    }
}
