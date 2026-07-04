package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.collection.MarketCollectionOperations
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import com.lamprism.stoxio.market.schedule.MarketCollectScheduler
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Quote collection statistics and maintenance operations.
 *
 * @author RollW
 */
@Component
class QuoteCollectionOperationsImpl(
    private val quoteRepository: QuoteRepository,
    private val marketCollectScheduler: MarketCollectScheduler,
) : MarketCollectionOperations.Quotes {

    override fun count(): Long {
        return quoteRepository.count()
    }

    override fun latestTimestamp(): Instant? {
        return quoteRepository.latestTimestamp()
    }

    override fun collect() {
        marketCollectScheduler.collect()
    }
}
