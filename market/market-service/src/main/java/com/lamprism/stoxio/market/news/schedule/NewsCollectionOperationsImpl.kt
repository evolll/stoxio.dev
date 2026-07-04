package com.lamprism.stoxio.market.news.schedule

import com.lamprism.stoxio.market.collection.MarketCollectionOperations
import com.lamprism.stoxio.market.news.persistence.MarketNewsRepository
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * News collection statistics and maintenance operations.
 *
 * @author RollW
 */
@Component
class NewsCollectionOperationsImpl(
    private val marketNewsRepository: MarketNewsRepository,
    private val newsCollectScheduler: NewsCollectScheduler,
) : MarketCollectionOperations.News {

    override fun count(): Long {
        return marketNewsRepository.count()
    }

    override fun latestPublishedAt(): Instant? {
        return marketNewsRepository.latestPublishedAt()
    }

    override fun collect() {
        newsCollectScheduler.collect()
    }
}
