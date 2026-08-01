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
    override fun byUserAndInstrumentAfter(
        userId: Long,
        instrumentId: InstrumentId,
        after: Trade?,
        limit: Int,
    ): List<Trade> {
        return tradeRepository.findSettledByUserAndInstrumentAfter(userId, instrumentId, after, limit)
            .map { it.toTrade() }
    }

    override fun firstByUserAndInstrument(userId: Long, instrumentId: InstrumentId): Trade? =
        tradeRepository.findFirstSettledByUserAndInstrument(userId, instrumentId)?.toTrade()

    override fun firstByInstrument(instrumentId: InstrumentId): Trade? =
        tradeRepository.findFirstSettledByInstrument(instrumentId)?.toTrade()

    override fun instrumentIdsByUserAfter(
        userId: Long,
        afterInstrumentId: String?,
        limit: Int,
    ): List<InstrumentId> = tradeRepository.findSettledInstrumentIdsByUserAfter(
        userId,
        afterInstrumentId,
        limit,
    )

    override fun userIdsByInstrumentAfter(
        instrumentId: InstrumentId,
        afterUserId: Long?,
        limit: Int,
    ): List<Long> = tradeRepository.findSettledUserIdsByInstrumentAfter(instrumentId, afterUserId, limit)

    override fun userIdsAfter(afterUserId: Long?, limit: Int): List<Long> =
        tradeRepository.findSettledUserIdsAfter(afterUserId, limit)

    override fun instrumentIdsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId> =
        tradeRepository.findSettledInstrumentIdsAfter(afterInstrumentId, limit)
}
