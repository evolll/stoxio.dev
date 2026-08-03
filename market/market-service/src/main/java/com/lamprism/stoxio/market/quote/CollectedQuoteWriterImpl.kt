package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.quote.persistence.QuoteEntity.Companion.toEntity
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Component

/**
 * Repository-backed collected quote writer.
 *
 * @author RollW
 */
@Component
class CollectedQuoteWriterImpl(
    private val quoteRepository: QuoteRepository,
) : CollectedQuoteWriter {

    private val logger = LoggerFactory.getLogger(CollectedQuoteWriterImpl::class.java)

    override fun save(id: InstrumentId, quote: Quote) {
        val entity = entityOf(id, quote)
        runCatching { quoteRepository.saveQuote(entity) }
            .onFailure { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                logger.debug("Quote insert race for {} on {}: retrying as update", id.canonical, entity.tradeDate)
                quoteRepository.updateExisting(entity)
            }
    }

    override fun saveAll(quotes: Collection<CollectedQuote>) {
        if (quotes.isEmpty()) {
            return
        }
        val entities = quotes.map { collected -> entityOf(collected.id, collected.quote) }
        runCatching { quoteRepository.saveQuotes(entities) }
            .onFailure { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                quotes.forEach { collected -> save(collected.id, collected.quote) }
            }
    }

    private fun entityOf(id: InstrumentId, quote: Quote) =
        quote.toEntity(id, MarketRegion.tradeDateOf(id.region, quote.timestamp))
}
