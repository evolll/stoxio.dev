package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.trade.persistence.TradeRepository
import org.springframework.stereotype.Service

/**
 * Repository-backed settled trade read model.
 *
 * @author RollW
 */
@Service
class SettledTradeQueryImpl(
    private val tradeRepository: TradeRepository,
) : SettledTradeQuery {
    override fun byUser(userId: Long): List<Trade> {
        return tradeRepository.findSettledByUserId(userId).map { it.toTrade() }
    }

    override fun byUserAndInstrument(userId: Long, instrumentId: InstrumentId): List<Trade> {
        return tradeRepository.findSettledByUserAndInstrument(userId, instrumentId).map { it.toTrade() }
    }

    override fun byInstrument(instrumentId: InstrumentId): List<Trade> {
        return tradeRepository.findSettledByInstrument(instrumentId).map { it.toTrade() }
    }

    override fun instrumentIds(): Set<InstrumentId> {
        return tradeRepository.findSettledInstrumentIds().toCollection(LinkedHashSet())
    }
}
