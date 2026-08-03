package com.lamprism.stoxio.market.candle

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import org.slf4j.LoggerFactory
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Component

/**
 * Repository-backed collected candle writer.
 *
 * @author RollW
 */
@Component
class CollectedCandleWriterImpl(
    private val candleRepository: CandleRepository,
) : CollectedCandleWriter {

    private val logger = LoggerFactory.getLogger(CollectedCandleWriterImpl::class.java)

    override fun save(id: InstrumentId, candle: Candle) {
        runCatching { candleRepository.saveCandle(candle.toEntity(id)) }
            .onFailure { cause ->
                if (cause !is DataIntegrityViolationException) {
                    throw cause
                }
                logger.debug("Candle insert race for {} on {}: already stored", id.canonical, candle.date)
            }
    }

    override fun saveAll(id: InstrumentId, candles: Collection<Candle>) {
        if (candles.isEmpty()) {
            return
        }
        candleRepository.saveCandles(candles.map { candle -> candle.toEntity(id) })
    }
}
